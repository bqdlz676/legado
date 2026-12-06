package io.legado.app.core.graph.settle.force

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 成对弹簧引力结果（作用在节点 a 上的分量，不可变）。
 * @param dx 引力向量 x 分量；[magnitude] 为 0 时向量必为零向量。
 * @param dy 引力向量 y 分量。
 * @param magnitude 弹簧拉力标量；拉伸为正（拉向 b），压缩为负（推开 b）。
 * @param stretched 是否处于拉伸态（距离 > 静止长度）；压缩态用于上层判稳。
 */
data class AttractionForce(
    val dx: Float,
    val dy: Float,
    val magnitude: Float,
    val stretched: Boolean,
)

/**
 * 弹簧式引力（Hooke 型，纯函数内核）。
 *
 * 为什么归纯计算：引力只由两节点坐标、静止长度、弹簧系数推得；不引随机、不读系统钟，
 * 调用方把 `nowMs: Long` 作为入参带入轨迹回执，本包内部不获取时间。
 */
object SpringAttraction {

    /** 同点兜底方向角：与斥力包同一黄金角近似，保证两套力的退化方向口径一致。 */
    private const val GOLDEN_ANGLE = 2.399963229f

    /** 默认静止长度：两节点目标间距；调用方可按布局密度覆盖。 */
    internal const val DEFAULT_REST_LENGTH = 64f

    /**
     * 计算节点 a 受到 b 的弹簧力。
     *
     * 边界口径：
     * - 任一坐标为 NaN → 零引力；
     * - 静止长度 [restLength] < 0 回落默认值；弹簧系数 [springK] <= 0 → 零引力；
     * - d > restLength：拉伸，a 被拉向 b；d < restLength：压缩，弹簧反推 a 离开 b；
     * - 两节点同点（方向不可辨）→ 按 a 下标黄金角取方向，压缩/拉伸标量仍按下标确定性结算；
     * - 力不随距离平方衰减，只按形变量线性折算，避免近距离过拉。
     */
    fun pair(a: ForceNode, b: ForceNode, restLength: Float = DEFAULT_REST_LENGTH, springK: Float): AttractionForce {
        if (a.x.isNaN() || a.y.isNaN() || b.x.isNaN() || b.y.isNaN()) return AttractionForce(0f, 0f, 0f, false)
        if (springK <= 0f) return AttractionForce(0f, 0f, 0f, false)
        val safeRest = if (restLength < 0f || restLength.isNaN()) DEFAULT_REST_LENGTH else restLength

        val dx = b.x - a.x
        val dy = b.y - a.y
        val d = hypot(dx, dy)
        val stretch = d - safeRest
        val magnitude = springK * stretch
        val stretched = stretch > 0f

        val dirX: Float
        val dirY: Float
        if (d == 0f) {
            // 同点兜底：方向由下标黄金角决定，避免除零，且结果确定可复现。
            val angle = ((a.index % 360) + 360) % 360 * GOLDEN_ANGLE
            dirX = cos(angle)
            dirY = sin(angle)
        } else {
            dirX = dx / d
            dirY = dy / d
        }
        // 标量已带符号：拉伸为正，向量朝 b；压缩为负，向量自然背向 b，不再二次翻号。
        return AttractionForce(dirX * magnitude, dirY * magnitude, magnitude, stretched)
    }
}
