package io.legado.app.ui.book.bookmark

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.components.list.TextCard

/**
 * 书签列表适配器（Compose 通道）。
 *
 * 迁移前：`RecyclerAdapter<Bookmark, ItemBookmarkBinding>`，行绑 `item_bookmark.xml`。
 * 迁移后：[ComposeRowAdapter] 挂 F5 [TextCard]；章节名 / 书目 / 摘录三行由组件 `lines` 承接，
 * 空文本行由 `takeIf { it.isNotEmpty() }` 过滤，与旧 `gone(...)` 隐藏口径一致。
 * 交互原样保留：
 * - 整行点击 → [Callback.onItemClick]（旧 `binding.root.onClick`，携带位置）
 * - 整行长按 → [Callback.onItemLongClick]（旧 `binding.root.onLongClick`，携带位置，返回是否消费）
 *
 * 分组头口径：[getHeaderText] / [isItemHeader] 原样保留，供书签分组装饰器使用。
 */
class BookmarkAdapter(context: Context, val callback: Callback) :
    ComposeRowAdapter<Bookmark>(
        context = context,
        onLongClick = { item, pos -> callback.onItemLongClick(item, pos) },
        content = { item, pos ->
            TextCard(
                title = item.chapterName,
                lines = listOfNotNull(
                    item.bookText.takeIf { it.isNotEmpty() },
                    item.content.takeIf { it.isNotEmpty() },
                ),
                modifier = Modifier.fillMaxWidth(),
                onRow = { callback.onItemClick(item, pos) },
            )
        },
    ) {

    override val diffItemCallback: DiffUtil.ItemCallback<Bookmark> =
        object : DiffUtil.ItemCallback<Bookmark>() {
            override fun areItemsTheSame(oldItem: Bookmark, newItem: Bookmark): Boolean =
                oldItem.chapterIndex == newItem.chapterIndex &&
                    oldItem.chapterPos == newItem.chapterPos &&
                    oldItem.chapterName == newItem.chapterName

            override fun areContentsTheSame(oldItem: Bookmark, newItem: Bookmark): Boolean =
                oldItem == newItem
        }

    fun getHeaderText(position: Int): String {
        return with(getItem(position)) {
            "${this?.bookName ?: ""}(${this?.bookAuthor ?: ""})"
        }
    }

    fun isItemHeader(position: Int): Boolean {
        if (position == 0) return true
        val lastItem = getItem(position - 1)
        val curItem = getItem(position)
        return !(lastItem?.bookName == curItem?.bookName &&
            lastItem?.bookAuthor == curItem?.bookAuthor)
    }

    interface Callback {

        fun onItemClick(bookmark: Bookmark, position: Int)
        fun onItemLongClick(bookmark: Bookmark, position: Int): Boolean

    }

}
