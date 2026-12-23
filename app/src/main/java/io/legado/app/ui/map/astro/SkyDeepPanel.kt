package io.legado.app.ui.map.astro

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.globe.GlobeTokens

/**
 * 星象深推演信息层渲染件（纯展示，不持有状态、不读资产 / 网络）。
 *
 * 〔信息层分层〕自上而下：
 *  1. 分区汇总：可见星官总数 + 三垣 / 四象分组计数；
 *  2. 星官条：每官附分区与八风方位（至多 [ASTERISM_DEEP_LIMIT] 个，其余仍在画布星点内）；
 *  3. 值日条：当日 / 次日值日宿（七元甲子配日）+ 日躔宿 · 月离宿（黄经落宿）；
 *  4. 四象宿位画廊：二十八宿按四象分组上屏，色取 [MansionAspectPalette]，点选看宿名 / 象属 / 当值；
 *  5. 天体条：日月五星各附所在宿 · 方位 · 见 / 伏 · 顺逆留；
 *  6. 成象关系：合朔 / 冲 / 大距 / 五星连珠，单列一行。
 *
 * 〔兜底口径〕星官层缺件出「星官目录待载」；天体层缺件出「天象推演暂缺」；方位 / 宿名
 * 未解得落「待考」占位，不猜值。配色：文本层走 [GlobeTokens]，四象色走 [MansionAspectPalette]。
 */
