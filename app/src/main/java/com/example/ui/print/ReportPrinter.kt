package com.example.ui.print

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Prints self-contained HTML reports using an off-screen [WebView] and Android's [PrintManager],
 * which natively supports both physical printers and "Save as PDF".
 */
object ReportPrinter {

    // Strong reference retained until printing starts so the off-screen WebView is not GC'd
    // before WebViewClient.onPageFinished fires.
    private var activeWebView: WebView? = null

    fun printHtml(
        context: Context,
        html: String,
        jobName: String,
        onError: (String) -> Unit = {}
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            onError("خدمة الطباعة غير متاحة على هذا الجهاز.")
            return
        }

        // Release the WebView from a previous (finished) print job
        activeWebView = null

        val webView = WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
        }
        activeWebView = webView

        var printStarted = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (printStarted || view == null) return
                printStarted = true
                try {
                    val printAdapter = view.createPrintDocumentAdapter(jobName)
                    val attributes = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .build()
                    printManager.print(jobName, printAdapter, attributes)
                } catch (e: Exception) {
                    activeWebView = null
                    onError("تعذر بدء الطباعة: ${e.message ?: "خطأ غير معروف"}")
                }
                // On success keep activeWebView alive: the print adapter renders pages
                // asynchronously from this WebView. It is replaced on the next print.
            }
        }

        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
