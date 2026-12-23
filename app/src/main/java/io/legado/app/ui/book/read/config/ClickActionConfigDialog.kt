package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.selector
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.components.dialog.ActionCellUi
import io.legado.app.ui.components.dialog.ClickActionConfigDialog
import io.legado.app.ui.components.dialog.ClickActionState
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.putPrefInt

/**
 * 点击区域设置弹窗（旧 `dialog_click_action_config.xml` / `DialogClickActionConfigBinding`
 * 链已替换为 Compose [ClickActionConfigDialog]）。
 *
 * 对外口径保留：九宫格区域与动作偏好一一对应；点格仍拉起旧 [selector] 动作选择器（15 项），
 * 选定后回写对应 `clickAction*` 偏好；[ReadBookActivity.bottomDialog] 计数增减、
 * 销毁时 [AppConfig.detectClickArea] 调用时机不变。
 */
class ClickActionConfigDialog : DialogFragment() {

    private val actions by lazy {
        linkedMapOf(
            Pair(-1, getString(R.string.non_action)),
            Pair(0, getString(R.string.menu)),
            Pair(1, getString(R.string.next_page)),
            Pair(2, getString(R.string.prev_page)),
            Pair(3, getString(R.string.next_chapter)),
            Pair(4, getString(R.string.previous_chapter)),
            Pair(5, getString(R.string.read_aloud_prev_paragraph)),
            Pair(6, getString(R.string.read_aloud_next_paragraph)),
            Pair(7, getString(R.string.bookmark_add)),
            Pair(8, getString(R.string.edit_content)),
            Pair(9, getString(R.string.replace_state_change)),
            Pair(10, getString(R.string.chapter_list)),
            Pair(11, getString(R.string.search_content)),
            Pair(12, getString(R.string.sync_book_progress_t)),
            Pair(13, getString(R.string.read_aloud_pause_resume)),
        )
    }

    private data class Region(
        val key: String,
        val prefKey: String,
        val current: () -> Int,
    )

    private val regions by lazy {
        listOf(
            Region("TL", PreferKey.clickActionTL) { AppConfig.clickActionTL },
            Region("TC", PreferKey.clickActionTC) { AppConfig.clickActionTC },
            Region("TR", PreferKey.clickActionTR) { AppConfig.clickActionTR },
            Region("ML", PreferKey.clickActionML) { AppConfig.clickActionML },
            Region("MC", PreferKey.clickActionMC) { AppConfig.clickActionMC },
            Region("MR", PreferKey.clickActionMR) { AppConfig.clickActionMR },
            Region("BL", PreferKey.clickActionBL) { AppConfig.clickActionBL },
            Region("BC", PreferKey.clickActionBC) { AppConfig.clickActionBC },
            Region("BR", PreferKey.clickActionBR) { AppConfig.clickActionBR },
        )
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.run {
            setBackgroundDrawableResource(R.color.transparent)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        (activity as ReadBookActivity).bottomDialog--
    }

    override fun onDestroy() {
        super.onDestroy()
        AppConfig.detectClickArea()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        // 旧链路：bottomDialog 自增前若已 >0（已有弹窗压栈），直接关闭本弹窗。
        val readBookActivity = activity as ReadBookActivity
        val previousDialogCount = readBookActivity.bottomDialog++
        if (previousDialogCount > 0) {
            dismiss()
            return ComposeView(requireContext())
        }
        val view = ComposeView(requireContext()).apply {
            setBackgroundColor(getCompatColor(R.color.translucent))
            applyNavigationBarPadding(withInitialPadding = true)
            setContent {
                var tick by remember { mutableIntStateOf(0) }
                val cells = remember(tick) {
                    regions.map { region ->
                        ActionCellUi(
                            regionKey = region.key,
                            label = actions[region.current()] ?: actions[-1].orEmpty(),
                        )
                    }
                }

                ClickActionConfigDialog(
                    state = ClickActionState(title = getString(R.string.click_regional_config), cells = cells),
                    onCellClick = { regionKey ->
                        val region = regions.first { it.key == regionKey }
                        requireContext().selector(
                            getString(R.string.select_action),
                            actions.values.toList()
                        ) { _, index ->
                            val action = actions.keys.toList()[index]
                            requireContext().putPrefInt(region.prefKey, action)
                            tick++
                        }
                    },
                    onClose = { dismissAllowingStateLoss() },
                )
            }
        }
        return view
    }

}
