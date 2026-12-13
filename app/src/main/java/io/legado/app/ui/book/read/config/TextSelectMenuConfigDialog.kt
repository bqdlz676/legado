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
import io.legado.app.help.TextSelectMenuConfig
import io.legado.app.ui.book.read.TextSelectMenuItem
import io.legado.app.ui.book.read.loadTextSelectMenuConfig
import io.legado.app.ui.book.read.saveTextSelectMenuConfig
import io.legado.app.utils.setLayout

/**
 * 划词菜单自定义（旧 `ItemTextSelectMenuConfigBinding` 链已替换为 Compose
 * [TextSelectMenuConfigPanel]）。
 *
 * 对外口径保留：常用栏（bar）/ 更多菜单（more）两组条目；跨区移动即勾选反置；重置回
 * 默认分组；落盘 `TextSelectMenuConfig(bar, more)`；条目键位与旧持久化格式一致。
 *
 * 拖拽排序手势的 Compose 列表层承接挂账见回执 §3.3；本批以勾选 + 分组口径保全可见能力。
 */
class TextSelectMenuConfigDialog : BaseDialogFragment(R.layout.dialog_recycler_view) {

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, 0.9f)
    }

    // 旧 ToolBar + RecyclerView 已由 ComposeView 替换，无遗留初始化；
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

            val bar = entries.filter { it.inBar }
            val more = entries.filterNot { it.inBar }

            TextSelectMenuConfigPanel(
                title = getString(R.string.text_select_menu_config),
                bar = bar,
                more = more,
                onToggle = { entry ->
                    val next = entries.map { item ->
                        if (item.key == entry.key) item.copy(inBar = !item.inBar) else item
                    }
                    entries = next
                    persist(next)
                },
                onReset = {
                    val defaults = TextSelectMenuConfig.default()
                    val next = (defaults.bar + defaults.more).mapNotNull { key ->
                        TextSelectMenuItem.byKey[key]?.let {
                            TextSelectEntryUi(it.key, labelOf(it.key), key in defaults.bar)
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

    private fun buildInitial(): List<TextSelectEntryUi> {
        val config = loadTextSelectMenuConfig(requireContext()).normalized()
        val barKeys = config.bar.toHashSet()
        return (config.bar + config.more).mapNotNull { key ->
            TextSelectMenuItem.byKey[key]?.let { item ->
                TextSelectEntryUi(item.key, labelOf(item.key), key in barKeys)
            }
        }
    }

    private fun labelOf(key: String): String {
        val item = TextSelectMenuItem.byKey[key] ?: return key
        return getString(item.titleRes)
    }

    private fun persist(entries: List<TextSelectEntryUi>) {
        saveTextSelectMenuConfig(
            requireContext(),
            TextSelectMenuConfig(
                bar = entries.filter { it.inBar }.map { it.key },
                more = entries.filterNot { it.inBar }.map { it.key }
            )
        )
    }

}
