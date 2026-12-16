package io.legado.app.help.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import io.legado.app.R

/**
 * 进度 4×3 组件：沿用 4×1 的书名、朱砂竖线、章名，下接最近点过的 5 个生字竖排列表。
 * 生字不足 5 个只显示有的；全空显示占位行。
 */
class WidgetProgress4x3Provider : LegadoWidgetProvider() {

    override val layoutRes: Int = R.layout.widget_progress_4x3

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

        val charSlots = listOf(
            R.id.widget_char_1,
            R.id.widget_char_2,
            R.id.widget_char_3,
            R.id.widget_char_4,
            R.id.widget_char_5,
        )
        charSlots.forEachIndexed { index, slotId ->
            val char = state.recentChars.getOrNull(index)
            if (char == null) {
                views.setViewVisibility(slotId, View.INVISIBLE)
            } else {
                views.setViewVisibility(slotId, View.VISIBLE)
                views.setTextViewText(slotId, char)
            }
        }
        val placeholderVisibility = if (state.showCharPlaceholder) View.VISIBLE else View.GONE
        views.setViewVisibility(R.id.widget_chars_placeholder, placeholderVisibility)
    }
}
