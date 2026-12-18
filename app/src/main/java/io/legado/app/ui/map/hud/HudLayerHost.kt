package io.legado.app.ui.map.hud

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.legado.app.ui.components.ComponentTokens

/**
 * HUD 独立叠加宿主（MAP-HUD-01 分层断言）。
 *
 * 〔分层断言〕本宿主只组合比例尺 / 缩放条 / 罗盘 / 图例四件既有 HUD 子件，不读 3D 场景帧
 * 状态、不持渲染句柄；关闭 3D 层时四件仍可按入参独立显示，HUD 层不参与 3D 帧预算。
 *
 * 〔故障隔离〕显隐裁决收口在 [HudLayerState]：整层 kill switch 关闭后不挂载任何节点、不占
 * 布局；子件失败按槽位隐藏，不牵连其余子件与地图。Compose 组合期异常无法在调用点 try/catch
 * 截获，故隔离口径由状态裁决在装配前完成，子件入参均为外部算好的纯快照。
 *
 * 〔布局避让〕整体让开系统栏安全区与边缘 24dp 手势防误触带；罗盘 / 图例不贴边缘热区。
 *
 * 〔挂载交接〕本宿主暂未挂进 [io.legado.app.ui.map.MapShellActivity]；挂载点与签名见交付
 * 报告「跨域 / 挂载交接」小节，由 MAP-ENTER-01 线在沙盘层挂接，本批不改壳层文件。
 */
@Composable
internal fun HudLayerHost(
    scaleView: ScaleBarMeasure.ScaleBarView,
    zoom: Int,
    bearingDeg: Double,
    legendSources: List<FactionSource>,
    modifier: Modifier = Modifier,
    state: HudLayerState = remember { HudLayerState() },
    reduceMotion: Boolean = false,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomTo: (Int) -> Unit,
) {
    // 整层 kill switch：关闭即不挂载，容器不占位、地图照常显示。
    if (!state.layerVisible()) return

    // 图例条目在宿主层一次性安全构建；构建失败回落空表，LegendHud 按空态隐藏。
    val legendEntries = remember(legendSources) { LegendModel.buildSafe(legendSources) }
    var legendExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .safeDrawingPadding()
            .padding(ComponentTokens.space2Xl),
    ) {
        // 罗盘：右上，避开顶栏与边缘手势带。
        CompassHud(
            bearingDeg = bearingDeg,
            visible = state.slotVisible(HudLayerSlot.COMPASS),
            modifier = Modifier.align(Alignment.TopEnd),
        )

        // 图例：左上，与罗盘对角分列。
        LegendHud(
            entries = legendEntries,
            expanded = legendExpanded,
            visible = state.slotVisible(HudLayerSlot.LEGEND),
            onToggle = { legendExpanded = LegendModel.toggle(legendExpanded) },
            modifier = Modifier.align(Alignment.TopStart),
        )

        // 比例尺：左下。
        ScaleBarHud(
            view = scaleView,
            visible = state.slotVisible(HudLayerSlot.SCALE_BAR),
            modifier = Modifier.align(Alignment.BottomStart),
        )

        // 缩放条：右下。
        ZoomBarHud(
            zoom = zoom,
            visible = state.slotVisible(HudLayerSlot.ZOOM_BAR),
            reduceMotion = reduceMotion,
            onZoomIn = onZoomIn,
            onZoomOut = onZoomOut,
            onZoomTo = onZoomTo,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}
