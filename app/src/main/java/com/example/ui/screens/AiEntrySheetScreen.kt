package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.CategoryEntity
import com.example.data.local.DefaultWallets
import com.example.data.local.TransactionType
import com.example.domain.MoneyUtils
import com.example.domain.ai.ProposedTransactionDraft
import com.example.ui.components.IsoDateSelectorField
import com.example.ui.speech.MasroofiSpeechHelper
import com.example.ui.speech.SpeechRecognitionState
import com.example.ui.theme.MasroofiFinanceTheme
import com.example.ui.theme.MasroofiIcons
import com.example.ui.viewmodel.MasroofiUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiEntrySheetScreen(
    uiState: MasroofiUiState,
    onClose: () -> Unit,
    onUpdateInputText: (String) -> Unit,
    onAppendSpeechText: (String) -> Unit,
    onAnalyzeInput: (Boolean) -> Unit,
    onUpdateDraft: (ProposedTransactionDraft) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onCancelReview: () -> Unit,
    onSaveAllReviewed: () -> Unit
) {
    BackHandler { onClose() }

    val financeColors = MasroofiFinanceTheme.colors
    val context = LocalContext.current
    var speechState by remember { mutableStateOf(SpeechRecognitionState()) }

    val speechHelper = remember(context) {
        MasroofiSpeechHelper(
            context = context,
            onStateChanged = { speechState = it },
            onFinalTextRecognized = { recognized ->
                onAppendSpeechText(recognized)
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            speechHelper.stopListening()
        }
    }

    val systemRecognizerIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val top = matches?.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            if (top.isNotEmpty()) {
                onAppendSpeechText(top)
            } else {
                speechState = speechState.copy(errorMessage = "لم يتم التقاط نص من الإملاء الصوتي.")
            }
        }
    }

    val startVoiceInput = {
        if (speechHelper.isAvailable()) {
            speechHelper.startListening("ar-EG")
        } else {
            try {
                systemRecognizerIntentLauncher.launch(speechHelper.buildFallbackRecognizerIntent("ar-EG"))
            } catch (_: Exception) {
                speechState = speechState.copy(
                    errorMessage = "خدمة التعرف على الصوت غير مدعومة أو غير مثبتة على هذا الجهاز."
                )
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceInput()
        } else {
            speechState = speechState.copy(
                errorMessage = "تم رفض إذن الميكروفون. يمكنك كتابة المعاملات نصياً أو منح الإذن عند الحاجة."
            )
        }
    }

    val samplePrompts = listOf(
        "اشتريت طماطم بعشرين جنيه وعلبة جبنة بخمسة وأربعين جنيه ودفعت تاكسي عشرين جنيه",
        "طماطم 20\nجبنة 45\nتاكسي 20\nقهوة 25",
        "قبضت 8000 جنيه مرتب انستاباي ودفعت إيجار 2000 جنيه كاش"
    )

    val activeCategories = remember(uiState.categories) {
        uiState.categories.filter { !it.isArchived }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "الإدخال الذكي والصوتي",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "يفهم العامية المصرية، التواريخ النسبية، ورسائل البنوك",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("ai_entry_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ai_entry_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Privacy & Provider Transparency Notice
            item {
                val hasRemoteKey = (uiState.preferences.selectedProvider.name == "GEMINI" && uiState.hasGeminiKey) ||
                    (uiState.preferences.selectedProvider.name == "OPENROUTER" && uiState.hasOpenRouterKey)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (hasRemoteKey && uiState.preferences.aiEnabled) {
                                "تنبيه الخصوصية: يُرسل النص المدخل وأسماء تصنيفاتك فقط إلى (${uiState.preferences.selectedProvider.name}) دون سجل معاملاتك السابق."
                            } else {
                                "الوضع المحلي النشط: يعمل محلل مصروفي الذكي بالكامل على جهازك دون إنترنت."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Input Card with Speech-to-Text & Clipboard Paste
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.aiInputText,
                            onValueChange = onUpdateInputText,
                            label = {
                                Text("اكتب أو انطق معاملاتك أو الصق رسالة البنك")
                            },
                            placeholder = {
                                Text("مثال: اشتريت امبارح طماطم بعشرين جنيه وكشف دكتور بمية وخمسين جنيه")
                            },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_input_textfield")
                        )

                        if (speechState.isListening) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("speech_listening_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (speechState.partialText.isNotBlank()) {
                                                "جاري الاستماع: ${speechState.partialText}"
                                            } else {
                                                "جاري الاستماع... تحدث الآن باللهجة المصرية"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    IconButton(onClick = { speechHelper.stopListening() }) {
                                        Icon(
                                            imageVector = MasroofiIcons.StopCircle,
                                            contentDescription = "إيقاف التسجيل",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }

                        if (speechState.errorMessage != null) {
                            Text(
                                text = speechState.errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("speech_error_text")
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AssistChip(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val rawPasted = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                    if (rawPasted.isNotEmpty()) {
                                        val capped = rawPasted.take(4000)
                                        onAppendSpeechText(capped)
                                        if (rawPasted.length > 4000) {
                                            speechState = speechState.copy(
                                                errorMessage = "تم اقتصاص النص الملصوق إلى الحد الأقصى الآمن (4000 حرف)."
                                            )
                                        }
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = MasroofiIcons.ContentPaste,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text("لصق رسالة بنك/انستاباي", style = MaterialTheme.typography.labelSmall)
                                }
                            )
                            samplePrompts.forEachIndexed { idx, sample ->
                                AssistChip(
                                    onClick = { onUpdateInputText(sample) },
                                    label = {
                                        Text(
                                            text = when (idx) {
                                                0 -> "مثال 1: طماطم وجبنة"
                                                1 -> "مثال 2: عدة أسطر"
                                                else -> "مثال 3: مرتب وإيجار"
                                            },
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    modifier = Modifier.testTag("ai_sample_chip_$idx")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (speechState.isListening) {
                                        speechHelper.stopListening()
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            startVoiceInput()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("ai_mic_button")
                            ) {
                                Icon(
                                    imageVector = if (speechState.isListening) MasroofiIcons.StopCircle else MasroofiIcons.Mic,
                                    contentDescription = "إدخال صوتي بالميكروفون"
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (speechState.isListening) "إيقاف" else "صوت", maxLines = 1)
                            }

                            Button(
                                onClick = { onAnalyzeInput(false) },
                                enabled = !uiState.isAiParsing,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("ai_analyze_button")
                            ) {
                                if (uiState.isAiParsing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("جاري التحليل...", maxLines = 1)
                                } else {
                                    Icon(imageVector = MasroofiIcons.AutoAwesome, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تحليل المعاملات", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.aiErrorMessage != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_error_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = MasroofiIcons.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = uiState.aiErrorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (uiState.canFallbackToLocalParser) {
                                FilledTonalButton(
                                    onClick = { onAnalyzeInput(true) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("ai_fallback_local_button")
                                ) {
                                    Icon(imageVector = MasroofiIcons.OfflineBolt, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("المتابعة فوراً بالمحلل المحلي (بدون إنترنت)")
                                }
                            }
                        }
                    }
                }
            }

            // Redesigned Non-Colliding 3-Column Batch Review Section
            val parseResult = uiState.aiParseResult
            if (parseResult != null && parseResult.proposals.isNotEmpty()) {
                val currencySymbol = uiState.preferences.currencySymbol
                val expenseMinor = parseResult.proposals
                    .filter { it.type == TransactionType.EXPENSE }
                    .sumOf { it.amountMinorUnits ?: 0L }
                val incomeMinor = parseResult.proposals
                    .filter { it.type == TransactionType.INCOME }
                    .sumOf { it.amountMinorUnits ?: 0L }
                val netMinor = incomeMinor - expenseMinor
                val allValid = parseResult.proposals.all { it.isValidToSave }

                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(18.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_preview_summary_header")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "مراجعة المعاملات المقترحة (${parseResult.proposals.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = parseResult.providerSourceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            // Equal-Height 3-Column Summary Strip (Zero Collision!)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BatchStatBox(
                                    label = "الدخل",
                                    value = MoneyUtils.formatMinorUnits(incomeMinor, currencySymbol, showPlusSign = true),
                                    bgColor = financeColors.incomeContainer,
                                    textColor = financeColors.income,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                BatchStatBox(
                                    label = "المصروفات",
                                    value = MoneyUtils.formatMinorUnits(expenseMinor, currencySymbol),
                                    bgColor = financeColors.expenseContainer,
                                    textColor = financeColors.expense,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                BatchStatBox(
                                    label = "الصافي",
                                    value = MoneyUtils.formatMinorUnits(netMinor, currencySymbol, showPlusSign = true),
                                    bgColor = MaterialTheme.colorScheme.surfaceVariant,
                                    textColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }

                            if (parseResult.clarificationQuestion != null) {
                                Text(
                                    text = "تنبيه: ${parseResult.clarificationQuestion}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = financeColors.warning,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                items(
                    items = parseResult.proposals,
                    key = { it.draftId }
                ) { draft ->
                    ProposedDraftEditorCard(
                        draft = draft,
                        activeCategories = activeCategories,
                        currencySymbol = currencySymbol,
                        onUpdateDraft = onUpdateDraft,
                        onRemoveDraft = { onRemoveDraft(draft.draftId) }
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancelReview,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 50.dp)
                                .testTag("ai_cancel_batch_button")
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إلغاء", maxLines = 1)
                        }

                        Button(
                            onClick = onSaveAllReviewed,
                            enabled = allValid,
                            modifier = Modifier
                                .weight(1.5f)
                                .defaultMinSize(minHeight = 50.dp)
                                .testTag("ai_save_batch_button")
                        ) {
                            Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("حفظ الكل (${parseResult.proposals.size})", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchStatBox(
    label: String,
    value: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.85f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProposedDraftEditorCard(
    draft: ProposedTransactionDraft,
    activeCategories: List<CategoryEntity>,
    currencySymbol: String,
    onUpdateDraft: (ProposedTransactionDraft) -> Unit,
    onRemoveDraft: () -> Unit
) {
    val financeColors = MasroofiFinanceTheme.colors
    val targetCatType = if (draft.type == TransactionType.INCOME && draft.isRefundOffset) {
        TransactionType.EXPENSE
    } else {
        draft.type
    }
    val eligibleForType = remember(activeCategories, targetCatType) {
        activeCategories.filter { it.type == targetCatType }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_draft_card_${draft.draftId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = draft.type == TransactionType.EXPENSE,
                        onClick = {
                            val newCat = activeCategories
                                .firstOrNull { it.type == TransactionType.EXPENSE }?.id
                            onUpdateDraft(
                                draft.copy(
                                    type = TransactionType.EXPENSE,
                                    isRefundOffset = false,
                                    categoryId = newCat
                                )
                            )
                        },
                        label = { Text("مصروف") }
                    )
                    FilterChip(
                        selected = draft.type == TransactionType.INCOME,
                        onClick = {
                            val newCat = activeCategories
                                .firstOrNull { it.type == TransactionType.INCOME }?.id
                            onUpdateDraft(
                                draft.copy(
                                    type = TransactionType.INCOME,
                                    categoryId = newCat
                                )
                            )
                        },
                        label = { Text("دخل") }
                    )
                }

                IconButton(
                    onClick = onRemoveDraft,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("remove_draft_${draft.draftId}")
                ) {
                    Icon(
                        imageVector = MasroofiIcons.DeleteOutline,
                        contentDescription = "حذف هذه المعاملة المقترحة",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (draft.isAmbiguous && draft.ambiguityReason != null) {
                Surface(
                    color = financeColors.warningContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = MasroofiIcons.WarningAmber,
                            contentDescription = null,
                            tint = financeColors.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = draft.ambiguityReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = financeColors.warning,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft.description,
                    onValueChange = { onUpdateDraft(draft.copy(description = it)) },
                    label = { Text("الوصف") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )

                OutlinedTextField(
                    value = draft.amountText,
                    onValueChange = { onUpdateDraft(draft.copy(amountText = it)) },
                    label = { Text("المبلغ ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = draft.amountMinorUnits == null || draft.amountMinorUnits <= 0L,
                    modifier = Modifier.weight(1f)
                )
            }

            IsoDateSelectorField(
                isoDate = draft.isoDate,
                onIsoDateChange = { onUpdateDraft(draft.copy(isoDate = it)) },
                showQuickChips = true
            )

            Text(
                text = "المحفظة:",
                style = MaterialTheme.typography.labelMedium
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DefaultWallets.all.forEach { w ->
                    FilterChip(
                        selected = draft.walletId == w.id,
                        onClick = { onUpdateDraft(draft.copy(walletId = w.id)) },
                        label = { Text(w.arabicName) }
                    )
                }
            }

            if (draft.type == TransactionType.INCOME) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val toggled = !draft.isRefundOffset
                            val targetType = if (toggled) TransactionType.EXPENSE else TransactionType.INCOME
                            val newCat = activeCategories.firstOrNull { it.type == targetType }?.id
                            onUpdateDraft(draft.copy(isRefundOffset = toggled, categoryId = newCat))
                        }
                ) {
                    Checkbox(
                        checked = draft.isRefundOffset,
                        onCheckedChange = { checked ->
                            val targetType = if (checked) TransactionType.EXPENSE else TransactionType.INCOME
                            val newCat = activeCategories.firstOrNull { it.type == targetType }?.id
                            onUpdateDraft(draft.copy(isRefundOffset = checked, categoryId = newCat))
                        }
                    )
                    Text(
                        text = "استرداد يُخصم من مصروفات التصنيف",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Text(
                text = "التصنيف:",
                style = MaterialTheme.typography.labelMedium
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = draft.categoryId == null,
                    onClick = { onUpdateDraft(draft.copy(categoryId = null)) },
                    label = { Text("غير مصنف") }
                )
                eligibleForType.forEach { cat ->
                    FilterChip(
                        selected = draft.categoryId == cat.id,
                        onClick = { onUpdateDraft(draft.copy(categoryId = cat.id)) },
                        label = { Text(cat.name) }
                    )
                }
            }
        }
    }
}
