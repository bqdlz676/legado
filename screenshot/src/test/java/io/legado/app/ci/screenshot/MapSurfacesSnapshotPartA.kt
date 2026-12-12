package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.inkslate.InkLayer
import io.legado.app.ui.components.inkslate.InkSlateBottomBar
import io.legado.app.ui.components.inkslate.InkSlateCanvas
import io.legado.app.ui.components.inkslate.InkSlateState
import io.legado.app.ui.components.inkslate.InkSlateTopBar
import io.legado.app.ui.components.inkslate.InkTool
import io.legado.app.ui.components.inkslate.contract.InkDerivedColors
import io.legado.app.ui.components.inkslate.contract.InkPalette
import io.legado.app.ui.components.inkslate.Stroke
import io.legado.app.ui.components.inkslate.StrokePoint
import io.legado.app.ui.main.chrono.ChronoRow
import io.legado.app.ui.main.chrono.ChronoScreen
import io.legado.app.ui.main.chrono.ChronoViewState
import io.legado.app.ui.map.crossing.engine.CampaignController
import io.legado.app.ui.map.crossing.shell.CrossingCampaignShell
import io.legado.app.ui.map.globe.host.GlobeScreenHost
import io.legado.app.ui.tool.party.PartyChishuiRoster
import io.legado.app.ui.tool.party.PartyTopicCard
import io.legado.app.ui.tool.party.PartyTopicCategory
import io.legado.app.ui.tool.party.PartyTopicModel
import org.junit.Rule
import org.junit.Test

/**
 * 军图六类界面补帧（本批 A 组）：地表 / 图层图例 / 纪年 / 地球仪宿主 / 专题 / 画板。
 *
 * 口径同 [MapSandboxSnapshotPartA]：只灌真实控制器 / 种子模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；帧内地理要素全部来自内置种子战役 / 内置名册，不画假图。
 * 3D 地形 mesh（SandboxTerrainMesh / SandboxTerrainPass）本批一字节未动，本文件不引用其装配链。
 *
 * 覆盖与现状判定：
 * 1. 地表 —— CrossingCampaignShell（明绢程序化底纹 + 地形栅格 + 墨线山脊 + 石青水系）。
 * 2. 图层图例 —— GlobeScreenHost（六类图层位 + 势力色点图例，图例随宿主面板同框可见）。
 * 3. 纪年 —— ChronoScreen（干支 / 年份标签 / 诸侯对照行，种子世系行入帧）。
 * 4. 地球仪宿主 —— GlobeScreenHost（球面舆图装配宿主，顶栏 + 球壳 + 图例面板）。
 * 5. 专题 —— PartyTopicCard（D19 党史专题四渡赤水节点卡，内置名册节点）。
 * 6. 画板 —— InkSlateTopBar + InkSlateCanvas + InkSlateBottomBar（七工具位 / 六色底栏 / 种子笔迹）。
 */
class MapSurfacesSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 1. 地表：明绢底 + 墨线山脊 + 石青水系，渡口 / 城池 / 路线落在内置种子战役上。 */
    @Test
    fun `地表绢帛 山脊墨线与石青水系`() {
        paparazzi.snapshot {
            CrossingCampaignShell(controller = CampaignController.demo())
        }
    }

    /** 2. 图层图例：六类图层位（水系 / 城池 / 路线 / 营寨 / 星象 / 等高线）+ 己方 / 敌方 / 盟友 / 中立势力色点。 */
    @Test
    fun `图层图例 六类图层与势力色点`() {
        paparazzi.snapshot {
            GlobeScreenHost()
        }
    }

    /** 3. 纪年：年干支 + 年份标签 + 诸侯在位对照行（前 770–前 476 周平王 / 郑庄公种子行）。 */
    @Test
    fun `纪年时间轴 干支诸侯对照行`() {
        val state = ChronoViewState(
            year = -722,
            yearLabel = "周平王四十九年 · 春秋始",
            ganzhi = "辛酉",
            agoText = "距今约 2748 年",
            dayGanzhi = "辛酉",
            rows = listOf(
                ChronoRow(
                    state = "周",
                    title = "平王",
                    nth = 49,
                    nthText = "四十九",
                    start = -770,
                    end = -476,
                ),
                ChronoRow(
                    state = "郑",
                    title = "庄公",
                    nth = 22,
                    nthText = "二十二",
                    start = -743,
                    end = -701,
                ),
            ),
            rowsMissing = false,
        )
        paparazzi.snapshot {
            ChronoScreen(state = state, onShiftYear = {})
        }
    }

    /** 4. 地球仪宿主：球面舆图装配宿主——顶栏 + 球壳 + 星象层 + 图例面板同框。 */
    @Test
    fun `地球仪宿主 球面舆图装配`() {
        paparazzi.snapshot {
            GlobeScreenHost()
        }
    }

    /** 5. 专题：D19 党史专题四渡赤水节点卡，内置名册节点（一渡…四渡）与时间线示意行。 */
    @Test
    fun `专题党史 四渡赤水节点卡`() {
        val model = PartyTopicModel.resolve(
            category = PartyTopicCategory.CHISHUI_COUNTERFACTUAL,
            nodes = PartyChishuiRoster.nodes(),
            license = null,
        )
        paparazzi.snapshot {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(ComponentTokens.bgPage),
            ) {
                PartyTopicCard(model = model)
            }
        }
    }

    /** 6. 画板：七工具位顶栏 + 六色线宽底栏 + 种子笔迹（朱砂画笔一条、暖金箭头一条）。 */
    @Test
    fun `画板 InkSlate 工具位六色底栏与笔迹`() {
        val vermilion = InkDerivedColors.resolvedColor(InkPalette.VERMILION)
        val gold = InkDerivedColors.resolvedColor(InkPalette.WARM_GOLD)
        val state = InkSlateState(
            strokes = listOf(
                Stroke(
                    id = 1L,
                    tool = InkTool.BRUSH,
                    layer = InkLayer.INK,
                    color = vermilion,
                    width = 4f,
                    points = listOf(
                        StrokePoint(40f, 120f, 0.8f),
                        StrokePoint(160f, 90f, 0.85f),
                        StrokePoint(280f, 140f, 0.8f),
                        StrokePoint(360f, 110f, 0.75f),
                    ),
                ),
                Stroke(
                    id = 2L,
                    tool = InkTool.ARROW,
                    layer = InkLayer.INK,
                    color = gold,
                    width = 3f,
                    points = listOf(
                        StrokePoint(80f, 260f, 0.9f),
                        StrokePoint(300f, 220f, 0.9f),
                    ),
                ),
            ),
            tool = InkTool.BRUSH,
            color = vermilion,
            width = 4f,
        )
        paparazzi.snapshot {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(ComponentTokens.bgPage),
            ) {
                Column(Modifier.fillMaxSize()) {
                    InkSlateTopBar(tool = state.tool, onTool = {})
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        InkSlateCanvas(state = state, onState = {})
                    }
                    InkSlateBottomBar(
                        color = state.color,
                        width = state.width,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        hasSelection = state.selectedId != null,
                        baseAvailable = state.baseAvailable,
                        baseVisible = state.baseVisible,
                        onColor = {},
                        onWidth = {},
                        onUndo = {},
                        onRedo = {},
                        onDeleteSelected = {},
                        onToggleBase = {},
                        onExport = {},
                    )
                }
            }
        }
    }
}
