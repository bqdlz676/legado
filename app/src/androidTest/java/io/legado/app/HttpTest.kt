package io.legado.app

import android.webkit.WebSettings
import android.webkit.WebView
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.runOnUI
import org.junit.Test
import splitties.init.appCtx

class HttpTest {

    @Test
    fun test() {
        webViewDownloadTest()
    }

    private fun webViewDownloadTest() {
        runOnUI {
            val webView = WebView(appCtx)
            val settings = webView.settings
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.blockNetworkImage = true
            settings.userAgentString = AppConfig.userAgent
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                print(url)
                webView.destroy()
            }
            webView.loadUrl("https://gj.legado.cc/legado/?url=https://miaogongzi.lanzout.com/iITmP0s7y26d&type=down")
        }
    }


}
