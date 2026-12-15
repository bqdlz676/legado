package io.legado.app.contrast.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.data.ContextAnchor
import io.legado.app.contrast.data.DictEntry
import io.legado.app.contrast.data.Disambiguator
import io.legado.app.contrast.data.EraEntry
import io.legado.app.contrast.data.Resolution
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens

/** 阅读页一次点选：global=全文下标，ch=所点字，term=命中的词条（可空）。 */
data class Selected(val global: Int, val ch: String, val term: String?)

/**
 * 点字气泡（GL-035：气泡弹入 cubic-bezier(0.34,1.56,0.64,1) / 250ms）。
 * 三种内容：纪年卡（鲁隐公元年→前722 己未）／实体消歧卡（晋→春秋晋国）／单字字典卡（兜底）。
 */
@Composable
fun Bubble(
    repo: SeedRepository,
    sel: Selected,
    anchor: ContextAnchor,
    onClose: () -> Unit,
) {
    val appear = remember(sel) { Animatable(0f) }
    LaunchedEffect(sel) {
        appear.animateTo(1f, tween(durationMillis = Tokens.DUR_CARD, easing = Tokens.EaseBubble))
    }
    val resolution = remember(sel.term, anchor.year) {
        sel.term?.let { Disambiguator.resolve(it, anchor, repo.eras(), repo.states()) }
    }
    val entry = remember(sel.ch) { repo.dict(sel.ch) }

    InkPanel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .graphicsLayer {
                val p = appear.value
                alpha = if (p > 1f) 1f else p
                translationY = (1f - p) * Tokens.SPACE_CARD.dp.toPx() * 2f
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(Tokens.SPACE_CARD.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    when (resolution) {
                        is Resolution.Era -> EraBody(resolution.entry, entry)
                        is Resolution.Entity -> EntityBody(resolution, entry)
                        null -> DictBody(sel.ch, entry)
                    }
                }
                InkText(
                    "✕",
                    Modifier
                        .tapable(onClose)
                        .padding(start = 10.dp, bottom = 8.dp),
                    color = Tokens.TextTertiary,
                    sizeSp = 15f,
                    lineHeightSp = 18f,
                )
            }
        }
    }
}

@Composable
private fun EraBody(e: EraEntry, entry: DictEntry?) {
    InkText("纪年 · 干支", color = Tokens.BrandCopper, sizeSp = 11f, lineHeightSp = 15f)
    Spacer(Modifier.height(4.dp))
    InkText(e.label, sizeSp = 24f, weight = FontWeight.Bold, lineHeightSp = 30f)
    Spacer(Modifier.height(6.dp))
    InkText("公元前 ${e.yearBce} 年", color = Tokens.TextAccent, sizeSp = 18f, weight = FontWeight.SemiBold, lineHeightSp = 24f)
    InkText("${e.ganzhi}年 · 生肖${e.zodiac}", color = Tokens.BrandCopper, sizeSp = 14f, lineHeightSp = 20f)
    Spacer(Modifier.height(4.dp))
    InkText(
        "${e.state}国 · ${e.ruler} · ${Disambiguator.confidenceLabel(e.confidence)}",
        color = Tokens.TextSecondary,
        sizeSp = 12f,
        lineHeightSp = 18f,
    )
    InkText("出处：${e.source}", color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 15f)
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkText(r.term, sizeSp = 30f, weight = FontWeight.Bold, lineHeightSp = 34f)
        Spacer(Modifier.width(10.dp))
        InkText(entry?.pinyin ?: "", color = Tokens.TextSecondary, sizeSp = 14f)
    }
    Spacer(Modifier.height(6.dp))
    val p = r.primary
    InkText(
        "${p.kind} · ${r.term}（${p.spanLabel()}）",
        color = Tokens.TextAccent,
        sizeSp = 17f,
        weight = FontWeight.SemiBold,
        lineHeightSp = 23f,
    )
    Spacer(Modifier.height(4.dp))
    InkText("都 ${p.capital} · ${p.today}", color = Tokens.TextSecondary, sizeSp = 13f, lineHeightSp = 19f)
    InkText(
        "出处：${p.source} · 置信 ${Disambiguator.confidenceLabel(p.confidence)}",
        color = Tokens.TextTertiary,
        sizeSp = 11f,
        lineHeightSp = 16f,
    )
    if (r.others.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        InkText("其他义项（不默认命中）", color = Tokens.BrandCopper, sizeSp = 11f, lineHeightSp = 15f)
        r.others.forEach { o ->
            Spacer(Modifier.height(2.dp))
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkText(ch, sizeSp = 30f, weight = FontWeight.Bold, lineHeightSp = 34f)
        Spacer(Modifier.width(10.dp))
        InkText(entry?.pinyin ?: "", color = Tokens.TextSecondary, sizeSp = 14f)
    }
    Spacer(Modifier.height(6.dp))
    if (entry != null) {
        InkText(entry.meaning.take(96), color = Tokens.TextSecondary, sizeSp = 13f, lineHeightSp = 20f)
        Spacer(Modifier.height(4.dp))
        InkText(
            "出处：${entry.source} · 置信 ${Disambiguator.confidenceLabel(entry.confidence)}",
            color = Tokens.TextTertiary,
            sizeSp = 11f,
            lineHeightSp = 15f,
        )
    } else {
        InkText("词典未收此字 · 已标记待校，不阻断阅读。", color = Tokens.TextTertiary, sizeSp = 13f)
    }
}