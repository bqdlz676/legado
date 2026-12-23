package io.legado.app.ui.config.themelist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui.config.settings.ConfirmSheet
import io.legado.app.ui.config.settings.InkBottomSheetHost
import io.legado.app.ui.config.settings.SheetExitHost
import io.legado.app.ui.config.settings.rememberSheetExitController
import io.legado.app.utils.GSON
import io.legado.app.utils.getClipText
import io.legado.app.utils.share
import io.legado.app.utils.toastOnUi

/**
 * 主题列表 · 新设置面内页弹层（X115 由旧壳 [io.legado.app.ui.config.ThemeListDialog] 迁入）。
 *
 * 口径：
 * - 主题读写 / 分享 / 删除复用既有 [ThemeConfig]，不新建偏好键或第二份主题清单。
 * - 行视觉收口 B3 行组件同一实例卡口径，色值取当前皮肤 `LocalSkin.current.palette`；删除确认走既有
 *   [ConfirmSheet]，两段式离场走既有 [SheetExitHost] 控制器，不另造阶段机。
 * - 边界兜底：清单读取异常 / 导入剪贴板格式坏值 / 删除异常全部 runCatching 收口，回落空清单或既有
 *   条目，不崩页面、不留白页。旧壳类保留供旧调用链，设置页入口改落本面。
 */
@Composable
fun ThemeListSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    // 清单读取异常回落空清单；不在组合态持有第二份缓存，每次打开由 ThemeConfig 真数装配。
    var items by remember {
        mutableStateOf(runCatching { ThemeConfig.configList.toList() }.getOrDefault(emptyList()))
    }
    var deleteIndex by remember { mutableStateOf<Int?>(null) }
    // B29：删除确认弹层两段式离场控制器；离场段拒收重复打开，与既有分区同口径。
    val exit = rememberSheetExitController()
    // 皮肤色槽组合期读一次：标题 / 空态 / 条目名均取当前皮肤色板，LocalSkin.current 不进 refreshItems 普通函数。
    val spec = LocalSkin.current

    fun refreshItems() {
        items = runCatching { ThemeConfig.configList.toList() }.getOrDefault(emptyList())
    }

    InkBottomSheetHost(
        visible = visible,
        title = context.getString(R.string.theme_list),
        onDismiss = onDismiss,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = context.getString(R.string.theme_list),
                    style = androidx.compose.ui.text.TextStyle(
                        // 旧 EasternTokens.ink 标题墨 → 当前皮肤 textPrimary。
                        color = Color(spec.palette.textPrimary),
                        fontSize = 18.sp18(),
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                InkButton(
                    context.getString(R.string.theme_import_clipboard),
                    variant = InkButtonVariant.GHOST,
                ) {
                    runCatching {
                        context.getClipText()?.let { json ->
                            if (ThemeConfig.addConfig(json)) {
                                refreshItems()
                            } else {
                                context.toastOnUi(R.string.theme_import_format_invalid)
                            }
                        }
                    }.onFailure { context.toastOnUi(R.string.theme_clipboard_empty) }
                }
            }

            if (items.isEmpty()) {
                // 空态兜底：无已保存主题时给明确说明，不渲染空白列表。
                androidx.compose.foundation.text.BasicText(
                    text = context.getString(R.string.theme_empty_hint),
                    style = androidx.compose.ui.text.TextStyle(
                        // 旧 EasternTokens.mutedSoft 空态柔次阶 → 当前皮肤 textTertiary。
                        color = Color(spec.palette.textTertiary),
                        fontSize = 14.sp14(),
                    ),
                    modifier = Modifier.height(48.dp),
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(items) { index, config ->
                        Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            androidx.compose.foundation.text.BasicText(
                                text = config.themeName,
                                style = androidx.compose.ui.text.TextStyle(
                                    // 旧 EasternTokens.ink 条目名墨 → 当前皮肤 textPrimary。
                                    color = Color(spec.palette.textPrimary),
                                    fontSize = 15.sp15(),
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            InkButton(
                                context.getString(R.string.share),
                                variant = InkButtonVariant.GHOST,
                            ) {
                                runCatching { context.share(GSON.toJson(config), context.getString(R.string.theme_share_subject)) }
                                    .onFailure { context.toastOnUi(R.string.theme_share_failed) }
                            }
                            InkButton(
                                context.getString(R.string.delete),
                                variant = InkButtonVariant.GHOST,
                            ) {
                                if (exit.canOpen) {
                                    deleteIndex = index
                                    exit.open()
                                }
                            }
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
                    runCatching { ThemeConfig.delConfig(index) }
                        .onSuccess { refreshItems() }
                        .onFailure { context.toastOnUi(R.string.theme_delete_failed) }
                },
                onDismiss = { exit.beginExit() },
            )
        }
    }
}

private fun Int.sp18() = androidx.compose.ui.unit.TextUnit(
    this.toFloat(),
    androidx.compose.ui.unit.TextUnitType.Sp,
)

private fun Int.sp15() = androidx.compose.ui.unit.TextUnit(
    this.toFloat(),
    androidx.compose.ui.unit.TextUnitType.Sp,
)

private fun Int.sp14() = androidx.compose.ui.unit.TextUnit(
    this.toFloat(),
    androidx.compose.ui.unit.TextUnitType.Sp,
)
