package io.legado.app.ui.config.directlink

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.SourceSharePassphrase
import io.legado.app.ui.card.SettingRowCard
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.InkBottomSheetHost
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getClipText
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 直链上传规则 · 新设置面内页弹层（X122 由旧壳 [io.legado.app.ui.config.DirectLinkUploadConfig] 迁入）。
 *
 * 口径：
 * - 规则读写复用既有 [DirectLinkUpload] 帮助类与既有缓存文件，不新建偏好键或第二份规则存储；
 *   表单字段与旧版一致：上传 Url / 下载规则 / 注释 / 压缩 / 有效期。
 * - 行视觉收口 [SettingRowCard]，色值取当前皮肤色板 [LocalSkin]；两段式离场由分区
 *   [SheetExitHost] 收束，本面只出内容槽。
 * - 边界兜底：已存规则缺失 / 解码坏值回落首个默认规则再回落空表单；默认规则清单为空时导入按钮
 *   禁用并给空态提示；保存 / 拷贝 / 粘贴 / 测试上传异常全部 runCatching 收口，提示后不崩页面、
 *   不留白页。旧壳类保留供旧调用链，设置页入口改落本面。
 */
@Composable
fun DirectLinkUploadSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 组合期取当前皮肤色板：空态提示与字段文字随皮肤明暗自适应，不再引用旧东方 token
    val palette = LocalSkin.current.palette

    // 配置项缺失：已存规则读坏 / 缓存空 → getRule() 回落首个默认规则；再坏回落空表单默认值。
    val initial = remember { runCatching { DirectLinkUpload.getRule() }.getOrNull() }
    var uploadUrl by remember { mutableStateOf(initial?.uploadUrl.orEmpty()) }
    var downloadRule by remember { mutableStateOf(initial?.downloadUrlRule.orEmpty()) }
    var summary by remember { mutableStateOf(initial?.summary.orEmpty()) }
    var expiry by remember { mutableStateOf((initial?.expiryDate ?: 0).toString()) }
    var compress by remember { mutableStateOf(initial?.compress ?: false) }

    // 清单为空兜底：默认规则清单读坏 / 资产缺失 → 空表，导入默认规则按钮不启用。
    val defaults = remember {
        runCatching { DirectLinkUpload.defaultRules }.getOrDefault(emptyList())
    }
    val fallbackDefault = defaults.firstOrNull()

    // 测试上传进行态：期间禁用测试按钮，避免并发重复发请求；结果一律回提示。
    var testing by remember { mutableStateOf(false) }

    fun buildRule(): DirectLinkUpload.Rule? {
        if (uploadUrl.isBlank()) {
            context.toastOnUi("上传Url不能为空")
            return null
        }
        if (downloadRule.isBlank()) {
            context.toastOnUi("下载Url规则不能为空")
            return null
        }
        if (summary.isBlank()) {
            context.toastOnUi("注释不能为空")
            return null
        }
        val days = expiry.toIntOrNull()
        if (days == null || days !in 0..SourceSharePassphrase.MAX_EXPIRY_DAYS) {
            context.toastOnUi(R.string.invalid_share_expiry_days)
            return null
        }
        return DirectLinkUpload.Rule(uploadUrl, downloadRule, summary, compress, days)
    }

    InkBottomSheetHost(
        visible = visible,
        title = context.getString(R.string.direct_link_upload_rule),
        onDismiss = onDismiss,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RuleField(
                label = context.getString(R.string.upload_url),
                value = uploadUrl,
                onChange = { uploadUrl = it },
            )
            RuleField(
                label = context.getString(R.string.download_url_rule),
                value = downloadRule,
                onChange = { downloadRule = it },
            )
            RuleField(
                label = context.getString(R.string.summary),
                value = summary,
                onChange = { summary = it },
            )
            RuleField(
                label = context.getString(R.string.share_expiry_days),
                value = expiry,
                onChange = { expiry = it.filter(Char::isDigit) },
            )
            SettingRowCard(
                title = context.getString(R.string.is_compress),
                checked = compress,
                onCheckedChange = { compress = it },
                showDivider = false,
            )

            if (fallbackDefault == null) {
                // 清单为空：明确空态说明，不渲染可点的导入默认规则按钮。
                androidx.compose.foundation.text.BasicText(
                    text = "暂无内置默认规则，可从剪贴板粘贴导入",
                    style = androidx.compose.ui.text.TextStyle(
                        // 空态提示次阶墨色：取皮肤 textSecondary，替代旧 EasternTokens.mutedSoft
                        color = Color(palette.textSecondary),
                        fontSize = 13.sp13(),
                    ),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                InkButton(
                    context.getString(R.string.import_default_rule),
                    variant = InkButtonVariant.GHOST,
                    enabled = fallbackDefault != null,
                ) {
                    fallbackDefault?.let {
                        uploadUrl = it.uploadUrl
                        downloadRule = it.downloadUrlRule
                        summary = it.summary
                        compress = it.compress
                        expiry = it.expiryDate.toString()
                    }
                }
                InkButton(
                    context.getString(R.string.copy_rule),
                    variant = InkButtonVariant.GHOST,
                ) {
                    // 拷贝异常：剪贴板不可用 / 序列化失败收口提示，不抛穿。
                    runCatching {
                        buildRule()?.let { context.sendToClip(GSON.toJson(it)) }
                    }.onFailure { context.toastOnUi("拷贝失败") }
                }
                InkButton(
                    context.getString(R.string.paste_rule),
                    variant = InkButtonVariant.GHOST,
                ) {
                    // 导入异常：剪贴板为空 / 权限受限 / JSON 坏值统一收口提示，表单保持原状。
                    runCatching {
                        val json = context.getClipText()
                            ?: return@runCatching context.toastOnUi("剪贴板为空或格式不对")
                        val rule = GSON.fromJsonObject<DirectLinkUpload.Rule>(json).getOrThrow()
                        uploadUrl = rule.uploadUrl
                        downloadRule = rule.downloadUrlRule
                        summary = rule.summary
                        compress = rule.compress
                        expiry = rule.expiryDate.toString()
                    }.onFailure { context.toastOnUi("剪贴板为空或格式不对") }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                InkButton(
                    context.getString(R.string.test),
                    variant = InkButtonVariant.SECONDARY,
                    enabled = !testing,
                    modifier = Modifier.weight(1f),
                ) {
                    val rule = buildRule() ?: return@InkButton
                    testing = true
                    scope.launch {
                        // 权限缺失 / 断网 / 远端报错：IO 侧 runCatching 收口，结果回提示，不崩页面。
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                DirectLinkUpload.upLoad(
                                    "test.json",
                                    "{}",
                                    "application/json",
                                    rule,
                                )
                            }.getOrElse { it.localizedMessage ?: "ERROR" }
                        }
                        testing = false
                        context.toastOnUi(result)
                    }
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
                    val rule = buildRule() ?: return@InkButton
                    // 保存异常：缓存写盘失败收口提示，留在本面，不落半份规则。
                    runCatching { DirectLinkUpload.putConfig(rule) }
                        .onSuccess { onDismiss() }
                        .onFailure { context.toastOnUi("规则保存失败，请重试") }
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
