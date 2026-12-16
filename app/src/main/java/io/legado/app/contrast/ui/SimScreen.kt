package io.legado.app.contrast.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.design.Tokens
import io.legado.app.contrast.sim.CampaignParser
import io.legado.app.contrast.sim.SimEngine
import io.legado.app.contrast.sim.TerrainGrid

/**
 * 推演沙盘屏（ENG-023 自动模式）：选战役 → 点「开始推演」→ 引擎跑完每回合 → 逐回合结果列表 + 终局地图。
 * 换战役只换 JSON（ENG-002）：这里不写任何一场仗的规则，只读 assets/campaigns 下的战役 JSON + 对应高度图。
 * 边界：资产缺失/解析失败 → CenterHint 兜底（GL-039 不崩溃）。
 */
@Composable
fun SimScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var campaignId by remember { mutableStateOf("gaixia") }
    var result by remember(campaignId) { mutableStateOf<SimEngine.SimResult?>(null) }
    val loaded = remember(campaignId) {
        runCatching {
            val assets = ctx.applicationContext.assets
            val json = assets.open("campaigns/$campaignId.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val spec = CampaignParser.parse(json)
            val hm = assets.open(spec.heightMap).bufferedReader(Charsets.UTF_8).use { it.readText() }
            spec to TerrainGrid.parse(hm)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Tokens.BgPage)
            .padding(horizontal = Tokens.SPACE_PAGE.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkText(
                "‹ 书架",
                Modifier
                    .tapable(onBack)
                    .padding(vertical = 6.dp),
                color = Tokens.TextSecondary,
                sizeSp = 15f,
            )
            Spacer(Modifier.weight(1f))
            InkText("推演沙盘", sizeSp = 17f, weight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(44.dp))
        }
        Spacer(Modifier.height(12.dp))
        InkDivider()
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SimChip("垓下之战 · 30 回合", campaignId == "gaixia") { campaignId = "gaixia" }
            SimChip("长平之战 · 60 回合", campaignId == "changping") { campaignId = "changping" }
        }
        Spacer(Modifier.height(10.dp))

        val pair = loaded.getOrNull()
        if (pair == null) {
            Box(Modifier.weight(1f)) { CenterHint("战役数据缺失 · 已兜底（GL-039 不崩）") }
        } else {
            val (spec, grid) = pair
            val r = result
            val shown: List<Triple<Int, Int, Color>> = r?.turns?.lastOrNull()?.armies
                ?.filter { it.alive }
                ?.map { Triple(it.x, it.y, sideColor(it.side)) }
                ?: spec.armies.map { Triple(it.posX, it.posY, sideColor(it.side)) }

            InkPanel(Modifier.fillMaxWidth().height(220.dp)) {
                Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                    val n = grid.size
                    val cell = size.width / n
                    for (y in 0 until n) for (x in 0 until n) {
                        val h = grid.h(x, y)
                        val c = when {
                            h <= 0 -> Tokens.ColorLink.copy(alpha = 0.35f)
                            h <= 3 -> Tokens.BgPage
                            h <= 5 -> Tokens.ColorGlow
                            else -> Tokens.BrandGold
                        }
                        drawRect(color = c, topLeft = Offset(x * cell, y * cell), size = Size(cell + 0.5f, cell + 0.5f))
                    }
                    for (a in shown) {
                        drawCircle(
                            color = a.third,
                            radius = maxOf(3.5f, cell * 0.9f),
                            center = Offset((a.first + 0.5f) * cell, (a.second + 0.5f) * cell),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                SimPrimary("开始推演") {
                    result = runCatching { SimEngine(spec, grid).autoRun() }.getOrNull()
                }
                Spacer(Modifier.width(12.dp))
                if (r != null) {
                    InkText(r.verdict, color = Tokens.TextAccent, sizeSp = 13f, modifier = Modifier.weight(1f))
                } else {
                    InkText("${spec.era} · ${spec.armies.size} 军", color = Tokens.TextTertiary, sizeSp = 12f)
                }
            }
            Spacer(Modifier.height(10.dp))

            if (r == null) {
                Box(Modifier.weight(1f)) { CenterHint("点「开始推演」：引擎自动跑完每一回合") }
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    r.turns.forEach { t ->
                        InkText("第 ${t.turn} 回合", color = Tokens.TextSecondary, sizeSp = 13.5f, weight = FontWeight.SemiBold)
                        t.entries.forEach { e ->
                            InkText("· $e", color = Tokens.TextPrimary, sizeSp = 12.5f, lineHeightSp = 18f)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

private fun sideColor(side: String): Color = when (side) {
    "chu", "zhao" -> Tokens.TextAccent
    else -> Tokens.BrandCopper
}

@Composable
private fun SimChip(label: String, selected: Boolean, onTap: () -> Unit) {
    val shape = RoundedCornerShape(Tokens.RADIUS_CHIP.dp)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) Tokens.TextPrimary else Tokens.BgSurface)
            .border(1.dp, Tokens.ColorDivider, shape)
            .tapable(onTap)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        InkText(label, color = if (selected) Tokens.BgPage else Tokens.TextSecondary, sizeSp = 12.5f)
    }
}

@Composable
private fun SimPrimary(label: String, onTap: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
            .background(Tokens.TextAccent)
            .tapable(onTap)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        InkText(label, color = Tokens.BgPage, sizeSp = 14f, weight = FontWeight.SemiBold)
    }
}