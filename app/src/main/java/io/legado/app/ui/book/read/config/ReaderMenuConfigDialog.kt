package io.legado.app.ui.book.read.config

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Rect
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.help.ReaderMenuConfig
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ReaderMenuItem
import io.legado.app.ui.book.read.loadReaderMenuConfig
import io.legado.app.ui.book.read.saveReaderMenuConfig
import io.legado.app.utils.setLayout

/**
 * 阅读菜单自定义（旧 `ItemReaderMenuConfigBinding` 链已替换为 Compose
 * [ReaderMenuConfigPanel]）。
 *
 * 对外口径保留：一级菜单（primary）/ 更多菜单（more）两组勾选；跨区勾选即移动分组；
 * 全选 / 清空 / 重置；落盘 `ReaderMenuConfig(primary, more)` 后回调宿主
 * [ReadBookActivity.refreshReaderMenu] 刷新菜单；条目键位与旧持久化格式一致。
 *
 * R44：旧 ItemTouchHelper 拖拽排序与 DragSelectTouchHelper 滑动多选已由 Compose
 * 面板承接。落盘节奏照旧 persist() 口径：拖拽松手落位落盘一次；滑动过程只改本地态，
 * 滑动结束归组后落盘一次；不新增偏好键、不改持久化格式。
 */
class ReaderMenuConfigDialog : BaseDialogFragment(R.layout.dialog_recycler_view) {

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, 0.9f)
    }

    // 旧 ToolBar + RecyclerView + 拖拽选择助手已由 ComposeView 替换，无遗留初始化；
    // 抽象成员仍需实现以闭合 BaseDialogFragment 契约。
    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = ComposeView(requireContext())
        view.setContent {
            val initial = remember { buildInitial() }
            var entries by remember { mutableStateOf(initial) }
            // 拖拽排序会话态：非空表示有条目正在被拖；此时滑动框选让位（旧互斥闸口径）。
            var reorderKey by remember { mutableStateOf<String?>(null) }
            // 滑动框选方向：落笔行当前状态取反（旧 Mode.ToggleAndReverse）。
            var slideSelect by remember { mutableStateOf(true) }
            // 各行根坐标包围盒：手势命中用，只存布局位置不存业务数据。
            val rowBounds = remember { mutableStateMapOf<String, Rect>() }

            fun reorderBegin(entry: ReaderMenuEntryUi) {
                reorderKey = entry.key
            }

            fun reorderMove(rootPos: Offset) {
                val dragged = reorderKey ?: return
                val target = keyAtPoint(rowBounds, rootPos) ?: return
                if (target == dragged) return
                entries = moveWithinGroup(entries, dragged, target)
            }

            fun reorderEnd() {
                reorderKey = null
                // 旧 ItemTouchHelper.clearView → adapter.persist()：松手落位后落盘一次。
                persist(entries)
            }

            fun reorderCancel() {
                reorderKey = null
            }

            fun slideBegin(entry: ReaderMenuEntryUi) {
                slideSelect = !entry.inPrimary
            }

            fun slideOver(rootPos: Offset) {
                val targetKey = keyAtPoint(rowBounds, rootPos) ?: return
                // 旧 updateSelectState：只改本地勾选态，不落盘；方向由 slideBegin 定。
                entries = entries.map { item ->
                    if (item.key == targetKey) item.copy(inPrimary = slideSelect) else item
                }
            }

            fun slideEnd() {
                // 旧 onSelectEnd → regroupAndPersist()：会话收口归组后落盘一次。
                persist(entries)
            }

            val primary = entries.filter { it.inPrimary }
            val more = entries.filterNot { it.inPrimary }
            // 互斥闸：拖拽会话进行中滑动让位；非拖拽会话两者都可起手（旧 DragSelect 与
            // ItemTouchHelper 并存口径，事件先到先认领）。
            val canReorder = reorderKey == null
            val canSlide = reorderKey == null

            ReaderMenuConfigPanel(
                title = getString(R.string.reader_menu_config),
                primary = primary,
                more = more,
                onToggle = { entry ->
                    val next = entries.map { item ->
                        if (item.key == entry.key) item.copy(inPrimary = !item.inPrimary) else item
                    }
                    entries = next
                    persist(next)
                },
                onSelectAll = {
                    val next = entries.map { it.copy(inPrimary = true) }
                    entries = next
                    persist(next)
                },
                onClearAll = {
                    val next = entries.map { it.copy(inPrimary = false) }
                    entries = next
                    persist(next)
                },
                onReset = {
                    val next = ReaderMenuConfig.ALL_KEYS.mapNotNull { key ->
                        ReaderMenuItem.byKey[key]?.let {
                            ReaderMenuEntryUi(it.key, labelOf(it.key), true)
                        }
                    }
                    entries = next
                    persist(next)
                },
                onDismiss = { dismissAllowingStateLoss() },
                onReorderBegin = ::reorderBegin,
                onReorderMove = ::reorderMove,
                onReorderEnd = ::reorderEnd,
                onReorderCancel = ::reorderCancel,
                onSlideBegin = ::slideBegin,
                onSlideOver = ::slideOver,
                onSlideEnd = ::slideEnd,
                canReorder = canReorder,
                canSlide = canSlide,
                rowBounds = rowBounds,
            )
        }
        return view
    }

    private fun buildInitial(): List<ReaderMenuEntryUi> {
        val config = loadReaderMenuConfig(requireContext()).normalized()
        val primaryKeys = config.primary.toHashSet()
        val orderedKeys = config.primary + config.more
        return orderedKeys.mapNotNull { key ->
            ReaderMenuItem.byKey[key]?.let { item ->
                ReaderMenuEntryUi(item.key, labelOf(item.key), key in primaryKeys)
            }
        }
    }

    private fun labelOf(key: String): String {
        val item = ReaderMenuItem.byKey[key] ?: return key
        return getString(item.titleRes)
    }

    /** 旧 canSwapWithinGroup / canDropOver：仅同组（一级 ↔ 一级、更多 ↔ 更多）允许换位。 */
    private fun moveWithinGroup(
        list: List<ReaderMenuEntryUi>,
        from: String,
        to: String,
    ): List<ReaderMenuEntryUi> {
        val src = list.firstOrNull { it.key == from } ?: return list
        val dst = list.firstOrNull { it.key == to } ?: return list
        if (src.inPrimary != dst.inPrimary) return list
        val out = list.toMutableList()
        val a = out.indexOf(src)
        val b = out.indexOf(dst)
        out[a] = dst
        out[b] = src
        return out
    }

    private fun keyAtPoint(bounds: Map<String, Rect>, pos: Offset): String? =
        bounds.entries.firstOrNull { (_, rect) ->
            pos.x >= rect.left && pos.x < rect.right &&
                pos.y >= rect.top && pos.y < rect.bottom
        }?.key

    private fun persist(entries: List<ReaderMenuEntryUi>) {
        saveReaderMenuConfig(
            requireContext(),
            ReaderMenuConfig(
                primary = entries.filter { it.inPrimary }.map { it.key },
                more = entries.filterNot { it.inPrimary }.map { it.key }
            )
        )
        (activity as? ReadBookActivity)?.refreshReaderMenu()
    }

}
