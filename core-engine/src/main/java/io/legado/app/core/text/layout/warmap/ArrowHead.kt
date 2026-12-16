package io.legado.app.core.text.layout.warmap

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 箭头两翼结果。
 *
 * @property wings 两翼尖点（左、右）；判 invalid 时为空表。
 * @property valid 末段方向可用，两翼已出。
 * @property invalid 点列不足或末段过短，无法定向。
 * @property clamped 翼长无效，已钳回默认值。
 */
data class ArrowResult(
    val wings: List<WarPoint>,
    val valid: Boolean,
    val invalid: Boolean,
    val clamped: Boolean,
)

/**
 * 箭头两翼：由曲线末段方向反向张开两翼。
 *
 * 〔方向口径〕末段单位向量 d 指向终点；翼根在终点，翼向量取 -d 向两侧各转
 * [spreadDeg]，翼长 [lengthPx]。两翼关于 d 所在直线镜像，法向偏移等长反向。
 * 〔失效口径〕末段长度小于 [MIN_SEGMENT_LEN] 视为方向不可靠，判 invalid 返回空；
 * 翼长 ≤0 钳到默认值并标 clamped。
 */
object ArrowHead {

    /** 翼长无效时的默认翼长（px）。 */
    const val DEFAULT_LENGTH_PX: Double = 12.0

    /** 两翼相对前进方向的默认张角（度）。 */
    const val DEFAULT_SPREAD_DEG: Double = 30.0

    /** 末段短于该长度时方向判不可靠。 */
    private const val MIN_SEGMENT_LEN: Double = 1e-3

    /**
     * 由点列末段出两翼尖点。
     *
     * @param points 曲线采样点列，至少两段。
     * @param lengthPx 翼长；≤0 钳到 [DEFAULT_LENGTH_PX] 并标 [ArrowResult.clamped]。
     * @param spreadDeg 单侧张角（度），相对末段反方向张开。
     */
    fun head(
        points: List<WarPoint>,
        lengthPx: Double,
        spreadDeg: Double = DEFAULT_SPREAD_DEG,
    ): ArrowResult {
        if (points.size < 2) {
            return ArrowResult(emptyList(), valid = false, invalid = true, clamped = false)
        }
        val a = points[points.size - 2]
        val b = points.last()
        val segLen = hypot(b.x - a.x, b.y - a.y)
        if (segLen < MIN_SEGMENT_LEN) {
            return ArrowResult(emptyList(), valid = false, invalid = true, clamped = false)
        }

        val clamped = lengthPx <= 0.0
        val len = if (clamped) DEFAULT_LENGTH_PX else lengthPx
        val dx = (b.x - a.x) / segLen
        val dy = (b.y - a.y) / segLen
        // 反方向：翼从终点向后掠出。
        val rx = -dx
        val ry = -dy
        val half = spreadDeg * PI / 180.0

        val left = WarPoint(
            b.x + (rx * cos(half) - ry * sin(half)) * len,
            b.y + (rx * sin(half) + ry * cos(half)) * len,
        )
        val right = WarPoint(
            b.x + (rx * cos(-half) - ry * sin(-half)) * len,
            b.y + (rx * sin(-half) + ry * cos(-half)) * len,
        )
        return ArrowResult(listOf(left, right), valid = true, invalid = false, clamped = clamped)
    }
}
