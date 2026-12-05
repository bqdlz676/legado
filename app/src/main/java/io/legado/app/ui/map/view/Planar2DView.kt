package io.legado.app.ui.map.view

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.LatLng2
import io.legado.app.ui.map.host.Marker
import io.legado.app.ui.map.host.PLANAR_EMPTY_HINT
import io.legado.app.ui.map.host.PLANAR_FAILED_BADGE
import io.legado.app.ui.map.host.PlanarPhase
import io.legado.app.ui.map.host.PlanarState

/**
 * FU-231 2D 地图视图视觉层（乙-2 地图壳，挂载 D17；规格 §FU-231）。
 *
 * 三态落点：
 *  - 无数据（地名空）→ 绢帛空图 + 提示；
 *  - 加载 → 骨架瓦片；
 *  - 失败 → 保留上一帧 + 失败角标；就绪帧回写中心 / 缩放 / marker。
 *
 * Host 侧 [PlanarState] / [PlanarPhase] 只读引用；失败帧由 Store 保留上一帧，渲染层只读快照。
 */

/** FU-231 2D 视图视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object Planar2DVisualPlan {

    /** 骨架瓦片网格：行数。 */
    const val TILE_ROWS: Int = 3

    /** 骨架瓦片网格：列数。 */
    const val TILE_COLS: Int = 3

    /** 渲染落点槽位。 */
    sealed interface PlanarSlot {
        /** 无数据：绢帛空图 + 提示文案。 */
        data class EmptySilk(val hint: String) : PlanarSlot

        /** 加载：骨架瓦片网格。 */
        data object LoadingTiles : PlanarSlot

        /** 就绪：回写中心 / 缩放 / marker 集合。 */
        data class ReadyFrame(
            val center: LatLng2,
            val zoom: Float,
            val markers: List<Marker>,
        ) : PlanarSlot

        /** 失败：保留上一帧（可能为 null），叠加失败角标与原因。 */
        data class FailedFrame(
            val lastGood: PlanarState?,
            val badge: String,
            val reason: String?,
        ) : PlanarSlot
    }

    /** 由阶段与快照推导渲染槽位。 */
    fun resolveSlot(
        phase: PlanarPhase,
        state: PlanarState,
        lastGood: PlanarState?,
        reason: String?,
    ): PlanarSlot = when (phase) {
        PlanarPhase.EMPTY -> PlanarSlot.EmptySilk(PLANAR_EMPTY_HINT)
        PlanarPhase.LOADING -> PlanarSlot.LoadingTiles
        PlanarPhase.READY -> PlanarSlot.ReadyFrame(state.center, state.zoom, state.markers)
        PlanarPhase.FAILED -> PlanarSlot.FailedFrame(lastGood, PLANAR_FAILED_BADGE, reason)
    }

    /** 标记点视图行（不可变，供渲染层逐行落字）。 */
    data class MarkerRow(
        val id: String,
        val title: String,
        val lat: Double,
        val lon: Double,
    )

    /** marker 集合 → 视图行映射；顺序保持。 */
    fun markerRows(markers: List<Marker>): List<MarkerRow> =
        markers.map { MarkerRow(it.id, it.title, it.at.lat, it.at.lon) }

    /** 中心坐标标签。 */
    fun centerLabel(center: LatLng2): String = "纬 ${center.lat}, 经 ${center.lon}"

    /** 缩放级别标签（一位小数）。 */
    fun zoomLabel(zoom: Float): String = "缩放 ${"%.1f".format(zoom)}"
}

/**
 * FU-231 2D 地图 Composable。
 *
 * @param phase host 侧当前阶段。
 * @param state 当前帧快照（失败态为上一帧）。
 * @param lastGood 最近一次就绪帧；从未成功为 null。
 * @param reason 失败原因；非失败态为 null。
 */
@Composable
fun Planar2DView(
    phase: PlanarPhase,
    state: PlanarState,
    lastGood: PlanarState?,
    reason: String? = null,
    modifier: Modifier = Modifier,
) {
    val slot = Planar2DVisualPlan.resolveSlot(phase, state, lastGood, reason)
    Column(modifier = modifier.fillMaxSize()) {
        when (slot) {
            is Planar2DVisualPlan.PlanarSlot.EmptySilk ->
                BasicText(slot.hint)
            Planar2DVisualPlan.PlanarSlot.LoadingTiles ->
                Column(modifier = Modifier.padding(8.dp)) {
                    repeat(Planar2DVisualPlan.TILE_ROWS) {
                        Row {
                            repeat(Planar2DVisualPlan.TILE_COLS) {
                                Box(modifier = Modifier.size(24.dp).padding(2.dp))
                            }
                        }
                    }
                }
            is Planar2DVisualPlan.PlanarSlot.ReadyFrame -> {
                BasicText(Planar2DVisualPlan.centerLabel(slot.center))
                BasicText(Planar2DVisualPlan.zoomLabel(slot.zoom))
                Planar2DVisualPlan.markerRows(slot.markers).forEach { row ->
                    BasicText("${row.title}（${row.id}）")
                }
            }
            is Planar2DVisualPlan.PlanarSlot.FailedFrame -> {
                BasicText(slot.badge)
                slot.reason?.let { BasicText(it) }
                slot.lastGood?.let { good ->
                    BasicText(Planar2DVisualPlan.centerLabel(good.center))
                }
            }
        }
    }
}
