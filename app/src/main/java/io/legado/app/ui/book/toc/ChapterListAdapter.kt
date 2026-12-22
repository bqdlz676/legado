package io.legado.app.ui.book.toc

import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.TouchDelegate
import android.view.View
import android.view.ViewGroup
import androidx.core.view.updatePaddingRelative
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.R
import io.legado.app.base.adapter.DiffRecyclerAdapter
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.ReplaceBook
import io.legado.app.core.host.chapterlistpane.ChapterMark
import io.legado.app.core.host.chapterlistpane.ChapterRow
import io.legado.app.databinding.ItemChapterListBinding
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.lib.theme.ThemeUtils
import io.legado.app.lib.theme.accentColor
import io.legado.app.model.AudioCacheKey
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.gone
import io.legado.app.utils.longToastOnUi
import io.legado.app.utils.visible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class ChapterListAdapter(context: Context, val callback: Callback) :
    DiffRecyclerAdapter<TocListItem, ItemChapterListBinding>(context) {

    val cacheFileNames = hashSetOf<String>()
    val audioCacheKeys = hashSetOf<AudioCacheKey>()
    @Volatile
    private var displayTitleMap = ConcurrentHashMap<String, String>()
    private val handler = Handler(Looper.getMainLooper())
    private val baseStartPadding = 12.dpToPx()
    private val depthIndent = 10.dpToPx()
    private var released = false

    /** 多选模式与选中章序：由宿主 Fragment 持有口径，适配器只做行内渲染与回传。 */
    private var selectionMode = false
    private val selectedIndexes = mutableSetOf<Int>()

    /** 已有书签的章序：与阅读页共用 bookmarks 表，仅用于目录行可见标记。 */
    private val bookmarkedIndexes = mutableSetOf<Int>()

    /** 章节面板桥：越界驳回 / READ 让位 CURRENT / 倒序展示 / 重复已读幂等规则收口在 core。 */
    private val paneBridge = ChapterListPaneBridge()

    override val diffItemCallback: DiffUtil.ItemCallback<TocListItem>
        get() = object : DiffUtil.ItemCallback<TocListItem>() {

            override fun areItemsTheSame(
                oldItem: TocListItem,
                newItem: TocListItem,
            ): Boolean {
                return oldItem.key == newItem.key
            }

            override fun areContentsTheSame(
                oldItem: TocListItem,
                newItem: TocListItem,
            ): Boolean {
                if (oldItem::class != newItem::class || oldItem.depth != newItem.depth) {
                    return false
                }
                if (!sameChapterContent(oldItem.chapter, newItem.chapter) ||
                    oldItem.readingChapter?.index != newItem.readingChapter?.index) return false
                return when {
                    oldItem is TocListItem.Volume && newItem is TocListItem.Volume ->
                        oldItem.collapsed == newItem.collapsed &&
                                oldItem.chapterCount == newItem.chapterCount &&
                                oldItem.matchedCount == newItem.matchedCount &&
                                oldItem.matchedSelf == newItem.matchedSelf &&
                                oldItem.containsCurrentChapter == newItem.containsCurrentChapter

                    oldItem is TocListItem.Chapter && newItem is TocListItem.Chapter ->
                        oldItem.parentVolumeIndex == newItem.parentVolumeIndex

                    else -> false
                }
            }
        }

    private fun sameChapterContent(oldItem: BookChapter, newItem: BookChapter): Boolean {
        return oldItem.bookUrl == newItem.bookUrl &&
                oldItem.url == newItem.url &&
                oldItem.isVip == newItem.isVip &&
                oldItem.isPay == newItem.isPay &&
                oldItem.title == newItem.title &&
                oldItem.tag == newItem.tag &&
                oldItem.wordCount == newItem.wordCount &&
                oldItem.isVolume == newItem.isVolume
    }

    private var upDisplayTitleJob: Coroutine<*>? = null

    override fun onCurrentListChanged() {
        super.onCurrentListChanged()
        if (released) return
        syncPaneBridge()
        callback.onListChanged()
        callback.onItemsUpdated()
    }

    /** 目录行 → core 面板行：已读章经桥 MarkRead 回灌；选中索引经桥跳转，越界由桥驳回。 */
    private fun syncPaneBridge() {
        val current = callback.durChapterIndex()
        val rows = getItems().map { item ->
            ChapterRow(
                index = item.chapter.index,
                title = item.chapter.title,
                mark = ChapterMark.NONE,
            )
        }
        paneBridge.dataReady(rows)
        if (current in rows.indices) {
            paneBridge.jump(current)
            rows.filter { it.index < current }.forEach { paneBridge.markRead(it.index) }
        }
    }

    fun attach() {
        released = false
    }

    fun release() {
        released = true
        upDisplayTitleJob?.cancel()
        handler.removeCallbacksAndMessages(null)
    }

    fun clearDisplayTitle() {
        upDisplayTitleJob?.cancel()
        displayTitleMap = ConcurrentHashMap()
    }

    /** 进入 / 退出多选模式；退出时清空选中，不保留跨模式残留。 */
    fun setSelectionMode(mode: Boolean) {
        selectionMode = mode
        if (!mode) selectedIndexes.clear()
        notifyItemRangeChanged(0, itemCount, true)
    }

    fun setSelectedIndexes(indexes: Set<Int>) {
        selectedIndexes.clear()
        selectedIndexes.addAll(indexes)
        notifyItemRangeChanged(0, itemCount, true)
    }

    fun setBookmarkedIndexes(indexes: Set<Int>) {
        bookmarkedIndexes.clear()
        bookmarkedIndexes.addAll(indexes)
        notifyItemRangeChanged(0, itemCount, true)
    }

    fun upDisplayTitles(startIndex: Int) {
        if (released) return
        upDisplayTitleJob?.cancel()
        val displayTitleMap = displayTitleMap
        upDisplayTitleJob = Coroutine.async(callback.scope) {
            val book = callback.book ?: return@async
            val items = getItems()
            if (items.isEmpty()) return@async
            val safeStartIndex = startIndex.coerceIn(0, items.lastIndex)
            val replaceRules = ContentProcessor.get(book.name, book.origin).getTitleReplaceRules()
            val replaceBook = book.toReplaceBook()
            val useReplace = AppConfig.tocUiUseReplace && book.getUseReplaceRule()
            launch {
                for (i in safeStartIndex until items.size) {
                    updateDisplayTitle(
                        items, i, replaceRules, useReplace, replaceBook, displayTitleMap
                    )
                }
            }
            launch {
                for (i in safeStartIndex - 1 downTo 0) {
                    updateDisplayTitle(
                        items, i, replaceRules, useReplace, replaceBook, displayTitleMap
                    )
                }
            }
        }
    }

    private suspend fun updateDisplayTitle(
        items: List<TocListItem>,
        index: Int,
        replaceRules: List<io.legado.app.data.entities.ReplaceRule>,
        useReplace: Boolean,
        replaceBook: ReplaceBook,
        displayTitleMap: ConcurrentHashMap<String, String>,
    ) {
        val item = items[index]
        val chapter = item.readingChapter?.let { reading ->
            if (reading.index == item.chapter.index) item.chapter
            else item.chapter.copy(index = reading.index)
        } ?: item.chapter
        if (displayTitleMap[item.key] != null) return
        currentCoroutineContext().ensureActive()
        val displayTitle = chapter.getDisplayTitle(
            replaceRules,
            useReplace,
            replaceBook = replaceBook,
        )
        currentCoroutineContext().ensureActive()
        displayTitleMap[item.key] = displayTitle
        handler.post {
            if (displayTitleMap === this.displayTitleMap &&
                !released && getItem(index)?.key == item.key
            ) {
                notifyItemChanged(index, true)
            }
        }
    }

    private fun getDisplayTitle(item: TocListItem): String {
        return displayTitleMap[item.key] ?: item.chapter.title
    }

    override fun getViewBinding(parent: ViewGroup): ItemChapterListBinding {
        return ItemChapterListBinding.inflate(inflater, parent, false)
    }

    override fun convert(
        holder: ItemViewHolder,
        binding: ItemChapterListBinding,
        item: TocListItem,
        payloads: MutableList<Any>,
    ) {
        binding.run {
            val chapter = item.chapter
            val isVolume = item is TocListItem.Volume
            val isCurrentChapter = paneBridge.state().current == item.readingChapter?.index
            val cached = callback.isLocalBook || isVolume ||
                    if (callback.isAudioBook) {
                        !callback.isAudioCacheStateReady ||
                                audioCacheKeys.contains(AudioCacheKey.from(chapter))
                    } else {
                        cacheFileNames.contains(chapter.getFileName())
                    }
            tvChapterName.text = getDisplayTitle(item)
            val isBookmarked = chapter.index in bookmarkedIndexes
            val isSelected = chapter.index in selectedIndexes

            if (payloads.isEmpty()) {
                val isCurrentGroup = isCurrentChapter ||
                        (item is TocListItem.Volume && item.containsCurrentChapter)
                tvChapterItem.updatePaddingRelative(
                    start = baseStartPadding + item.depth * depthIndent
                )
                when {
                    // 当前章（含含当前章的卷组）：品牌强调色。
                    isCurrentGroup -> tvChapterName.setTextColor(context.accentColor)
                    // F-3：已读章（index < 已读章序，非卷组）：三级弱化灰，与未读主墨色分层；
                    // 卷组行不按已读态灰化，避免整组弱化丢失层级锚点。
                    !isVolume && chapter.index < callback.durChapterIndex() ->
                        tvChapterName.setTextColor(context.getCompatColor(R.color.secondaryText))
                    // 未读章：主墨色。
                    else -> tvChapterName.setTextColor(context.getCompatColor(R.color.primaryText))
                }
                if (isVolume) {
                    tvChapterItem.setBackgroundColor(context.getCompatColor(R.color.btn_bg_press))
                } else {
                    tvChapterItem.background =
                        ThemeUtils.resolveDrawable(context, android.R.attr.selectableItemBackground)
                }

                if (item is TocListItem.Volume) {
                    tvWordCount.gone()
                    tvTag.text = volumeSummary(item)
                    tvTag.visible()
                } else {
                    if (!chapter.tag.isNullOrEmpty()) {
                        tvTag.text = chapter.tag
                        tvTag.visible()
                    } else {
                        tvTag.gone()
                    }
                    if (AppConfig.tocCountWords && !chapter.wordCount.isNullOrEmpty()) {
                        tvWordCount.text = chapter.wordCount
                        tvWordCount.visible()
                    } else {
                        tvWordCount.gone()
                    }
                }

                if (chapter.isVip && !chapter.isPay && !isVolume) {
                    ivLocked.visible()
                } else {
                    ivLocked.gone()
                }

                if (item is TocListItem.Volume) {
                    ivChecked.gone()
                    ivBookmark.gone()
                    cbSelected.gone()
                    if (item.canToggle) {
                        ivVolumeArrow.setImageResource(
                            if (item.collapsed) R.drawable.ic_arrow_right
                            else R.drawable.ic_expand_more
                        )
                        ivVolumeArrow.visible()
                        endActions.contentDescription = context.getString(
                            if (item.collapsed) R.string.toc_expand_volume
                            else R.string.toc_collapse_volume
                        )
                        endActions.isFocusable = true
                        endActions.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    } else {
                        ivVolumeArrow.gone()
                        endActions.contentDescription = null
                        endActions.isFocusable = false
                        endActions.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }
                } else {
                    ivVolumeArrow.gone()
                    endActions.contentDescription = null
                    endActions.isFocusable = false
                    endActions.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    ivBookmark.visible()
                    ivBookmark.setImageResource(
                        if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark
                    )
                    ivBookmark.setColorFilter(
                        if (isBookmarked) context.accentColor
                        else context.getCompatColor(R.color.secondaryText)
                    )
                    ivBookmark.contentDescription = context.getString(
                        if (isBookmarked) R.string.bookmark_removed else R.string.bookmark_add
                    )
                    ivBookmark.setOnClickListener { callback.onToggleBookmark(chapter) }
                    cbSelected.visibility = if (selectionMode) View.VISIBLE else View.GONE
                    cbSelected.isChecked = isSelected
                }
                expandEndActionTouchTarget(binding)
            }
            if (!isVolume) upHasCache(binding, isCurrentChapter, cached)
            if (selectionMode) ivChecked.gone()
        }
    }

    private fun volumeSummary(item: TocListItem.Volume): String {
        val summary = if (item.matchedCount == null) {
            context.getString(R.string.all_chapter_num, item.chapterCount)
        } else if (item.matchedSelf && item.matchedCount == 0) {
            context.getString(R.string.toc_volume_title_match)
        } else {
            context.getString(
                R.string.toc_search_match_count,
                item.matchedCount,
                item.chapterCount,
            )
        }
        return item.chapter.tag
            ?.takeIf { it.isNotBlank() }
            ?.let { context.getString(R.string.toc_volume_tag_summary, it, summary) }
            ?: summary
    }

    override fun registerListener(holder: ItemViewHolder, binding: ItemChapterListBinding) {
        holder.itemView.setOnClickListener {
            getItem(holder.layoutPosition)?.let { item ->
                val readingChapter = item.readingChapter ?: return@let
                if (selectionMode) {
                    callback.onToggleSelect(readingChapter)
                    return@setOnClickListener
                }
                if (item is TocListItem.Volume && item.canToggle) {
                    callback.onVolumeToggled(item.chapter.index)
                } else {
                    callback.openChapter(readingChapter)
                }
            }
        }
        binding.endActions.setOnClickListener {
            getItem(holder.layoutPosition)?.let { item ->
                if (item is TocListItem.Volume && item.canToggle) {
                    callback.onVolumeToggled(item.chapter.index)
                } else {
                    item.readingChapter?.let(callback::openChapter)
                }
            }
        }
        holder.itemView.setOnLongClickListener {
            getItem(holder.layoutPosition)?.let { item ->
                val readingChapter = item.readingChapter
                if (readingChapter != null && item !is TocListItem.Volume) {
                    callback.onLongClickChapter(readingChapter)
                } else {
                    context.longToastOnUi(getDisplayTitle(item))
                }
            }
            true
        }
    }

    private fun expandEndActionTouchTarget(binding: ItemChapterListBinding) {
        binding.tvChapterItem.post {
            val bounds = Rect()
            binding.endActions.getHitRect(bounds)
            val inset = 12.dpToPx()
            bounds.inset(-inset, -inset)
            binding.tvChapterItem.touchDelegate = TouchDelegate(bounds, binding.endActions)
        }
    }

    fun findVisiblePositionByChapterIndex(chapterIndex: Int): Int {
        return getItems().indexOfFirst {
            it is TocListItem.Chapter && it.readingChapter?.index == chapterIndex
        }
    }

    fun findVisiblePositionByAudioCacheKey(key: AudioCacheKey): Int {
        return getItems().indexOfFirst {
            it is TocListItem.Chapter && AudioCacheKey.from(it.chapter) == key
        }
    }

    fun findVisiblePositionByItemKey(key: String): Int {
        return getItems().indexOfFirst { it.key == key }
    }

    private fun upHasCache(binding: ItemChapterListBinding, isCurrent: Boolean, cached: Boolean) =
        binding.apply {
            ivChecked.setImageResource(R.drawable.ic_outline_cloud_24)
            ivChecked.visible(!cached)
            if (isCurrent) {
                ivChecked.setImageResource(R.drawable.ic_check)
                ivChecked.visible()
            }
        }

    interface Callback {
        val scope: CoroutineScope
        val book: Book?
        val isLocalBook: Boolean
        val isAudioBook: Boolean
        val isAudioCacheStateReady: Boolean
        fun openChapter(bookChapter: BookChapter)
        fun durChapterIndex(): Int
        fun onListChanged()
        fun onVolumeToggled(volumeIndex: Int)
        fun onItemsUpdated()
        /** 长按章节行：进入多选并首条即选。 */
        fun onLongClickChapter(bookChapter: BookChapter)
        /** 多选模式下点行：切换选中态。 */
        fun onToggleSelect(bookChapter: BookChapter)
        /** 目录行书签图标：增 / 删共用既有 bookmarks 表。 */
        fun onToggleBookmark(bookChapter: BookChapter)
    }
}
