package io.legado.app.contrast.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.data.Disambiguator
import io.legado.app.contrast.data.EraEntry
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens
import io.legado.app.contrast.design.drawGoldHairline
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 春秋纪年屏：旧版 14 行平铺文字列表 → 东方美学时间轴。
 * 顶部选中年大卡（大号纪年 + 干支生肖 + 干支年轮 Canvas），下方左侧金线贯穿的竖向时间轴，
 * 点条目切换大卡（250ms 淡入）。底色由外壳宣纸铺好，本屏不再自铺不透明背景。
 */

// 十二生肖序（与 data/Chronology.kt 的 ZODIAC 同序），年轮刻度按此落位。
private val ZODIAC_ORDER = listOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")

@Composable
fun ChronologyScreen(repo: SeedRepository, onBack: () -> Unit) {
    val eras = repo.eras()
    // 默认选中第一条；索引越界时回落到首条，防空列表/数据缩水崩溃。
    var selectedIndex by remember { mutableIntStateOf(0) }

    Column(
        Modifier
            .fillMaxSize(),
    ) {
        // 公共顶栏：返回 + 标题，底下金线由组件内部画好（自带页边距，外层不再重复 padding）。
        ScreenTopBar(title = "春秋纪年", onBack = onBack)

        if (eras.isEmpty()) {
            // 空态兜底：资源缺失也不留白屏（GL-039 不 throw）。
            CenterHint("纪年表缺失 · 已兜底")
        } else {
            val safeIndex = selectedIndex.coerceIn(0, eras.lastIndex)
            val selected = eras[safeIndex]

            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = Tokens.SPACE_PAGE.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(Tokens.SPACE_CARD.dp))
                EraHeroCard(selected)
                Spacer(Modifier.height(18.dp))

                eras.forEachIndexed { index, entry ->
                    EraTimelineRow(
                        entry = entry,
                        selected = index == safeIndex,
                        isFirst = index == 0,
                        isLast = index == eras.lastIndex,
                        onSelect = { selectedIndex = index },
                    )
                }

                Spacer(Modifier.height(14.dp))
                // 换算口径沿用原文案；底部导航留白由外壳统一预留，这里只留呼吸间距。
                InkText(
                    "换算口径：公元 4 年为甲子年；公元前 n 年取天文年 1−n 推六十甲子（已与 calendar/ganzhi_years.tsv 交叉验证）。",
                    color = Tokens.TextTertiary,
                    sizeSp = 11f,
                    lineHeightSp = 17f,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** 选中年大卡：大号纪年 + 干支生肖 + 出处；右侧干支年轮装饰。 */
@Composable
private fun EraHeroCard(entry: EraEntry) {
    InkPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Tokens.SPACE_CARD.dp)) {
            // 切换条目时 250ms 淡入上浮（Crossfade 稳定 API，不用实验性动画）。
            Crossfade(
                targetState = entry,
                animationSpec = tween(Tokens.DUR_CARD, easing = Tokens.EaseCardOut),
                label = "eraHero",
            ) { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            InkText("前", color = Tokens.TextTertiary, sizeSp = 15f, lineHeightSp = 20f)
                            Spacer(Modifier.width(4.dp))
                            InkText(
                                "${e.yearBce}",
                                sizeSp = 34f,
                                weight = FontWeight.Bold,
                                lineHeightSp = 38f,
                            )
                            Spacer(Modifier.width(4.dp))
                            InkText("年", color = Tokens.TextSecondary, sizeSp = 15f, lineHeightSp = 20f)
                        }
                        Spacer(Modifier.height(6.dp))
                        InkText(
                            "${e.ganzhi} · ${e.zodiac}",
                            sizeSp = 22f,
                            weight = FontWeight.SemiBold,
                            color = Tokens.BrandCopper,
                            lineHeightSp = 28f,
                        )
                        Spacer(Modifier.height(6.dp))
                        InkText(
                            "${e.state}国 · ${e.ruler} · ${Disambiguator.confidenceLabel(e.confidence)}",
                            color = Tokens.TextSecondary,
                            sizeSp = 12f,
                            lineHeightSp = 17f,
                        )
                    }
                    ZodiacRing(e, Modifier.size(88.dp).padding(start = 8.dp))
                }
            }

            Spacer(Modifier.height(10.dp))
            Canvas(Modifier.fillMaxWidth().height(1.dp)) {
                drawGoldHairline(size.height / 2f, alpha = 0.4f)
            }
            Spacer(Modifier.height(8.dp))
            InkText(
                entry.source,
                color = Tokens.TextTertiary,
                sizeSp = 11f,
                lineHeightSp = 16f,
            )
        }
    }
}

