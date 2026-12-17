package io.legado.app.help.widget

import android.content.Context
import android.widget.RemoteViews
import io.legado.app.R

/**
 * 诗句 2×1 组件：竖排诗句，墨色纸白底。
 * 竖排逐列排版与出处行留给后续美化层；壳层只绑定正文或占位文案。
 */
class WidgetPoem2x1Provider : LegadoWidgetProvider() {

    override val layoutRes: Int = R.layout.widget_poem_2x1

    override fun bind(context: Context, views: RemoteViews) {
        val poem = WidgetProviderRegistry.get().poem()
        val state = widgetPoemLines(poem)
        val text = if (state.showPlaceholder) {
            context.getString(R.string.widget_poem_placeholder)
        } else {
            state.lines.firstOrNull().orEmpty()
        }
        views.setTextViewText(R.id.widget_poem_text, text)
    }
}
