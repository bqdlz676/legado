package io.legado.app.ui.book.read.config

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * 拖拽排序与滑动多选手势的 Compose 列表层承接挂账见回执 §3.2；本批以勾选 + 分组口径
 * 保全可见能力，不另造键位表。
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

            val primary = entries.filter { it.inPrimary }
            val more = entries.filterNot { it.inPrimary }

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
