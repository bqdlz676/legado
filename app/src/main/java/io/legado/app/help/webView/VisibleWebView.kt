package io.legado.app.help.webView

import android.content.Context
import android.util.AttributeSet
import android.webkit.WebView

/**
 * 由原 ui.rss.read.VisibleWebView 迁移至 WebView 池所在包；可见性行为保持不变。
 */
class VisibleWebView(
    context: Context,
    attrs: AttributeSet? = null
) : WebView(context, attrs) {

    var hasBeenAttachedToWindow = false
        private set

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        hasBeenAttachedToWindow = true
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(VISIBLE)
    }

}
