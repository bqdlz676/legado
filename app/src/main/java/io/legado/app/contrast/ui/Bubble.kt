package io.legado.app.contrast.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.data.ContextAnchor
import io.legado.app.contrast.data.DictEntry
import io.legado.app.contrast.data.Disambiguator
import io.legado.app.contrast.data.EraEntry
import io.legado.app.contrast.data.Resolution
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens
import kotlin.math.roundToInt

/** 阅读页一次点选：global=全文下标，ch=所点字，term=命中的词条（可空）。 */
data class Selected(val global: Int, val ch: String, val term: String?)

/**
 * 点字气泡（设计规格 §4.2 + GL-035）：
 * 尖角对准字心、上方越界自动翻下方；250ms spring 弹入（0.3 → 过冲 → 1.0，origin 钉在尖角）；
 * 纸片面板 = 宣纸面 + 金线细边 + 顶部金杠与两粒金点；内容三型：纪年卡 / 实体消歧卡 / 单字字典卡。
 */
@Composable
fun Bubble(
    repo: SeedRepository,
    sel: Selected,
    anchor: ContextAnchor,
    anchorPx: Offset,
    boundsW: Float,
    boundsH: Float,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val appear = remember(sel) { Animatable(0.3f) }
    LaunchedEffect(sel) {
        appear.snapTo(0.3f)
        appear.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 520f))
    }
    val resolution = remember(sel.term, anchor.year) {
        sel.term?.let { Disambiguator.resolve(it, anchor, repo.eras(), repo.states()) }
    }
    val entry = remember(sel.ch) { repo.dict(sel.ch) }

    val gap = with(density) { 12.dp.toPx() }
    val edge = with(density) { 8.dp.toPx() }
    val arrowH = with(density) { 8.dp.toPx() }
    val maxW: Dp = with(density) { (boundsW * 0.72f).coerceAtMost(boundsW - edge * 2f).toDp() }
    val bwPx = with(density) { maxW.toPx() }
    val insetMin = with(density) { 14.dp.toPx() }

    var boxSize by remember(sel) { mutableStateOf(IntSize.Zero) }
    val bh = boxSize.height.toFloat()
    val totalH = bh + arrowH
    val above = anchorPx.y - totalH - gap >= edge
    val x = (anchorPx.x - bwPx / 2f).coerceIn(edge, (boundsW - bwPx - edge).coerceAtLeast(edge))
    val yRaw = if (above) anchorPx.y - totalH - gap else anchorPx.y + gap
    val y = if (bh > 0f) yRaw.coerceIn(edge, (boundsH - totalH - edge).coerceAtLeast(edge)) else yRaw
    val anchorLocal = (anchorPx.x - x).coerceIn(insetMin, (bwPx - insetMin).coerceAtLeast(insetMin))

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .width(maxW)
                .graphicsLayer {
                    scaleX = appear.value
                    scaleY = appear.value
                    alpha = appear.value.coerceIn(0f, 1f)
                    // 以尖角为原点弹出，像纸片从字面翻上来。
                    transformOrigin = TransformOrigin(0.5f, if (above) 1f else 0f)
                },
        ) {
            BubblePaper(
                sel = sel,
                resolution = resolution,
                entry = entry,
                anchorX = anchorLocal,
                above = above,
                arrowH = arrowH,
                onSize = { boxSize = it },
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun BubblePaper(
    sel: Selected,
    resolution: Resolution?,
    entry: DictEntry?,
    anchorX: Float,
    above: Boolean,
    arrowH: Float,
    onSize: (IntSize) -> Unit,
    onClose: () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .onSizeChanged(onSize)
            .drawBehind {
                // 尖角三角：画在面板外侧（drawBehind 在 clip 之前，所以不被裁掉）。
                val cx = anchorX
                val w2 = 7f.dp.toPx()
                val p = Path()
                if (above) {
                    p.moveTo(cx, size.height + arrowH)
                    p.lineTo(cx - w2, size.height - 1f)
                    p.lineTo(cx + w2, size.height - 1f)
                } else {
                    p.moveTo(cx, -arrowH)
                    p.lineTo(cx - w2, 1f)
                    p.lineTo(cx + w2, 1f)
                }
                p.close()
                drawPath(p, Tokens.BgSurface)
                val edgeCol = Tokens.BrandGold.copy(alpha = 0.6f)
                if (above) {
                    drawLine(edgeCol, Offset(cx, size.height + arrowH), Offset(cx - w2, size.height), 1.2f)
                    drawLine(edgeCol, Offset(cx, size.height + arrowH), Offset(cx + w2, size.height), 1.2f)
                } else {
                    drawLine(edgeCol, Offset(cx, -arrowH), Offset(cx - w2, 0f), 1.2f)
                    drawLine(edgeCol, Offset(cx, -arrowH), Offset(cx + w2, 0f), 1.2f)
                }
            }
            .clip(shape)
            .background(Tokens.BgSurface)
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Tokens.BrandGold.copy(alpha = 0.70f),
                        Tokens.BrandCopper.copy(alpha = 0.35f),
                        Tokens.BrandGold.copy(alpha = 0.50f),
                    ),
                ),
                shape,
            ),
    ) {
        // 顶部金杠 + 两端金点（设计规格 §4.1 容器）。
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(6.dp),
        ) {
            val cy = size.height / 2f
            val x0 = 12f.dp.toPx()
            val x1 = size.width - 12f.dp.toPx()
            drawLine(Tokens.BrandGold.copy(alpha = 0.75f), Offset(x0, cy), Offset(x1, cy), strokeWidth = 1.2f.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Tokens.BrandGold, 2.2f.dp.toPx(), Offset(x0, cy))
            drawCircle(Tokens.BrandGold, 2.2f.dp.toPx(), Offset(x1, cy))
        }
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 14.dp)) {
            Column(Modifier.weight(1f)) {
                when (resolution) {
                    is Resolution.Era -> EraBody(resolution.entry, entry)
                    is Resolution.Entity -> EntityBody(resolution, entry)
                    null -> DictBody(sel.ch, entry)
                }
            }
            InkText(
                "×",
                Modifier
                    .inkButton(onClose, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                color = Tokens.TextTertiary,
                sizeSp = 14f,
                lineHeightSp = 16f,
            )
        }
    }
}