@Composable
internal fun SkyDeepPanel(report: SkyDeepBridge.DeepReport, modifier: Modifier = Modifier) {
    var selectedCode by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // ① 分区汇总 + ② 星官条
        when {
            report.asterismMissing -> DeepLine(
                text = "星官目录待载",
                style = secondaryStyle(),
            )
            report.asterisms.isNotEmpty() -> {
                val groups = report.asterisms.groupingBy { groupShort(it.group) }.eachCount()
                val groupSummary = groups.entries.joinToString(" · ") { (name, count) -> "$name $count" }
                DeepLine(
                    text = "可见星官 ${report.asterisms.size}　$groupSummary",
                    style = primaryStyle(),
                )
                val chips = report.asterisms.take(ASTERISM_DEEP_LIMIT).joinToString(" · ") { asterism ->
                    val direction = asterism.direction
                    val tail = listOfNotNull(groupShort(asterism.group), direction)
                    "${asterism.name}〔${tail.joinToString("·")}〕"
                }
                DeepLine(text = chips, style = secondaryStyle())
            }
        }

        // ③ 值日条 + 日躔 / 月离条
        when {
            report.bodyMissing -> DeepLine(
                text = "天象推演暂缺",
                style = secondaryStyle(),
            )
            report.bodies.isNotEmpty() -> {
                val sunMansion = report.sunMansion ?: "—"
                val moonMansion = report.moonMansion ?: "—"
                DeepLine(
                    text = "日躔 $sunMansion · 月离 $moonMansion",
                    style = secondaryStyle(),
                )
            }
        }

        val duty = report.duty
        when {
            duty != null -> DeepLine(
                text = "值日 ${duty.todayName}〔${groupShort(duty.todayGroup)}〕·次日 ${duty.tomorrowName}　${duty.ganzhi}·第${duty.yuan}元",
                style = goldStyle(),
            )
            report.dutyMissing != null -> DeepLine(
                text = "值日宿待考：${report.dutyMissing}",
                style = secondaryStyle(),
            )
        }

        // 时辰干支（起例回源 core 五鼠遁）：日干未知 / 时辰越界落 null，不列时禽配宿。
        report.dayCosmo.hourGanzhi?.let { hourGanzhi ->
            DeepLine(
                text = "时干支 $hourGanzhi（五鼠遁起时）",
                style = secondaryStyle(),
            )
        }
        DeepLine(
            text = "月离为月亮黄经当下落宿（天文实测）；时禽配宿与月宿值日轮步无 core 表出处，本屏不列、不臆配。",
            style = secondaryStyle(),
        )

        // ④ 四象宿位画廊：点按该行在本组内轮换选中，选中宿详情落于画廊之下。
        val aspects = report.gallery.groupBy { it.aspectLabel }
        aspects.forEach { (aspectLabel, cards) ->
            val accent = MansionAspectPalette.aspectOf(cards.firstOrNull()?.group).color
            val selectedIndex = cards.indexOfFirst { it.code == selectedCode }
            val chips = cards.joinToString(" · ") { card ->
                val mark = when (card.dutyState) {
                    SkyDeepBridge.DutyState.TODAY -> "●"
                    SkyDeepBridge.DutyState.TOMORROW -> "○"
                    SkyDeepBridge.DutyState.IDLE -> ""
                }
                val body = if (card.code == selectedCode) "〔${card.name}〕" else card.name
                "$mark$body"
            }
            DeepLine(
                text = "$aspectLabel　$chips",
                style = TextStyle(
                    color = accent,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures {
                        val next = if (selectedIndex < 0) 0 else (selectedIndex + 1) % cards.size
                        selectedCode = cards[next].code
                    }
                },
            )
        }

        // 点选宿详情：宿名 / 象属 / 当值关系；吉凶宜忌无文献出处，不列。
        val selected = report.gallery.firstOrNull { it.code == selectedCode }
        if (selected != null) {
            val dutyText = when (selected.dutyState) {
                SkyDeepBridge.DutyState.TODAY -> "今日当值（值日宿）"
                SkyDeepBridge.DutyState.TOMORROW -> "次日当值"
                SkyDeepBridge.DutyState.IDLE -> "非今日当值"
            }
            DeepLine(
                text = "${selected.name}〔${selected.aspectLabel}〕· $dutyText",
                style = primaryStyle(),
            )
            DeepLine(
                text = "传统吉凶宜忌无文献出处，本屏不列；值日按日干支七元甲子轮推。",
                style = secondaryStyle(),
            )
        }

        // ⑤ 天体条
        if (!report.bodyMissing && report.bodies.isNotEmpty()) {
            val bodyLine = report.bodies.joinToString(" · ") { body ->
                val mansion = body.mansionName ?: "宿待考"
                val direction = body.direction ?: "方位待考"
                val visibility = if (body.aboveHorizon) "见" else "伏"
                val motion = if (body.motion != "—") "·${body.motion}" else ""
                "${body.label} $mansion·$direction·$visibility$motion"
            }
            DeepLine(text = bodyLine, style = secondaryStyle())
        }

        // ⑥ 成象关系（无成象不渲染该行）
        report.relations.forEach { relation ->
            DeepLine(text = "天象：$relation", style = goldStyle())
        }
    }
}

/** 单行文案：统一 12sp 宋体，颜色由 style 收口。 */
@Composable
private fun DeepLine(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        style = style,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

/** 分区短名：四象取兽名，三垣保留原称，缺考原样回传。 */
private fun groupShort(group: String): String = when {
    group.contains("苍龙") -> "苍龙"
    group.contains("玄武") -> "玄武"
    group.contains("白虎") -> "白虎"
    group.contains("朱雀") -> "朱雀"
    group.contains("三垣") -> "三垣"
    else -> group
}

@Composable
private fun primaryStyle() = TextStyle(
    color = Color(GlobeTokens.textPrimary),
    fontSize = ComponentTokens.fontSize12,
    fontFamily = InkFonts.composeFamily,
)

@Composable
private fun secondaryStyle() = TextStyle(
    color = Color(GlobeTokens.textTertiary),
    fontSize = ComponentTokens.fontSize12,
    fontFamily = InkFonts.composeFamily,
)

@Composable
private fun goldStyle() = TextStyle(
    color = Color(GlobeTokens.brandGold),
    fontSize = ComponentTokens.fontSize12,
    fontFamily = InkFonts.composeFamily,
)

/** 星官条至多列 8 个：与 X5 既有星官条上限同口径，其余星官仍在画布星点内。 */
private const val ASTERISM_DEEP_LIMIT = 8
