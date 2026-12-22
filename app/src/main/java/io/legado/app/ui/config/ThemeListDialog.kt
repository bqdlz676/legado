package io.legado.app.ui.config

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.ConfirmSheet
import io.legado.app.ui.config.settings.SheetExitHost
import io.legado.app.ui.config.settings.rememberSheetExitController
import io.legado.app.utils.GSON
import io.legado.app.utils.getClipText
import io.legado.app.utils.share
import io.legado.app.utils.toastOnUi

/**
 * 主题列表弹窗（新写 Compose 宿主，保留类名供主题分区调用）。
 *
 * 主题读写 / 应用复用 [ThemeConfig]；列表行支持应用、分享、删除，顶栏从剪贴板导入主题配置。
 */
class ThemeListDialog : DialogFragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setContent { ThemeListDialogContent(onDismiss = { dismissAllowingStateLoss() }) }
    }

    @Composable
    private fun ThemeListDialogContent(onDismiss: () -> Unit) {
        val context = LocalContext.current
        var items by remember { mutableStateOf(ThemeConfig.configList.toList()) }
        var deleteIndex by remember { mutableStateOf<Int?>(null) }
        // B29：删除确认弹层两段式离场控制器；离场段拒收重复打开。
        val exit = rememberSheetExitController()

        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                androidx.compose.foundation.text.BasicText(
                    text = context.getString(R.string.theme_list),
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 18.sp18(),
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                InkButton(context.getString(R.string.theme_import_clipboard), variant = InkButtonVariant.GHOST) {
                    context.getClipText()?.let { json ->
                        if (ThemeConfig.addConfig(json)) {
                            items = ThemeConfig.configList.toList()
                        } else {
                            context.toastOnUi(R.string.theme_import_format_invalid)
                        }
                    }
                }
            }
            LazyColumn(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(items) { index, config ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            text = config.themeName,
                            modifier = Modifier.weight(1f),
                            style = androidx.compose.ui.text.TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp15()),
                        )
                        InkButton(context.getString(R.string.share), variant = InkButtonVariant.GHOST) {
                            context.share(GSON.toJson(config), context.getString(R.string.theme_share_subject))
                        }
                        InkButton(context.getString(R.string.delete), variant = InkButtonVariant.GHOST) {
                            if (exit.canOpen) {
                                deleteIndex = index
                                exit.open()
                            }
                        }
                    }
                }
            }
        }

        deleteIndex?.let { index ->
            SheetExitHost(exit, onFinished = { deleteIndex = null }) {
                ConfirmSheet(
                    visible = exit.visible,
                    title = context.getString(R.string.delete),
                    message = context.getString(R.string.sure_del),
                    danger = true,
                    onConfirm = {
                        ThemeConfig.delConfig(index)
                        items = ThemeConfig.configList.toList()
                    },
                    onDismiss = { exit.beginExit() },
                )
            }
        }
    }

    private fun Int.sp18() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
    private fun Int.sp15() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
}
