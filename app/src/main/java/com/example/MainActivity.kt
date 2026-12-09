package com.example

import android.app.Activity
import android.content.pm.ActivityInfo
import java.io.ByteArrayInputStream
import android.os.Bundle
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {
    private lateinit var game: WebView

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        game = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(135, 191, 199))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = true
            isFocusableInTouchMode = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportMultipleWindows(false)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.host != "aetherwild.local"

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val uri = request.url
                    if (uri.host != "aetherwild.local") return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(byteArrayOf()))
                    val relative = uri.path.orEmpty().removePrefix("/")
                    if (relative.contains("..") || relative.isBlank()) return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(byteArrayOf()))
                    val mime = when {
                        relative.endsWith(".html") -> "text/html"
                        relative.endsWith(".js") -> "application/javascript"
                        relative.endsWith(".css") -> "text/css"
                        relative.endsWith(".json") -> "application/json"
                        relative.endsWith(".svg") -> "image/svg+xml"
                        else -> "application/octet-stream"
                    }
                    return try {
                        WebResourceResponse(mime, "utf-8", assets.open("game/$relative"))
                    } catch (_: Exception) {
                        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(byteArrayOf()))
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    Log.d("Aetherwild", "${message.message()} (${message.sourceId()}:${message.lineNumber()})")
                    return true
                }
            }
            loadUrl("https://aetherwild.local/index.html")
        }
        setContentView(game)
    }

    override fun onResume() { super.onResume(); if (::game.isInitialized) game.onResume() }
    override fun onPause() { if (::game.isInitialized) game.onPause(); super.onPause() }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::game.isInitialized) game.evaluateJavascript("window.Aetherwild&&window.Aetherwild.menu()", null)
        else super.onBackPressed()
    }
}
