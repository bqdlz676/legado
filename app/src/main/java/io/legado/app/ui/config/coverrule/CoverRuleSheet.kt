package io.legado.app.ui.config.coverrule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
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
import io.legado.app.model.BookCover
import io.legado.app.ui.card.SettingRowCard
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.InkBottomSheetHost
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.utils.toastOnUi

/**
 * 封面规则配置 · 新设置面内页弹层（X115 由旧壳 [io.legado.app.ui.config.CoverRuleConfigDialog] 迁入）。
 *
 * 口径：
 * - 规则读写仍走既有 [BookCover] 帮助类与既有缓存键，不新建偏好键 / 第二份规则存储。
 * - 行视觉收口 [SettingRowCard]（与 B3 行组件同一实例卡），文字 / 轨道 / 分隔色取当前皮肤
 *   色板 [LocalSkin]，本面不内联裸色值、不自造动效档位。
 * - 边界兜底：规则缺失 / JSON 坏值 / 读写异常一律 runCatching 收口，回落既有默认（启用、空 URL、
 *   空规则），不崩页面、不留白页。旧壳类保留供旧调用链，设置页入口改落本面。
 */
@Composable
fun CoverRuleSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    // 缺规则 / 解析失败回落 null，再由下方默认值补齐；不把 GSON 异常抛到重组线程。
    val initial = remember { runCatching { BookCover.getCoverRule() }.getOrNull() }
    var enable by remember { mutableStateOf(initial?.enable ?: true) }
    var searchUrl by remember { mutableStateOf(initial?.searchUrl.orEmpty()) }
    var coverRule by remember { mutableStateOf(initial?.coverRule.orEmpty()) }

    InkBottomSheetHost(
        visible = visible,
        title = context.getString(R.string.cover_rule),
        onDismiss = onDismiss,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingRowCard(
                title = context.getString(R.string.enable),
                checked = enable,
                onCheckedChange = { enable = it },
                showDivider = false,
            )

            RuleField(
                label = context.getString(R.string.r_search_url),
                value = searchUrl,
                onChange = { searchUrl = it },
            )
            RuleField(
                label = context.getString(R.string.rule_cover_url),
                value = coverRule,
                onChange = { coverRule = it },
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                InkButton(
                    context.getString(R.string.btn_default_s),
                    variant = InkButtonVariant.GHOST,
                    modifier = Modifier.weight(1f),
                ) {
                    // 恢复默认：删除既有规则缓存；异常收口不抛穿，回落无规则态。
                    runCatching { BookCover.delCoverRule() }
                    onDismiss()
                }
                InkButton(
                    context.getString(R.string.cancel),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                InkButton(
                    context.getString(R.string.ok),
                    modifier = Modifier.weight(1f),
                ) {
                    when {
                        searchUrl.isBlank() || coverRule.isBlank() ->
                            context.toastOnUi("搜索url和cover规则不能为空")

                        else -> runCatching {
                            BookCover.saveCoverRule(BookCover.CoverRule(enable, searchUrl, coverRule))
                        }.onSuccess { onDismiss() }
                            .onFailure { context.toastOnUi("规则保存失败，请重试") }
                    }
                }
            }
        }
    }
}

/** 规则文本字段：标签次阶墨色，输入正文墨色；沿用既有字段口径，不套 Material 输入框。 */
@Composable
private fun RuleField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
) {
    // 组合期取当前皮肤色板：文字色随皮肤明暗自适应，不再引用旧东方 token
    val palette = LocalSkin.current.palette
    Column {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = androidx.compose.ui.text.TextStyle(
                // 标签次阶墨色：取皮肤 textSecondary，替代旧 EasternTokens.mutedSoft
                color = Color(palette.textSecondary),
                fontSize = 13.sp13(),
            ),
        )
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textStyle = androidx.compose.ui.text.TextStyle(
                // 输入正文墨色：取皮肤 textPrimary，替代旧 EasternTokens.ink
                color = Color(palette.textPrimary),
                fontSize = 15.sp15(),
            ),
        )
    }
}

private fun Int.sp15() = androidx.compose.ui.unit.TextUnit(
    this.toFloat(),
    androidx.compose.ui.unit.TextUnitType.Sp,
)

private fun Int.sp13() = androidx.compose.ui.unit.TextUnit(
    this.toFloat(),
    androidx.compose.ui.unit.TextUnitType.Sp,
)
