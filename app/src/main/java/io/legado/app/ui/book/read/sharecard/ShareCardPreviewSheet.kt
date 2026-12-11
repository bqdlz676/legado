package io.legado.app.ui.book.read.sharecard

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.compute.card.watermark.mark.WatermarkKind
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * X54 书摘卡半屏实时预览（纯展示件）。
 *
 * 职责边界：
 *  - 预览位图走与导出同一条链：[ShareCardLayoutBridge.plan] → [ShareCardRenderer.render] 离屏渲染真实 ARGB_8888 位图，
 *    不是占位色块；水印开关 / 落点档 / 署名改动后经 [LaunchedEffect] 回帧重渲，所见即所导。
 *  - 本件不做落盘 / 系统分享；确认后由宿主经 [onExport] 回传最终水印配置，走既有 [ShareCardFlow] 主链导出。
 *  - 位图帧在重渲前回收旧帧、离场统一回收，不长时间积压内存。
 *
 * @param visible 半屏开合；关闭动画由 [InkHalfSheet] 自身进度收口。
 * @param input 书摘入参（书名 / 作者 / 章节 / 正文 / 进度脚注）。
 * @param watermark 初始水印配置；本件内部自持开关 / 档位 / 署名，改动不回写宿主。
 * @param onDismiss 关闭预览（不导出）。
 * @param onExport 确认导出：回传当前水印配置，宿主接既有导出链。
 * @param onCopyPlain 复制纯文本兜底。
 */
@Composable
fun ShareCardPreviewSheet(
    visible: Boolean,
    input: ShareCardInput,
    watermark: ShareWatermarkConfig,
    onDismiss: () -> Unit,
    onExport: (ShareWatermarkConfig) -> Unit,
    onCopyPlain: () -> Unit,
) {
    // 预览侧可调的水印态：开关 / 落点档 / 署名文案（斜纹与角标共用，署名条取作者 · 出处拼装）。
    var enabled by remember { mutableStateOf(watermark.enabled) }
    var kind by remember { mutableStateOf(watermark.kind) }
    var signature by remember { mutableStateOf(watermark.stampText ?: input.author) }

    // 当前预览位图：重渲前回收旧帧；离场回收末帧，避免离屏位图滞留。
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(input, enabled, kind, signature) {
        if (!visible) return@LaunchedEffect
        val cfg = ShareWatermarkConfig(
            enabled = enabled,
            kind = kind,
            stampText = signature.ifBlank { null },
        )
        val frames = withContext(Dispatchers.Default) { ShareCardLayoutBridge.plan(input, cfg) }
        val frame = frames.firstOrNull()
        val next = frame?.let { ShareCardRenderer.render(it) }
        previewBitmap?.recycle()
        previewBitmap = next
    }

    DisposableEffect(Unit) {
        onDispose { previewBitmap?.recycle() }
    }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "书摘卡预览",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── 真实渲染位图：空帧给绢帛底占位，不空白崩框 ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ComponentTokens.bgSurface),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "书摘卡预览",
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    BasicText(
                        text = "正在排版…",
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
            }

            // ── 水印开关：自绘胶囊，不引不存在的 Compose 开关件 ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "叠水印",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                WatermarkToggle(checked = enabled, onChange = { enabled = it })
            }

            // ── 落点档：角标 / 斜纹 / 署名条三档 ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KindButton(
                    label = "角标",
                    selected = kind == WatermarkKind.CornerStamp,
                    onClick = { kind = WatermarkKind.CornerStamp },
                    modifier = Modifier.weight(1f),
                )
                KindButton(
                    label = "斜纹",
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

            // ── 署名 / 水印文案：BasicTextField 叠层占位，Foundation 无 placeholder 参数 ──
            BasicText(
                text = "署名文案",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (signature.isBlank()) {
                    BasicText(
                        text = "作者 · 出处",
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
                BasicTextField(
                    value = signature,
                    onValueChange = { signature = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // ── 动作行：复制纯文本兜底 / 确认导出 ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InkButton(
                    text = "复制文字",
                    onClick = onCopyPlain,
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
                InkButton(
                    text = "生成并分享",
                    onClick = {
                        onExport(
                            ShareWatermarkConfig(
                                enabled = enabled,
                                kind = kind,
                                stampText = signature.ifBlank { null },
                            ),
                        )
                    },
                    variant = InkButtonVariant.PRIMARY,
                    enabled = previewBitmap != null,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 水印开关胶囊：左关右开，暖金拇指；点击切档。 */
@Composable
private fun WatermarkToggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    val track = if (checked) ComponentTokens.brandGold else ComponentTokens.colorDivider
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(track)
            .clickable { onChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .width(44.dp),
        horizontalArrangement = if (checked) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White),
        )
    }
}

/** 落点档按钮：RowScope 扩展吃 `Modifier.weight(1f)`；选中暖金描边 + 浅金底。 */
@Composable
private fun RowScope.KindButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) ComponentTokens.brandGold.copy(alpha = 0.12f) else ComponentTokens.bgSurface
    val border = if (selected) ComponentTokens.brandGold else ComponentTokens.colorDivider
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
        )
    }
}
