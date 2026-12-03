package com.example.domain.ai

import com.example.data.local.CategoryEntity
import com.example.data.preferences.AiProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Dedicated provider abstraction and HTTP client for Google Gemini API and OpenRouter API.
 * Shares a singleton OkHttpClient connection pool, enforces Gemini structured output responseSchema,
 * never logs API keys or authorization headers, and maps HTTP errors into clear Arabic exceptions.
 */
class RemoteAiProviderClient(
    private val providerType: AiProviderType,
    private val apiKeyProvider: () -> String,
    private val modelIdProvider: () -> String,
    private val httpClient: OkHttpClient = sharedOkHttpClient
) : AiProviderClient {

    override suspend fun requestStructuredTransactionsJson(
        userText: String,
        todayIsoDate: String,
        defaultCurrency: String,
        eligibleCategories: List<CategoryEntity>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (userText.length > MAX_INPUT_CHARS) {
            return@withContext Result.failure(AiServiceException.InputTooLong())
        }
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(AiServiceException.MissingApiKey())
        }
        val modelId = modelIdProvider().trim()
        if (modelId.isEmpty()) {
            return@withContext Result.failure(AiServiceException.UnsupportedModel())
        }

        val prompt = buildTransactionParsingPrompt(
            userText = userText,
            todayIsoDate = todayIsoDate,
            defaultCurrency = defaultCurrency,
            eligibleCategories = eligibleCategories.filter { !it.isArchived }
        )

        executeModelCall(
            apiKey = apiKey,
            modelId = modelId,
            systemInstruction = SYSTEM_INSTRUCTION_JSON_PARSER,
            userPrompt = prompt,
            expectJson = true
        )
    }

    override suspend fun requestSmartSummaryText(
        aggregatedFactsArabic: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(AiServiceException.MissingApiKey())
        }
        val modelId = modelIdProvider().trim()
        if (modelId.isEmpty()) {
            return@withContext Result.failure(AiServiceException.UnsupportedModel())
        }

        val userPrompt = """
            فيما يلي إحصائيات مالية محسوبة بدقة من قاعدة البيانات المحلية للمستخدم:
            $aggregatedFactsArabic
            
            المطلوب: كتابة ملخص مالي قصير وواضح باللغة العربية (من 2 إلى 3 جمل فقط) يوضح أهم ملاحظات الإنفاق والدخل بناءً على هذه الأرقام فقط.
            قواعد صارمة:
            - لا تخترع أي أرقام أو نسب غير موجودة في الملخص أعلاه.
            - لا تقدم توقعات مستقبلية غير مدعومة.
        """.trimIndent()

        executeModelCall(
            apiKey = apiKey,
            modelId = modelId,
            systemInstruction = "أنت مساعد مالي شخصي دقيق ومختصر لتطبيق مصروفي. التزم بالأرقام المعطاة فقط.",
            userPrompt = userPrompt,
            expectJson = false
        )
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(AiServiceException.MissingApiKey())
        }
        val modelId = modelIdProvider().trim()
        if (modelId.isEmpty()) {
            return@withContext Result.failure(AiServiceException.UnsupportedModel())
        }

        val res = executeModelCall(
            apiKey = apiKey,
            modelId = modelId,
            systemInstruction = "Return a short JSON object: {\"status\":\"ok\"}",
            userPrompt = "Ping connection test. Return {\"status\":\"ok\"}",
            expectJson = false
        )
        res.map {
            val answered = lastAnsweringModelId ?: modelId
            if (answered.equals(modelId.removePrefix("models/").trim(), ignoreCase = true)) {
                "تم الاتصال بنجاح مع المزود (${providerType.name}) والنموذج ($modelId)."
            } else {
                "تم الاتصال بنجاح عبر النموذج البديل ($answered) لأن ($modelId) عليه ضغط حالياً."
            }
        }
    }

    /** Model that produced the last successful answer (may be a fallback). */
    @Volatile
    var lastAnsweringModelId: String? = null
        private set

    /**
     * Calls the provider with retry + model fallback for transient overload errors
     * (HTTP 429/500/502/503/504). Gemini often answers 503 "high demand" on popular models;
     * retrying shortly and then falling back to a sibling Flash model usually succeeds.
     */
    private suspend fun executeModelCall(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        expectJson: Boolean
    ): Result<String> {
        val primary = modelId.removePrefix("models/").trim()
        val candidates = if (providerType == AiProviderType.GEMINI) {
            listOf(primary) + GEMINI_FALLBACK_MODELS.filterNot { it.equals(primary, ignoreCase = true) }
        } else {
            listOf(primary)
        }

        var lastFailure: Result<String> = Result.failure(AiServiceException.ServerFailure())
        for (candidate in candidates) {
            for (attempt in 0 until ATTEMPTS_PER_MODEL) {
                val outcome = executeSingleCall(apiKey, candidate, systemInstruction, userPrompt, expectJson)
                if (outcome.result.isSuccess) {
                    lastAnsweringModelId = candidate
                    return outcome.result
                }
                lastFailure = outcome.result
                when (outcome.retry) {
                    RetryAdvice.STOP -> return outcome.result
                    RetryAdvice.NEXT_MODEL -> break
                    RetryAdvice.RETRY_SAME -> if (attempt < ATTEMPTS_PER_MODEL - 1) {
                        delay(RETRY_BACKOFF_MS * (attempt + 1))
                    }
                }
            }
        }
        return lastFailure
    }

    private enum class RetryAdvice { STOP, RETRY_SAME, NEXT_MODEL }

    private class CallOutcome(val result: Result<String>, val retry: RetryAdvice)

    private fun executeSingleCall(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        expectJson: Boolean
    ): CallOutcome {
        return try {
            val request = when (providerType) {
                AiProviderType.GEMINI -> buildGeminiRequest(
                    apiKey = apiKey,
                    modelId = modelId,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    expectJson = expectJson
                )
                AiProviderType.OPENROUTER -> buildOpenRouterRequest(
                    apiKey = apiKey,
                    modelId = modelId,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    expectJson = expectJson
                )
            }

            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    if (com.example.BuildConfig.DEBUG) {
                        // Debug builds only: HTTP status + provider error body (never the key).
                        android.util.Log.w("MasroofiAI", "HTTP ${response.code} from ${providerType.name}/$modelId: ${bodyStr.take(800)}")
                    }
                    val advice = when (response.code) {
                        500, 502, 503, 504 -> RetryAdvice.RETRY_SAME
                        429, 404 -> RetryAdvice.NEXT_MODEL
                        else -> RetryAdvice.STOP
                    }
                    return CallOutcome(Result.failure(mapHttpError(response.code, bodyStr)), advice)
                }
                if (bodyStr.isBlank()) {
                    return CallOutcome(Result.failure(AiServiceException.EmptyResponse()), RetryAdvice.STOP)
                }
                val extractedText = when (providerType) {
                    AiProviderType.GEMINI -> extractGeminiText(bodyStr)
                    AiProviderType.OPENROUTER -> extractOpenRouterText(bodyStr)
                }
                if (extractedText.isNullOrBlank()) {
                    CallOutcome(Result.failure(AiServiceException.EmptyResponse()), RetryAdvice.STOP)
                } else {
                    CallOutcome(Result.success(extractedText), RetryAdvice.STOP)
                }
            }
        } catch (_: SocketTimeoutException) {
            if (com.example.BuildConfig.DEBUG) android.util.Log.w("MasroofiAI", "Timeout from ${providerType.name}/$modelId")
            CallOutcome(
                Result.failure(
                    AiServiceException.NetworkFailure("انتهت مهلة الاتصال بالخادم. يرجى المحاولة مرة أخرى.")
                ),
                RetryAdvice.NEXT_MODEL
            )
        } catch (_: IOException) {
            CallOutcome(Result.failure(AiServiceException.NetworkFailure()), RetryAdvice.STOP)
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) android.util.Log.w("MasroofiAI", "AI call failed: ${e.javaClass.simpleName}: ${e.message}")
            CallOutcome(Result.failure(AiServiceException.MalformedResponse()), RetryAdvice.STOP)
        }
    }

    private fun buildGeminiRequest(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        expectJson: Boolean
    ): Request {
        val cleanModel = modelId.removePrefix("models/").trim()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", userPrompt))
                    )
                )
            )
            val genConfig = JSONObject().apply {
                put("temperature", 0.1)
                if (expectJson) {
                    put("responseMimeType", "application/json")
                    put("responseSchema", buildGeminiResponseSchema())
                }
            }
            put("generationConfig", genConfig)
        }

        return Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    private fun buildGeminiResponseSchema(): JSONObject {
        val txProperties = JSONObject()
            .put("description", JSONObject().put("type", "STRING"))
            .put("amount", JSONObject().put("type", "STRING"))
            .put("currency", JSONObject().put("type", "STRING"))
            .put(
                "type",
                JSONObject()
                    .put("type", "STRING")
                    .put("enum", JSONArray().put("EXPENSE").put("INCOME"))
            )
            .put("date", JSONObject().put("type", "STRING"))
            .put("categoryId", JSONObject().put("type", "STRING").put("nullable", true))
            .put(
                "walletId",
                JSONObject()
                    .put("type", "STRING")
                    .put(
                        "enum",
                        JSONArray()
                            .put("CASH")
                            .put("INSTAPAY")
                            .put("MOBILE_WALLET")
                            .put("BANK_CARD")
                    )
                    .put("nullable", true)
            )
            .put("notes", JSONObject().put("type", "STRING"))
            .put("confidence", JSONObject().put("type", "NUMBER"))

        val txItemSchema = JSONObject()
            .put("type", "OBJECT")
            .put("properties", txProperties)
            .put(
                "required",
                JSONArray()
                    .put("description")
                    .put("amount")
                    .put("type")
                    .put("date")
            )

        return JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "transactions",
                        JSONObject()
                            .put("type", "ARRAY")
                            .put("items", txItemSchema)
                    )
                    .put("needsClarification", JSONObject().put("type", "BOOLEAN"))
                    .put("clarificationQuestion", JSONObject().put("type", "STRING").put("nullable", true))
            )
            .put(
                "required",
                JSONArray()
                    .put("transactions")
                    .put("needsClarification")
            )
    }

    private fun buildOpenRouterRequest(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        expectJson: Boolean
    ): Request {
        val url = "https://openrouter.ai/api/v1/chat/completions"
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemInstruction))
            .put(JSONObject().put("role", "user").put("content", userPrompt))

        val payload = JSONObject().apply {
            put("model", modelId.trim())
            put("messages", messages)
            put("temperature", 0.1)
            if (expectJson) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }

        return Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Title", "Masroofi AI Android")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    private fun extractGeminiText(responseBody: String): String? {
        val json = JSONObject(responseBody)
        val candidates = json.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        if (parts.length() == 0) return null
        return parts.optJSONObject(0)?.optString("text")
    }

    private fun extractOpenRouterText(responseBody: String): String? {
        val json = JSONObject(responseBody)
        val choices = json.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        val message = choices.optJSONObject(0)?.optJSONObject("message") ?: return null
        return message.optString("content")
    }

    private fun mapHttpError(code: Int, body: String): AiServiceException {
        val providerMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when (code) {
            400 -> {
                if (body.contains("API_KEY_INVALID", ignoreCase = true) ||
                    body.contains("API key not valid", ignoreCase = true)
                ) {
                    AiServiceException.InvalidApiKey()
                } else if (body.contains("model", ignoreCase = true)) {
                    AiServiceException.UnsupportedModel()
                } else {
                    AiServiceException.MalformedResponse("طلب غير صالح (400). يرجى مراجعة إعدادات النموذج.")
                }
            }
            401, 403 -> AiServiceException.InvalidApiKey()
            404 -> AiServiceException.UnsupportedModel("النموذج المحدد غير موجود (404). يرجى التحقق من اسم النموذج في الإعدادات.")
            429 -> AiServiceException.RateLimited()
            503 -> AiServiceException.ServerFailure(
                "خوادم الذكاء الاصطناعي عليها ضغط عالٍ حالياً (503) وتمت إعادة المحاولة ونماذج بديلة دون نجاح. حاول بعد دقيقة أو استخدم المحلل المحلي."
            )
            in 500..599 -> AiServiceException.ServerFailure(
                "حدث خطأ من خادم الذكاء الاصطناعي (HTTP $code). يرجى المحاولة لاحقاً." +
                    if (providerMessage.isNotBlank()) "\n${providerMessage.take(160)}" else ""
            )
            else -> AiServiceException.ServerFailure(
                "فشل الطلب برمز HTTP $code." +
                    if (providerMessage.isNotBlank()) "\n${providerMessage.take(160)}" else ""
            )
        }
    }

    private fun buildTransactionParsingPrompt(
        userText: String,
        todayIsoDate: String,
        defaultCurrency: String,
        eligibleCategories: List<CategoryEntity>
    ): String {
        val catsJson = JSONArray()
        for (cat in eligibleCategories) {
            catsJson.put(
                JSONObject()
                    .put("id", cat.id)
                    .put("name", cat.name)
                    .put("type", cat.type.name)
            )
        }
        return """
            Current Date: $todayIsoDate
            Default Currency: $defaultCurrency
            Eligible User Categories (ONLY choose categoryId from this list or null if none fits):
            $catsJson
            
            User Input:
            $userText
        """.trimIndent()
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MAX_INPUT_CHARS = 4000
        private const val ATTEMPTS_PER_MODEL = 2
        private const val RETRY_BACKOFF_MS = 1500L

        /** Stable Gemini Flash models tried, in order, when the chosen model is overloaded. */
        private val GEMINI_FALLBACK_MODELS = listOf("gemini-3.6-flash", "gemini-3.5-flash-lite")

        private val SYSTEM_INSTRUCTION_JSON_PARSER = """
            أنت محلل معاملات مالية دقيق لتطبيق "مصروفي" (Masroofi AI) باللهجة المصرية والعربية والإنجليزية ورسائل البنوك والمحافظ.
            مهمتك تحويل نص المستخدم إلى قائمة معاملات مالية منفصلة بصيغة JSON فقط وفق المخطط التالي:
            {
              "transactions": [
                {
                  "description": "وصف مختصر للصنف",
                  "amount": "20.00",
                  "currency": "EGP",
                  "type": "EXPENSE أو INCOME",
                  "date": "YYYY-MM-DD",
                  "categoryId": "معرف تصنيف موجود فقط أو null",
                  "walletId": "CASH أو INSTAPAY أو MOBILE_WALLET أو BANK_CARD",
                  "notes": "",
                  "confidence": 0.95
                }
              ],
              "needsClarification": false,
              "clarificationQuestion": null
            }
            قواعد صارمة:
            1. افصل كل عملية شراء أو دخل مستقلة في عنصر منفصل ولا تدمج مشتريات غير مترابطة.
            2. لا تخترع أي مبلغ غير مذكور؛ إذا لم يُذكر المبلغ اجعل amount مساوياً "" واجعل needsClarification = true.
            3. احسب التواريخ النسبية مثل (امبارح، أمس، أول امبارح) نسبةً إلى Current Date.
            4. اختر categoryId فقط من قائمة التصنيفات المتاحة المطابقة لنوع المعاملة (EXPENSE أو INCOME)، وإذا لم يوجد تصنيف مناسب اجعل categoryId = null.
            5. حدد walletId حسب وسيلة الدفع المذكورة: INSTAPAY لـ (انستاباي/InstaPay)، و MOBILE_WALLET لـ (فودافون كاش/اتصالات كاش/اورنج كاش/محفظة/فوري)، و BANK_CARD لـ (بطاقة/فيزا/ماستركارد/كارت)، وإلا اجعلها CASH.
        """.trimIndent()

        val sharedOkHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build()
        }
    }
}
