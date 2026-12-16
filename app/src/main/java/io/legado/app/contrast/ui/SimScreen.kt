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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.design.Tokens
import io.legado.app.contrast.sim.CampaignParser
import io.legado.app.contrast.sim.SimEngine
import io.legado.app.contrast.sim.TerrainGrid
import kotlinx.coroutines.delay
import kotlin.math.max

/**
 * 推演沙盘屏（ENG-023 自动模式）：选战役 → 点「开始推演」→ 引擎跑完 → 逐回合回放 → 终局战报 + 回合军情卷。
 * 换战役只换 JSON（ENG-002）：这里不写任何一场仗的规则，只读 assets/campaigns/ 下的战役 JSON 与对应高度图。
 * 边界：资产缺失/解析失败 → CenterHint 兜底（GL-039 不崩溃）。
 * 视觉：绢帛军图 3D 隆起（见 SimTerrain.kt），入场 1200ms 时间线后定格，不持续重绘。
 */
@Composable
fun SimScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var campaignId by remember { mutableStateOf("gaixia") }
    var result by remember(campaignId) { mutableStateOf<SimEngine.SimResult?>(null) }
    var turnIndex by remember(campaignId) { mutableStateOf(0) }
    var elapsed by remember(campaignId) { mutableLongStateOf(0L) }

    val loaded = remember(campaignId) {
        runCatching {
            val assets = ctx.applicationContext.assets
            val json = assets.open("campaigns/$campaignId.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val spec = CampaignParser.parse(json)
            val hm = assets.open(spec.heightMap).bufferedReader(Charsets.UTF_8).use { it.readText() }
            spec to TerrainGrid.parse(hm)
        }
    }

    // 入场时间线：经纬网 → 隆起 → 雾气 → 棋子落定；到点即停，之后定格不重绘。
    LaunchedEffect(campaignId) {
        var start = -1L
        while (true) {
            withFrameNanos { frame ->
                if (start < 0L) start = frame
                elapsed = ((frame - start) / 1_000_000L).coerceAtMost(SIM_INTRO_MS.toLong())
            }
            if (elapsed >= SIM_INTRO_MS.toLong()) break
        }
    }

    val turns = result?.turns.orEmpty()

    // 逐回合回放：每回合 140ms 推进一格，结束定格终局。
    LaunchedEffect(result, campaignId) {
        if (turns.isEmpty()) return@LaunchedEffect
        // 新一轮推演从第 0 回合重新回放（否则第二次点「开始推演」会直接跳到终局）。
        turnIndex = 0
        while (turnIndex < turns.lastIndex) {
            delay(SIM_TURN_MS)
            turnIndex++
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title = "推演沙盘", onBack = onBack)
        Spacer(Modifier.height(12.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Tokens.SPACE_PAGE.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SimChip("垓下之战", campaignId == "gaixia") { campaignId = "gaixia" }
            SimChip("长平之战", campaignId == "changping") { campaignId = "changping" }
        }
        Spacer(Modifier.height(10.dp))

        val pair = loaded.getOrNull()
        if (pair == null) {
            Box(Modifier.weight(1f).padding(horizontal = Tokens.SPACE_PAGE.dp)) {
                CenterHint("战役数据缺失 · 已兜底（GL-039 不崩）")
            }
        } else {
            val (spec, grid) = pair
            val r = result

            // 入场各阶段进度（0..1）。
            val intro = (elapsed / SIM_INTRO_MS).coerceIn(0f, 1f)
            val gridAlpha = phase(intro, 0f, 0.4f)
            val raise = easeInOut(phase(intro, 0.4f, 0.8f))
            val mist = phase(intro, 0.8f, 1000f / SIM_INTRO_MS)
            val land = phase(intro, 1000f / SIM_INTRO_MS, 1.0f)

            // 当前棋子：回放取对应回合快照；未推演取 spec 初始站位。
            val snapshot: List<TokenState> = if (r != null && turns.isNotEmpty()) {
                val log = turns.getOrElse(turnIndex) { turns.last() }
                log.armies.filter { it.alive }
                    .map { TokenState(it.x, it.y, it.side, it.type, null) }
            } else {
                spec.armies.map { TokenState(it.posX, it.posY, it.side, it.type, it.color) }
            }

            InkPanel(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Tokens.SPACE_PAGE.dp)
                    .height(280.dp),
            ) {
                Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                    val proj = TerrainProjection(size.width, size.height, grid.size, raise)
                    drawSimTerrain(proj, grid, gridAlpha, mist)
                    val radius = maxOf(4.5f, size.width / grid.size * 0.28f)
                    for (a in snapshot) {
                        val elev = grid.h(a.x, a.y).coerceAtLeast(0)
                        val p = proj.project(a.x.toFloat(), a.y.toFloat(), elev.toFloat())
                        drawArmyToken(p, armyColor(a.side, a.specColor), a.type == "elite", land, land, radius)
                    }
                }
            }

            // 推演控件行：朱砂主按钮 + 右侧战局文案。
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Tokens.SPACE_PAGE.dp)
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shape = RoundedCornerShape(Tokens.RADIUS_CHIP.dp)
                Box(
                    Modifier
                        .clip(shape)
                        .background(Tokens.TextAccent)
                        .inkButton(
                            onTap = {
                                result = runCatching { SimEngine(spec, grid).autoRun() }.getOrNull()
                            },
                            shape,
                        )
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    InkText("开始推演", color = Tokens.BgPage, sizeSp = 14f, weight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(12.dp))
                if (r != null) {
                    InkText(
                        r.verdict,
                        color = Tokens.TextAccent,
                        sizeSp = 13f,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    InkText(
                        "${spec.era} · ${spec.armies.size} 军",
                        color = Tokens.TextTertiary,
                        sizeSp = 12f,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            val replayDone = r != null && turns.isNotEmpty() && turnIndex >= turns.lastIndex
            if (replayDone) {
                InkPanel(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Tokens.SPACE_PAGE.dp)
                        .padding(top = 10.dp),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SealBadge("捷报")
                        Spacer(Modifier.width(10.dp))
                        InkText(
                            r.verdict,
                            color = Tokens.TextAccent,
                            sizeSp = 14f,
                            weight = FontWeight.SemiBold,
                            lineHeightSp = 20f,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 回合军情卷：可滚动，每回合一印一卡。
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Tokens.SPACE_PAGE.dp)
                    .padding(top = 10.dp),
            ) {
                if (r == null) {
                    // 纵向滚动的 Column 里高度无界，fillMaxSize 撑不开：给固定高度让兜底提示居中。
                    Box(Modifier.fillMaxWidth().height(170.dp)) {
                        CenterHint("点「开始推演」：引擎自动跑完每一回合")
                    }
                } else {
                    r.turns.forEachIndexed { i, t ->
                        TurnCard(t, active = i == turnIndex)
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** 地图棋子的轻量快照（初始站位与回合快照共用一个形状，避免直接暴露引擎可变状态）。 */
private data class TokenState(
    val x: Int,
    val y: Int,
    val side: String,
    val type: String,
    val specColor: String?,
)

@Composable
private fun SimChip(label: String, selected: Boolean, onTap: () -> Unit) {
    val shape = RoundedCornerShape(Tokens.RADIUS_CHIP.dp)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) Tokens.TextPrimary else Tokens.BgSurface)
            .border(1.dp, Tokens.ColorDivider, shape)
            .inkButton(onTap, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        InkText(label, color = if (selected) Tokens.BgPage else Tokens.TextSecondary, sizeSp = 12.5f)
    }
}

@Composable
private fun TurnCard(t: SimEngine.TurnLog, active: Boolean) {
    InkPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SealBadge("第 ${t.turn} 回")
                Spacer(Modifier.width(10.dp))
                InkText("${t.entries.size} 条军情", color = Tokens.TextTertiary, sizeSp = 11f)
                if (active) {
                    Spacer(Modifier.weight(1f))
                    InkText("推演中", color = Tokens.TextAccent, sizeSp = 11f)
                }
            }
            Spacer(Modifier.height(8.dp))
            t.entries.forEach { e ->
                InkText("· $e", color = Tokens.TextPrimary, sizeSp = 12.5f, lineHeightSp = 18f)
            }
        }
    }
}
