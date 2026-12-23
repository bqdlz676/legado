package io.legado.app.ui.book.read.sharecard

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.compute.card.ShareCardBackground
import io.legado.app.core.compute.card.watermark.mark.WatermarkKind
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.ToolTextField
import io.legado.app.ui.components.ComponentTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 落文 · 书摘卡半屏实时预览（X48）。
 *
 * 为什么必须是真实位图而不是占位：分享出去的就是离屏渲染那张 PNG；预览若用占位色块，
 * 用户看到的版式 / 水印 / 署名与成品错位，等于盲发。本件直接走与导出同一条链——
 * [ShareCardLayoutBridge.plan] 装配帧 → [ShareCardRenderer.render] 离屏 ARGB_8888 位图，
 * 预览改水印开关 / 档位 / 署名后立即重算重渲染，所见即所发。
 *
 * 口径：
 *  - 入参 [input]（书名 / 作者 / 章节 / 正文 / 进度）由宿主快照传入，本件不改摘文；
 *  - 水印状态（开关 / 档位 / 署名文案）在本件内持有，派生 [ShareWatermarkConfig] 回灌装配；
 *  - 背景档（纸白 / 暗色 / 护眼 / 宣纸纹理）在本件内持有，切换后即时重算重渲染；
 *  - 位图在 Default 调度离屏渲染，旧帧位图替换即回收，不在内存积压；
 *  - 正文为空时不出卡：预览区给确定兜底文案，分享按钮禁用，不产空卡；
 *  - 导出动作交宿主（[onExport] 带当前水印配置与背景档走 `ShareCardFlow.export` 同一条链），
 *    本件不落盘、不碰系统分享；纯文本兜底走 [onCopyPlain]。
 *
 * @param visible 半屏在场态；false 不组合遮罩与控件。
 * @param input 书摘入参快照。
 * @param watermark 初始水印配置；开关 / 档位 / 署名可在预览内改。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 * @param onExport 点「分享书摘卡」：回传当前水印配置与背景档，由宿主起协程走主导出链。
 * @param onCopyPlain 点「复制文字」：纯文本兜底通道（剪贴板 / 无障碍），宿主收口。
 */
@Composable
fun ShareCardPreviewSheet(
    visible: Boolean,
    input: ShareCardInput,
    watermark: ShareWatermarkConfig,
    onDismiss: () -> Unit,
    onExport: (ShareWatermarkConfig, ShareCardBackground) -> Unit,
    onCopyPlain: () -> Unit,
) {
    if (!visible) return

    // 水印在场态：开关 / 档位 / 署名文案三槽，初始值来自宿主传入配置。
    var enabled by remember(watermark.enabled) { mutableStateOf(watermark.enabled) }
    var kind by remember(watermark.kind) { mutableStateOf(watermark.kind) }
    // 背景档在场态：缺省纸白；四档封闭枚举，切换即回帧重渲染。
    var background by remember { mutableStateOf(ShareCardBackground.PAPER) }
    // 题字初始值：宿主传入署名优先；否则读真实用户设置，无值显式回落默认题字。
    var signature by remember(watermark.stampText) {
        mutableStateOf(watermark.stampText ?: ShareCardSettings.inscription())
    }

    val config = ShareWatermarkConfig(
        enabled = enabled,
        kind = kind,
        anchor = watermark.anchor,
        marginPx = watermark.marginPx,
        opacityOverride = watermark.opacityOverride,
        stampText = signature.trim().ifBlank { ShareCardSettings.inscription() },
    )

    // 离屏预览位图：装配 + 渲染都在 Default 调度；旧帧替换即回收，离场统一回收。
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(input, enabled, kind, signature, background) {
        val frames = withContext(Dispatchers.Default) {
            ShareCardLayoutBridge.plan(input, config, background)
        }
        val next = frames.firstOrNull()?.let {
            withContext(Dispatchers.Default) { ShareCardRenderer.render(it) }
        }
        val old = bitmap
        bitmap = next
        old?.recycle()
    }
    DisposableEffect(Unit) {
        onDispose { bitmap?.recycle() }
    }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ── 实时位图预览区 ──────────────────────────────────────────────
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val frameBitmap = bitmap
                    if (frameBitmap != null) {
                        Image(
                            bitmap = frameBitmap.asImageBitmap(),
                            contentDescription = "书摘卡预览",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(3f / 4f)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)),
                        )
                    } else {
                        BasicText(
                            text = "没有可摘的文字，暂不出卡",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 14.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                }

                // ── 背景档：纸白 / 暗色 / 护眼 / 宣纸纹理 ──────────────────────
                BasicText(
                    text = "背景",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KindButton(
                        label = "纸白",
                        selected = background == ShareCardBackground.PAPER,
                        onClick = { background = ShareCardBackground.PAPER },
                        modifier = Modifier.weight(1f),
                    )
                    KindButton(
                        label = "暗色",
                        selected = background == ShareCardBackground.DARK,
                        onClick = { background = ShareCardBackground.DARK },
                        modifier = Modifier.weight(1f),
                    )
                    KindButton(
                        label = "护眼",
                        selected = background == ShareCardBackground.EYE_CARE,
                        onClick = { background = ShareCardBackground.EYE_CARE },
                        modifier = Modifier.weight(1f),
                    )
                    KindButton(
                        label = "宣纸",
                        selected = background == ShareCardBackground.XLUAN_TEXTURE,
                        onClick = { background = ShareCardBackground.XLUAN_TEXTURE },
                        modifier = Modifier.weight(1f),
                    )
                }

                // ── 水印开关 ────────────────────────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BasicText(
                        text = "水印",
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    InkSwitch(checked = enabled, onToggle = { enabled = it })
                }

                // ── 水印档位：角标小印 / 整幅斜纹 / 底部署名条 ────────────────────
                if (enabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KindButton(
                            label = "角标小印",
                            selected = kind == WatermarkKind.CornerStamp,
                            onClick = { kind = WatermarkKind.CornerStamp },
                            modifier = Modifier.weight(1f),
                        )
                        KindButton(
                            label = "整幅斜纹",
                            selected = kind == WatermarkKind.DiagonalTile,
                            onClick = { kind = WatermarkKind.DiagonalTile },
                            modifier = Modifier.weight(1f),
                        )
                        KindButton(
                            label = "署名条",
                            selected = kind == WatermarkKind.FooterSignature,
                            onClick = { kind = WatermarkKind.FooterSignature },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // ── 署名 / 水印文案：三档通用覆盖槽，留空回落作者 · 出处拼装 ──
                    ToolTextField(
                        label = "署名 / 水印文案",
                        value = signature,
                        onChange = { signature = it },
                        placeholder = "作者 · 出处",
                    )
                }

                // ── 动作行：纯文本兜底复制 + 主链分享 ────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    InkButton(
                        text = "复制文字",
                        onClick = onCopyPlain,
                        variant = InkButtonVariant.SECONDARY,
                        modifier = Modifier.weight(1f),
                    )
                    InkButton(
                        text = "分享书摘卡",
                        onClick = { onExport(config, background) },
                        variant = InkButtonVariant.PRIMARY,
                        enabled = bitmap != null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    )
}

/** 档位小按钮：选中实墨底、未选绢帛面；≥48dp 触达区。 */
@Composable
private fun KindButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InkButton(
        text = label,
        onClick = onClick,
        variant = if (selected) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
        modifier = modifier.sizeIn(minHeight = 48.dp),
    )
}