@Composable
private fun EraBody(e: EraEntry, entry: DictEntry?) {
    InkText("纪年 · 干支", color = Tokens.BrandCopper, sizeSp = 10f, lineHeightSp = 14f, letterSpacingSp = 2f)
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        InkText(e.label, sizeSp = 22f, weight = FontWeight.Bold, lineHeightSp = 28f)
        Spacer(Modifier.width(8.dp))
        SealBadge(Disambiguator.confidenceLabel(e.confidence))
    }
    Spacer(Modifier.height(6.dp))
    InkText("公元前 ${e.yearBce} 年", color = Tokens.TextAccent, sizeSp = 20f, weight = FontWeight.Bold, lineHeightSp = 26f)
    Spacer(Modifier.height(2.dp))
    InkText("${e.ganzhi}年 · 生肖${e.zodiac}", color = Tokens.BrandCopper, sizeSp = 14f, lineHeightSp = 20f, letterSpacingSp = 1f)
    Spacer(Modifier.height(8.dp))
    InkDivider()
    Spacer(Modifier.height(8.dp))
    InkText(
        "${e.state}国 · ${e.ruler}",
        color = Tokens.TextSecondary,
        sizeSp = 12f,
        lineHeightSp = 18f,
    )
    Spacer(Modifier.height(2.dp))
    InkText("出处：${e.source}", color = Tokens.TextTertiary, sizeSp = 10f, lineHeightSp = 15f)
    if (entry != null) {
        Spacer(Modifier.height(6.dp))
        InkText(
            "「${entry.ch}」${entry.pinyin}　${entry.meaning.take(44)}…",
            color = Tokens.TextTertiary,
            sizeSp = 11f,
            lineHeightSp = 16f,
        )
    }
}

@Composable
private fun EntityBody(r: Resolution.Entity, entry: DictEntry?) {
    InkText("实体 · 消歧", color = Tokens.BrandCopper, sizeSp = 10f, lineHeightSp = 14f, letterSpacingSp = 2f)
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        InkText(r.term, sizeSp = 28f, weight = FontWeight.Bold, lineHeightSp = 32f)
        Spacer(Modifier.width(10.dp))
        InkText(entry?.pinyin ?: "", color = Tokens.TextSecondary, sizeSp = 13f)
    }
    Spacer(Modifier.height(6.dp))
    val p = r.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(3.dp)
                .height(16.dp)
                .background(Tokens.TextAccent),
        )
        Spacer(Modifier.width(6.dp))
        InkText(
            "${p.kind} · ${r.term}（${p.spanLabel()}）",
            color = Tokens.TextAccent,
            sizeSp = 16f,
            weight = FontWeight.SemiBold,
            lineHeightSp = 22f,
        )
    }
    Spacer(Modifier.height(6.dp))
    InkText("都 ${p.capital} · ${p.today}", color = Tokens.TextSecondary, sizeSp = 13f, lineHeightSp = 19f)
    InkText(
        "出处：${p.source} · 置信 ${Disambiguator.confidenceLabel(p.confidence)}",
        color = Tokens.TextTertiary,
        sizeSp = 10f,
        lineHeightSp = 15f,
    )
    if (r.others.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        InkDivider()
        Spacer(Modifier.height(8.dp))
        InkText("其他义项（不默认命中）", color = Tokens.BrandCopper, sizeSp = 10f, lineHeightSp = 14f, letterSpacingSp = 1f)
        r.others.forEach { o ->
            Spacer(Modifier.height(3.dp))
            InkText(
                "· ${o.kind}　${o.spanLabel()}　${o.today}（${Disambiguator.confidenceLabel(o.confidence)}）",
                color = Tokens.TextTertiary,
                sizeSp = 12f,
                lineHeightSp = 17f,
            )
        }
    }
}

@Composable
private fun DictBody(ch: String, entry: DictEntry?) {
    InkText("字 · 注", color = Tokens.BrandCopper, sizeSp = 10f, lineHeightSp = 14f, letterSpacingSp = 2f)
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        InkText(ch, sizeSp = 30f, weight = FontWeight.Bold, lineHeightSp = 34f)
        Spacer(Modifier.width(10.dp))
        InkText(entry?.pinyin ?: "", color = Tokens.TextSecondary, sizeSp = 14f, lineHeightSp = 22f)
    }
    Spacer(Modifier.height(6.dp))
    if (entry != null) {
        InkText(entry.meaning.take(96), color = Tokens.TextSecondary, sizeSp = 13f, lineHeightSp = 20f)
        Spacer(Modifier.height(6.dp))
        InkText(
            "出处：${entry.source} · 置信 ${Disambiguator.confidenceLabel(entry.confidence)}",
            color = Tokens.TextTertiary,
            sizeSp = 10f,
            lineHeightSp = 15f,
        )
    } else {
        InkText("词典未收此字 · 已标记待校，不阻断阅读。", color = Tokens.TextTertiary, sizeSp = 13f, lineHeightSp = 19f)
    }
}