/**
 * 干支年轮：细金圈 + 12 枚刻度点，当前生肖位朱砂点 + 暖金光晕。
 * 静态绘制（不挂无限重绘），避免常驻动画耗电；光晕靠两层低透明金圆叠出。
 */
@Composable
private fun ZodiacRing(entry: EraEntry, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val px = 1.dp.toPx()
        val rOuter = minOf(size.width, size.height) / 2f - 4f

        // 细金圈
        drawCircle(
            Tokens.BrandGold.copy(alpha = 0.55f),
            rOuter,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f),
        )
        // 内圈淡金，托住年轮层次
        drawCircle(
            Tokens.BrandCopper.copy(alpha = 0.18f),
            rOuter * 0.62f,
            center = Offset(cx, cy),
            style = Stroke(width = 0.8f),
        )

        val active = ZODIAC_ORDER.indexOf(entry.zodiac)
        for (i in 0 until 12) {
            val ang = (-90f + i * 30f) * PI.toFloat() / 180f
            val dx = cos(ang)
            val dy = sin(ang)
            val on = i == active
            val r0 = rOuter - (if (on) 8f * px else 5f * px)
            val r1 = rOuter
            drawLine(
                color = if (on) Tokens.TextAccent else Tokens.BrandCopper.copy(alpha = 0.75f),
                start = Offset(cx + dx * r0, cy + dy * r0),
                end = Offset(cx + dx * r1, cy + dy * r1),
                strokeWidth = if (on) 2.2f * px else 1.1f * px,
                cap = StrokeCap.Round,
            )
            if (on) {
                val pos = Offset(cx + dx * (rOuter - 8f * px), cy + dy * (rOuter - 8f * px))
                // 暖金光晕：低透明金圆外扩，代替不可用的 BlurMaskFilter。
                drawCircle(Tokens.BrandGold.copy(alpha = 0.22f), 9f * px, pos)
                drawCircle(Tokens.TextAccent, 4.4f * px, pos)
            }
        }
    }
}

/** 时间轴单条：左侧金线节点 + 右侧纪年内容；可点切换大卡。 */
@Composable
private fun EraTimelineRow(
    entry: EraEntry,
    selected: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(66.dp)
            .inkButton(onTap = onSelect, shape = RoundedCornerShape(Tokens.RADIUS_CARD.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 轨道栏：固定宽，竖线在 Canvas 内按首/末条收尾；节点叠在竖线正中。
        Box(
            Modifier.width(30.dp).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2f
                // 首条从节点中心往下起线，末条到节点中心收线，首尾不留断头。
                val top = if (isFirst) size.height / 2f else 0f
                val bottom = if (isLast) size.height / 2f else size.height
                if (bottom > top) {
                    drawLine(
                        Tokens.BrandGold.copy(alpha = if (selected) 0.7f else 0.45f),
                        Offset(x, top),
                        Offset(x, bottom),
                        strokeWidth = 1.2f,
                        cap = StrokeCap.Round,
                    )
                }
            }
            // 选中：朱砂圆印（朱砂填 + 金环）；未选：铜金小圆点。
            Box(
                Modifier
                    .size(if (selected) 16.dp else 10.dp)
                    .clip(CircleShape)
                    .background(if (selected) Tokens.TextAccent else Tokens.BrandGold.copy(alpha = 0.5f))
                    .border(
                        1.dp,
                        if (selected) Tokens.BrandGold else Tokens.BrandCopper.copy(alpha = 0.6f),
                        CircleShape,
                    ),
            )
        }

        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            InkText(
                entry.label,
                sizeSp = 16f,
                weight = FontWeight.SemiBold,
                color = if (selected) Tokens.TextAccent else Tokens.TextPrimary,
                lineHeightSp = 21f,
            )
            InkText(
                "${entry.state}国 · ${entry.ruler} · ${Disambiguator.confidenceLabel(entry.confidence)}",
                color = Tokens.TextTertiary,
                sizeSp = 11f,
                lineHeightSp = 16f,
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            InkText(
                "前${entry.yearBce}",
                color = Tokens.TextAccent,
                sizeSp = 15f,
                weight = FontWeight.SemiBold,
                lineHeightSp = 20f,
            )
            InkText(
                "${entry.ganzhi} · ${entry.zodiac}",
                color = Tokens.BrandCopper,
                sizeSp = 12f,
                lineHeightSp = 16f,
            )
        }
    }
}
