package io.legado.app.ui.book.cache

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.R
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.data.entities.Book
import io.legado.app.help.book.isLocal
import io.legado.app.model.CacheBook
import io.legado.app.ui.components.list.InfoAction
import io.legado.app.ui.components.list.InfoLeading
import io.legado.app.ui.components.list.InfoRow

/**
 * 缓存下载管理列表适配器（Compose 通道）。
 *
 * 迁移前：`DiffRecyclerAdapter<Book, ItemDownloadBinding>`，行绑 `item_download.xml`。
 * 迁移后：[ComposeRowAdapter] 挂 F4 [InfoRow]。交互原样保留：
 * - 下载 / 暂停按钮（旧 `ivDownload` 点击）→ [InfoAction.PLAY]，起停口径与旧逻辑一致
 * - 导出按钮（旧 `tvExport` 点击）→ [InfoAction.EXPORT]，回传行位置
 * - 导出进度条 / 导出消息行由组件 `progress` / `lines` 承接
 *
 * 承接口径：空列表由宿主 [CacheActivity] 的数据流兜底；加载更多 / 错误态在刷新布局层处理，
 * 适配器不持有分页状态。
 */
class CacheAdapter(context: Context, private val callBack: CallBack) :
    ComposeRowAdapter<Book>(
        context = context,
        content = { item, position ->
            val msg = callBack.exportMsg(item.bookUrl)
            val progress = callBack.exportProgress(item.bookUrl)?.let {
                it.toFloat() / item.totalChapterNum.coerceAtLeast(1)
            }
            InfoRow(
                title = item.name,
                subtitle = context.getString(R.string.author_show, item.getRealAuthor()),
                lines = listOfNotNull(cacheStatus(context, callBack.cacheChapters, item), msg),
                leading = InfoLeading.NONE,
                actions = setOf(InfoAction.PLAY, InfoAction.EXPORT),
                actionLabel = context.getString(R.string.export),
                progress = progress,
                modifier = Modifier.fillMaxWidth(),
                onRow = {},
                onAction = { action ->
                    when (action) {
                        InfoAction.PLAY -> toggleCache(context, item)
                        InfoAction.EXPORT -> callBack.export(position)
                        else -> Unit
                    }
                },
            )
        },
    ) {

    override val diffItemCallback: DiffUtil.ItemCallback<Book> =
        object : DiffUtil.ItemCallback<Book>() {
            override fun areItemsTheSame(oldItem: Book, newItem: Book): Boolean =
                oldItem.bookUrl == newItem.bookUrl

            override fun areContentsTheSame(oldItem: Book, newItem: Book): Boolean =
                oldItem.name == newItem.name && oldItem.author == newItem.author
        }

    interface CallBack {
        val cacheChapters: HashMap<String, HashSet<String>>
        fun export(position: Int)
        fun exportProgress(bookUrl: String): Int?
        fun exportMsg(bookUrl: String): String?
    }
}

/** 行状态文案：本地书 / 已缓存章数 / 下载中兜底；不依赖适配器可变状态，提顶层避免构造期捕获子类 this。 */
private fun cacheStatus(
    context: Context,
    cacheChapters: HashMap<String, HashSet<String>>,
    item: Book,
): String = when {
    item.isLocal -> context.getString(R.string.local_book)
    else -> cacheChapters[item.bookUrl]?.let {
        context.getString(R.string.download_count, it.size, item.totalChapterNum)
    } ?: context.getString(R.string.loading)
}

/** 下载 / 暂停起停：口径与旧 `ivDownload` 点击一致；纯回调封装，提顶层避免构造期捕获子类 this。 */
private fun toggleCache(context: Context, book: Book) {
    CacheBook.cacheBookMap[book.bookUrl]?.let {
        if (!it.isStop()) {
            CacheBook.remove(context, book.bookUrl)
        } else {
            CacheBook.start(context, book, 0, book.lastChapterIndex)
        }
    } ?: CacheBook.start(context, book, 0, book.lastChapterIndex)
}
