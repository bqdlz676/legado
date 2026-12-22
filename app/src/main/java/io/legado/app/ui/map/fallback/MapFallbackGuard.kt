package io.legado.app.ui.map.fallback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.core.fallback.SceneMode
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.season.ClimatePreset
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlinx.coroutines.delay

/**
 * MAP-INK-01 · 兜底渲染宿主接线：把 [MapSceneFallbackBridge] 的档位决策接到真实 Compose 渲染层。
 *
 * 〔档位口径〕
 *  - [SceneMode.NORMAL_3D]：原样出球面 3D 壳；
 *  - [SceneMode.INK_2D]：换 [MapInkTwoDLayer] 2D 水墨正式档；
 *  - [SceneMode.TEXT_ONLY]：收起地图视图，只留原文可读提示卡。
 *
 * 〔探针节拍〕宿主活动期按 [FALLBACK_TICK_MS] 推 [MapSceneFallbackBridge.advanceTick]；
 * 重试档内把当前探针回告的 GL 可用性上报状态机，恢复即回 NORMAL_3D，不可用则留在兜底档。
 * 〔可用性判定〕GL / 配置可用性由 [probe] 真实探针产出，不再由宿主恒传 true；
 * 无 GL 上下文 / 信号缺失时探针保守收口，交状态机走水墨档。
 * 〔边界〕包 / 配置 / 原文 / 2D 资产任一缺件由状态机分流；本层不另造降级文案与空态。
 */
@Composable
fun MapFallbackGuard(
    textReadable: Boolean,
    ink2dAvailable: Boolean = true,
    active: Boolean = true,
    userInkChosen: Boolean = false,
    seasonPreset: ClimatePreset? = null,
    /** 气候服务侧上报：当前预设是否来自资产解析；false 视同配置缺件，只置回落标志。 */
    configAvailable: Boolean = false,
    /** 可用性探针口；生产用 [AndroidMapRenderProbe]，测试可挂固定快照桩。 */
    probe: MapRenderProbe = AndroidMapRenderProbe,
    content: @Composable () -> Unit,
) {
    val bridge = remember { MapSceneFallbackBridge() }
    // 探针快照随预设 / 配置标志重算；组合期只读，不写状态。
    val probeSnapshot = remember(probe, seasonPreset, configAvailable) {
        probe.probe(seasonPreset, configAvailable)
    }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            bridge.advanceTick()
            if (bridge.currentDecision?.shouldRetry3D == true) {
                bridge.reportProbeResult(probeSnapshot.glAvailable)
            }
            delay(FALLBACK_TICK_MS)
        }
    }

    val decision = bridge.evaluate(
        packAvailable = true,
        glAvailable = probeSnapshot.glAvailable,
        configAvailable = probeSnapshot.configAvailable,
        textReadable = textReadable,
        ink2dAvailable = ink2dAvailable,
        inkModeUserChosen = userInkChosen,
    )

    Box(Modifier.fillMaxSize()) {
        when (decision.mode) {
            SceneMode.NORMAL_3D -> content()
            SceneMode.INK_2D -> MapInkTwoDLayer(Modifier.fillMaxSize(), preset = seasonPreset)
            SceneMode.TEXT_ONLY -> MapTextOnlyFallback(
                modifier = Modifier.align(Alignment.Center),
                textAccompanies = decision.textAccompanies,
            )
        }
        decision.hint?.let { hint ->
            FallbackHintBanner(
                hint = hint,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = ComponentTokens.spaceLg),
            )
        }
    }
}

/** GL 探针节拍：与隐藏槽位 idle 轮询同一档 250ms；重试档内据此回告可用性。 */
private const val FALLBACK_TICK_MS: Long = 250L

/** 原文可读兜底卡：地图视图收起时说明留存 / 缺失状态，不挂半张残图。 */
@Composable
private fun MapTextOnlyFallback(
    modifier: Modifier = Modifier,
    textAccompanies: Boolean,
) {
    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier.padding(ComponentTokens.spaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        BasicText(
            text = "地图资源暂不可读",
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 16.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        BasicText(
            text = if (textAccompanies) "原文与注释可正常阅读，地图视图已临时收起。"
            else "原文暂缺，待资源恢复后回到完整舆图。",
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 自动 GL 降级提示条：只落状态机给的文案，不自行编造降级原因。 */
@Composable
private fun FallbackHintBanner(hint: String, modifier: Modifier = Modifier) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = modifier
            .background(Color(palette.paperRaised).copy(alpha = 0.92f))
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        BasicText(
            text = hint,
            style = TextStyle(
                color = Color(palette.warn),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
