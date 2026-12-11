package io.legado.app.ui.map.astro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.globe.GlobeTokens

/**
 * 星象深推演信息层渲染件（纯展示，不持有状态、不读资产 / 网络）。
 *
 * 〔信息层分层〕自上而下：
 *  1. 分区汇总：可见星官总数 + 三垣 / 四象分组计数；
 *  2. 星官条：每官附分区与八风方位（至多 [ASTERISM_DEEP_LIMIT] 个，其余仍在画布星点内）；
 *  3. 宿属条：日躔宿 · 月离宿（二十八宿环带定位内核回注）；
 *  4. 天体条：日月五星各附所在宿 · 方位 · 见 / 伏 · 顺逆留；
 *  5. 成象关系：合朔 / 冲 / 大距 / 五星连珠，单列一行。
 *
 * 〔兜底口径〕星官层缺件出「星官目录待载」；天体层缺件出「天象推演暂缺」；方位 / 宿名
 * 未解得落「待考」占位，不猜值。配色全走 [GlobeTokens]，不另造裸色值。
 */
@Composable
internal fun SkyDeepPanel(report: SkyDeepBridge.DeepReport, modifier: Modifier = Modifier) {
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

        // ③④ 宿属条 + 天体条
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
                val bodyLine = report.bodies.joinToString(" · ") { body ->
                    val mansion = body.mansionName ?: "宿待考"
                    val direction = body.direction ?: "方位待考"
                    val visibility = if (body.aboveHorizon) "见" else "伏"
                    val motion = if (body.motion != "—") "·${body.motion}" else ""
                    "${body.label} $mansion·$direction·$visibility$motion"
                }
                DeepLine(text = bodyLine, style = secondaryStyle())
            }
        }

        // ⑤ 成象关系（无成象不渲染该行）
        report.relations.forEach { relation ->
            DeepLine(text = "天象：$relation", style = goldStyle())
        }
    }
}

/** 单行文案：统一 12sp 宋体，颜色由 style 收口。 */
@Composable
private fun DeepLine(text: String, style: TextStyle) {
    BasicText(
        text = text,
        style = style,
        modifier = Modifier.padding(horizontal = 4.dp),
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
    fontSize = 12.sp,
    fontFamily = FontFamily.Serif,
)

@Composable
private fun secondaryStyle() = TextStyle(
    color = Color(GlobeTokens.textTertiary),
    fontSize = 12.sp,
    fontFamily = FontFamily.Serif,
)

@Composable
private fun goldStyle() = TextStyle(
    color = Color(GlobeTokens.brandGold),
    fontSize = 12.sp,
    fontFamily = FontFamily.Serif,
)

/** 星官条至多列 8 个：与 X5 既有星官条上限同口径，其余星官仍在画布星点内。 */
private const val ASTERISM_DEEP_LIMIT = 8
