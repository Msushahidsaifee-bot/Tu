package com.example.ai

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.model.BrowserTestReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class HeadlessBrowserTester(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun testUrl(url: String): BrowserTestReport {
        val httpCheck = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    resp.code to resp.body?.string().orEmpty()
                }
            }.getOrElse { 0 to (it.message ?: "Connection failed") }
        }
        val httpStatus = httpCheck.first
        val rawBody = httpCheck.second
        val phpErrorDetected = rawBody.contains("PHP Error:", ignoreCase = true) ||
            rawBody.contains("Parse error", ignoreCase = true) ||
            rawBody.contains("Fatal error", ignoreCase = true)

        if (httpStatus == 0) {
            return BrowserTestReport(
                url = url,
                httpStatus = 0,
                pageTitle = "",
                consoleErrors = listOf("Server unreachable: $rawBody"),
                consoleLogs = emptyList(),
                domPreview = "",
                phpErrorDetected = false,
                passed = false
            )
        }

        val webViewResult = withTimeoutOrNull(10_000L) {
            withContext(Dispatchers.Main) {
                runWebViewCheck(url, httpStatus, phpErrorDetected)
            }
        }

        return webViewResult ?: BrowserTestReport(
            url = url,
            httpStatus = httpStatus,
            pageTitle = "Timeout",
            consoleErrors = listOf("Page load timed out after 10s"),
            consoleLogs = emptyList(),
            domPreview = rawBody.take(300),
            phpErrorDetected = phpErrorDetected,
            passed = false
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runWebViewCheck(
        url: String,
        initialHttpStatus: Int,
        phpErrorDetected: Boolean
    ): BrowserTestReport = suspendCancellableCoroutine { cont ->
        val consoleErrors = mutableListOf<String>()
        val consoleLogs = mutableListOf<String>()
        var resolvedStatus = initialHttpStatus
        var finished = false
        val handler = Handler(Looper.getMainLooper())

        val webView = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                    if (cm != null) {
                        val entry = "[line ${cm.lineNumber()}] ${cm.message()}"
                        if (cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            consoleErrors.add(entry)
                        } else {
                            consoleLogs.add(entry)
                        }
                    }
                    return true
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        consoleErrors.add("Load Error: ${error?.description}")
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    val code = errorResponse?.statusCode ?: 500
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (request?.isForMainFrame == true) resolvedStatus = code
                    consoleErrors.add("HTTP $code on $reqUrl")
                }

                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                    if (finished) return
                    handler.postDelayed({
                        if (finished) return@postDelayed
                        finished = true
                        view?.evaluateJavascript(
                            "(function(){return JSON.stringify({title:document.title||'',text:(document.body&&document.body.innerText||'').slice(0,500)});})()"
                        ) { jsonRaw ->
                            val parsed = parseDomJson(jsonRaw)
                            val passed = resolvedStatus in 200..399 &&
                                !phpErrorDetected &&
                                consoleErrors.isEmpty()
                            view.destroy()
                            if (cont.isActive) {
                                cont.resume(
                                    BrowserTestReport(
                                        url = url,
                                        httpStatus = resolvedStatus,
                                        pageTitle = parsed.first,
                                        consoleErrors = consoleErrors.toList(),
                                        consoleLogs = consoleLogs.toList(),
                                        domPreview = parsed.second,
                                        phpErrorDetected = phpErrorDetected,
                                        passed = passed
                                    )
                                )
                            }
                        }
                    }, 650L)
                }
            }
        }

        cont.invokeOnCancellation {
            handler.removeCallbacksAndMessages(null)
            runCatching { webView.destroy() }
        }
        webView.loadUrl(url)
    }

    private fun parseDomJson(raw: String?): Pair<String, String> {
        if (raw.isNullOrBlank() || raw == "null") return "" to ""
        return runCatching {
            val unquoted = org.json.JSONTokener(raw).nextValue().toString()
            val obj = org.json.JSONObject(unquoted)
            obj.optString("title") to obj.optString("text")
        }.getOrElse { "" to raw.take(300) }
    }
}
