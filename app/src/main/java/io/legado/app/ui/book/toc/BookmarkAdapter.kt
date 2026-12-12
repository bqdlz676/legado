package io.legado.app.ui.book.toc

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.components.list.TextCard

/**
 * 目录页 · 书签列表适配器（Compose 通道）。
 *
 * 迁移前：`RecyclerAdapter<Bookmark, ItemBookmarkBinding>`，行绑 `item_bookmark.xml`。
 * 迁移后：[ComposeRowAdapter] 挂 F5 [TextCard]；行内三行结构（章节名 / 书目 / 摘录）由组件
 * `lines` 承接。交互原样保留：
 * - 整行点击 → [Callback.onClick]（旧 `binding.root.setOnClickListener`）
 * - 整行长按 → [Callback.onLongClick]（旧 `binding.root.onLongClick`，携带位置）
 */
class BookmarkAdapter(context: Context, val callback: Callback) :
    ComposeRowAdapter<Bookmark>(
        context = context,
        onLongClick = { item, pos -> callback.onLongClick(item, pos); true },
        content = { item, _ ->
            TextCard(
                title = item.chapterName,
                lines = listOfNotNull(
                    item.bookText.takeIf { it.isNotEmpty() },
                    item.content.takeIf { it.isNotEmpty() },
                ),
                modifier = Modifier.fillMaxWidth(),
                onRow = { callback.onClick(item) },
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

    interface Callback {
        fun onClick(bookmark: Bookmark)
        fun onLongClick(bookmark: Bookmark, pos: Int)
    }
}
