package io.legado.app.ui.map.view.astro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.SkyPhase
import io.legado.app.ui.map.host.SkyState

/**
 * FU-234 天球星空视觉层（乙-3 天球与历法盘，挂载 D17；规格 §FU-234）。
 *
 * 三态落点（规格 §FU-234）：
 *  - 星表未装载（EMPTY）→ 等距网格 + 提示；
 *  - 装载中（LOADING）→ 稀疏取 1/8 星；
 *  - 失败（FAILED）→ 网格 + 原因；就绪（READY）回写赤经 / 赤纬 / 视场 / 可见星数。
 *
 * Host 侧 [SkyState] / [SkyPhase] 只读引用；渲染层只消费不可变快照，不持 View、
 * 不 startActivity、不读系统时钟，星表数据由 host 装载后回填。
 */

/** 单颗可见星槽位（纯几何占位；星等 / 星名由后续星表层回填）。 */
data class SkyStarSlot(
    val index: Int,
    val ra: Float,
    val dec: Float,
)

/** 天球星空视觉帧：由 [SkyState] 纯算拆出渲染清单，Composable 只消费本帧。 */
data class SkyViewVisualFrame(
    val phase: SkyPhase,
    val showGrid: Boolean,
    val gridRows: Int,
    val gridCols: Int,
    val slots: List<SkyStarSlot>,
    val visibleStars: Int,
    val showMessage: Boolean,
    val message: String?,
    val ra: Float,
    val dec: Float,
    val fov: Float,
)

/** FU-234 天球星空视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object SkyViewVisualPlan {

    /** 装载中稀疏取星除数：1/8。 */
    const val SPARSE_DIVISOR: Int = 8

    /** 等距网格最小行列数（禁空白兜底）。 */
    const val GRID_MIN: Int = 3

    /** 等距网格最大行列数。 */
    const val GRID_MAX: Int = 12

    /** 由 host 快照推导视觉帧。 */
    fun build(state: SkyState): SkyViewVisualFrame {
        val grid = gridCount(state.fov)
        return when (state.phase) {
            SkyPhase.READY -> SkyViewVisualFrame(
                phase = state.phase,
                showGrid = false,
                gridRows = 0,
                gridCols = 0,
                slots = slotsFor(state.visibleStars),
                visibleStars = state.visibleStars,
                showMessage = false,
                message = null,
                ra = state.ra,
                dec = state.dec,
                fov = state.fov,
            )
            SkyPhase.LOADING -> SkyViewVisualFrame(
                phase = state.phase,
                showGrid = true,
                gridRows = grid,
                gridCols = grid,
                slots = slotsFor(sparseQuota(state.visibleStars)),
                visibleStars = state.visibleStars,
                showMessage = true,
                message = state.message,
                ra = state.ra,
                dec = state.dec,
                fov = state.fov,
            )
            SkyPhase.EMPTY -> SkyViewVisualFrame(
                phase = state.phase,
                showGrid = true,
                gridRows = grid,
                gridCols = grid,
                slots = emptyList(),
                visibleStars = 0,
                showMessage = true,
                message = state.message,
                ra = state.ra,
                dec = state.dec,
                fov = state.fov,
            )
            SkyPhase.FAILED -> SkyViewVisualFrame(
                phase = state.phase,
                showGrid = true,
                gridRows = grid,
                gridCols = grid,
                slots = emptyList(),
                visibleStars = 0,
                showMessage = true,
                message = state.message,
                ra = state.ra,
                dec = state.dec,
                fov = state.fov,
            )
        }
    }

    /** 稀疏配额：装载中按 1/8 取星；非正星数回落 0。 */
    fun sparseQuota(total: Int): Int = if (total <= 0) 0 else total / SPARSE_DIVISOR

    /** 视场角 → 等距网格行列数；钳在 [GRID_MIN, GRID_MAX]。 */
    fun gridCount(fov: Float): Int {
        val byFov = (fov / 15f).toInt()
        return byFov.coerceIn(GRID_MIN, GRID_MAX)
    }

    /** 确定性星槽排布：按序号环向铺赤经、纬向错层；同输入恒同输出。 */
    fun slotsFor(count: Int): List<SkyStarSlot> {
        if (count <= 0) return emptyList()
        return List(count) { index ->
            val ra = (index * 360f / count) % 360f
            val dec = 55f - (index % 7) * 18f
            SkyStarSlot(index = index, ra = ra, dec = dec)
        }
    }

    /** 坐标标签：赤经 / 赤纬 / 视场角一行落字。 */
    fun coordinateLabel(ra: Float, dec: Float, fov: Float): String =
        "RA ${"%.2f".format(ra)}° Dec ${"%.2f".format(dec)}° 视场 ${"%.1f".format(fov)}°"
}

/**
 * FU-234 天球星空 Composable。
 *
 * @param state host 侧不可变快照（三态 + 就绪帧）。
 * @param modifier 外层修饰符（位置 / 尺寸由宿主布局决定）。
 */
@Composable
fun SkyView(
    state: SkyState,
    modifier: Modifier = Modifier,
) {
    val frame = SkyViewVisualPlan.build(state)
    Column(modifier = modifier.padding(12.dp)) {
        BasicText(SkyViewVisualPlan.coordinateLabel(frame.ra, frame.dec, frame.fov))

        if (frame.showGrid) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                repeat(frame.gridRows) {
                    Row {
                        repeat(frame.gridCols) {
                            Box(modifier = Modifier.size(20.dp).padding(2.dp))
                        }
                    }
                }
            }
        }

        frame.slots.forEach { slot ->
            BasicText("星 #${slot.index}  RA ${"%.1f".format(slot.ra)}° Dec ${"%.1f".format(slot.dec)}°")
        }

        if (frame.showMessage) {
            frame.message?.let { BasicText(it) }
        }
    }
}
