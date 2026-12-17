package io.legado.app.help.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import io.legado.app.R

/**
 * 进度 4×1 组件：书名两行 + 朱砂进度竖线 + 当前章名。
 * 进度占比到竖线高度的映射由后续美化层接自定义 RemoteViews 视图；壳层先负责显隐与文案兜底。
 */
class WidgetProgress4x1Provider : LegadoWidgetProvider() {

    override val layoutRes: Int = R.layout.widget_progress_4x1

    override fun bind(context: Context, views: RemoteViews) {
        val raw = WidgetProviderRegistry.get().progress()
        val state = widgetProgressLines(
            bookName = raw.bookName,
            chapterName = raw.chapterName,
            progressFraction = raw.progressFraction,
            recentChars = raw.recentChars,
        )
        val bookText = if (state.showBookPlaceholder) {
            context.getString(R.string.widget_progress_placeholder)
        } else {
            state.bookName.orEmpty()
        }
        views.setTextViewText(R.id.widget_progress_book, bookText)
        views.setTextViewText(R.id.widget_progress_chapter, state.chapterName.orEmpty())
        val barVisibility = if (state.progressFraction == null) View.INVISIBLE else View.VISIBLE
        views.setViewVisibility(R.id.widget_progress_bar, barVisibility)
    }
}
