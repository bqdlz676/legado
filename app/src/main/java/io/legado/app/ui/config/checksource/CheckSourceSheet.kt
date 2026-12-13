package io.legado.app.ui.config.checksource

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
import io.legado.app.constant.PreferKey
import io.legado.app.model.CheckSource
import io.legado.app.ui.card.SettingRowCard
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.InkBottomSheetHost
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.utils.putPrefString
import io.legado.app.utils.toastOnUi

/**
 * 书源校验配置 · 新设置面内页弹层（X122 由旧壳 [io.legado.app.ui.config.CheckSourceConfig] 迁入）。
 *
 * 口径：
 * - 校验项 / 超时仍落在既有 [CheckSource] 单例与既有缓存键，保存后回写既有偏好摘要
 *   [PreferKey.checkSource]；不新建偏好键、不造第二份校验配置存储。
 * - 行视觉收口 [SettingRowCard]（与 B3 行组件同一实例卡），文字 / 轨道色取当前皮肤色板
 *   [LocalSkin]，本面不内联裸色值、不自造动效档位。
 * - 边界兜底：缓存读坏 / 字段缺失回落模型既有默认；保存写盘异常 runCatching 收口，提示后
 *   留在本面；校验项全关时摘要由 [CheckSource.upSummary] 出空串，不崩页面、不留白页。
 *   旧壳类保留供书源域 `showDialog` 旧调用链，设置页入口改落本面。
 */
@Composable
fun CheckSourceSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    // 配置项缺失：模型字段本身在声明处有缓存缺省回落；读侧再包一层 runCatching，
    // 缓存读坏时不把异常抛到重组线程，表单回落既有默认值。
    val initial = remember { runCatching { CheckSource }.getOrNull() }
    var timeoutSec by remember {
        mutableStateOf(((initial?.timeout ?: 180_000L) / 1000).toString())
    }
    var wComment by remember { mutableStateOf(initial?.wSourceComment ?: true) }
    var domain by remember { mutableStateOf(initial?.checkDomain ?: false) }
    var search by remember { mutableStateOf(initial?.checkSearch ?: true) }
    var discovery by remember { mutableStateOf(initial?.checkDiscovery ?: true) }
    var info by remember { mutableStateOf(initial?.checkInfo ?: true) }
    var category by remember { mutableStateOf(initial?.checkCategory ?: true) }
    var content by remember { mutableStateOf(initial?.checkContent ?: true) }

    InkBottomSheetHost(
        visible = visible,
        title = context.getString(R.string.check_source_config),
        onDismiss = onDismiss,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TimeoutField(
                label = context.getString(R.string.timeout),
                value = timeoutSec,
                onChange = { timeoutSec = it.filter(Char::isDigit) },
            )

            SettingRowCard(
                title = context.getString(R.string.domain),
                checked = domain,
                onCheckedChange = { domain = it },
                showDivider = true,
            )
            SettingRowCard(
                title = context.getString(R.string.search),
                checked = search,
                onCheckedChange = { search = it },
                showDivider = true,
            )
            SettingRowCard(
                title = context.getString(R.string.discovery),
                checked = discovery,
                onCheckedChange = { discovery = it },
                showDivider = true,
            )
            // 级联启用：详情依赖搜索或发现其一；上级未开时下级回调置空，开关不响应触控。
            val infoEnabled = search || discovery
            SettingRowCard(
                title = context.getString(R.string.source_tab_info),
                checked = info,
                onCheckedChange = if (infoEnabled) { { info = it } } else null,
                showDivider = true,
            )
            SettingRowCard(
                title = context.getString(R.string.chapter_list),
                checked = category,
                onCheckedChange = if (info) { { category = it } } else null,
                showDivider = true,
            )
            SettingRowCard(
                title = context.getString(R.string.main_body),
                checked = content,
                onCheckedChange = if (category) { { content = it } } else null,
                showDivider = true,
            )
            SettingRowCard(
                title = context.getString(R.string.comment),
                checked = wComment,
                onCheckedChange = { wComment = it },
                showDivider = false,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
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
                    val sec = timeoutSec.toLongOrNull()
                    if (sec == null || sec <= 0L) {
                        context.toastOnUi(
                            "${context.getString(R.string.timeout)}" +
                                context.getString(R.string.less_than) +
                                "0${context.getString(R.string.seconds)}",
                        )
                        return@InkButton
                    }
                    // 保存异常：缓存写盘 / 偏好摘要回写失败收口提示，不销毁本面、不落半份配置。
                    runCatching {
                        CheckSource.timeout = sec * 1000
                        CheckSource.wSourceComment = wComment
                        CheckSource.checkDomain = domain
                        CheckSource.checkSearch = search
                        CheckSource.checkDiscovery = discovery
                        CheckSource.checkInfo = info
                        CheckSource.checkCategory = category
                        CheckSource.checkContent = content
                        CheckSource.putConfig()
                        context.putPrefString(PreferKey.checkSource, CheckSource.summary)
                    }.onSuccess { onDismiss() }
                        .onFailure { context.toastOnUi("保存失败，请重试") }
                }
            }
        }
    }
}

/** 超时数字字段：标签次阶墨色，输入正文墨色；沿用既有数字口径，不套 Material 输入框。 */
@Composable
private fun TimeoutField(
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
