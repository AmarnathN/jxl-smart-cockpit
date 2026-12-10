package dev.jxl.smart_cockpit

import android.content.Context
import android.location.Geocoder
import android.net.Uri
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory

internal class DestinationMaps : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
    override fun create(context: Context, viewId: Int, args: Any?): PlatformView =
        DestinationMap(context, args as? String ?: "")
}

private class DestinationMap(context: Context, query: String) : PlatformView {
    private val frame = FrameLayout(context)
    private val web = WebView(context)
    private val status = TextView(context).apply { gravity = android.view.Gravity.CENTER }
    @Volatile private var disposed = false

    init {
        frame.addView(web)
        frame.addView(status)
        status.text = "Finding destination…"
        web.visibility = View.INVISIBLE
        web.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    status.text = "Map unavailable"
                    status.visibility = View.VISIBLE
                    web.visibility = View.INVISIBLE
                }
            }
        }
        Thread {
            @Suppress("DEPRECATION")
            val place = try {
                if (query.length in 1..250 && Geocoder.isPresent())
                    Geocoder(context.applicationContext).getFromLocationName(query, 1)?.firstOrNull()
                else null
            } catch (_: Exception) { null }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (!disposed) {
                    if (place == null || !place.hasLatitude() || !place.hasLongitude()) {
                        status.text = "Destination could not be located"
                    } else {
                        val y = place.latitude
                        val x = place.longitude
                        val box = listOf((x-.02).coerceAtLeast(-180.0), (y-.012).coerceAtLeast(-85.0),
                            (x+.02).coerceAtMost(180.0), (y+.012).coerceAtMost(85.0)).joinToString(",")
                        val url = Uri.parse("https://www.openstreetmap.org/export/embed.html").buildUpon()
                            .appendQueryParameter("bbox", box).appendQueryParameter("layer", "mapnik")
                            .appendQueryParameter("marker", "$y,$x").build()
                        status.visibility = View.GONE
                        web.visibility = View.VISIBLE
                        web.loadUrl(url.toString())
                    }
                }
            }
        }.start()
    }

    override fun getView(): View = frame
    override fun dispose() {
        disposed = true
        frame.removeView(web)
        web.stopLoading()
        web.destroy()
    }
}
