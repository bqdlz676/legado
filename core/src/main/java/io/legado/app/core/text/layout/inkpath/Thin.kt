package io.legado.app.core.text.layout.inkpath

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.isFinite
import kotlin.math.sin

/**
 * 距离抽稀 + 共线剔除结果（纯数据，不可变）。
 *
 * @property points 抽稀后保留的锚点列；首末点必在列内。
 * @property invalid 最小距离阈值非法（非有限或 ≤0）、回落默认值的次数。
 * @property collinear 被共线判定剔除的中间点数。
 * @property degenerate 抽稀后不足两点、回退为原列前两点的标记。
 */
data class ThinOut(
    val points: List<CleanSample>,
    val invalid: Int,
    val collinear: Int,
    val degenerate: Boolean,
)

/**
 * 笔迹抽稀内核（纯 JVM，零平台依赖）。
 *
 * 〔干什么〕原始采样在平直段会重复落点：一条 3cm 横线能采两百个点，不抽稀后续拟合与
 * 笔宽要在冗余点上做数倍无用功。本件两道闸：先按最小距离保留拐点，再把三点共线的中间
 * 点剔掉；首末点永不丢——丢了笔画端点会漂，起收笔位置对不上触点序列。
 *
 * 〔与几何判据的分工〕距离闸只看相邻保留点的直线距离；共线闸看相邻三点的转向角：
 * 入射与出射方向夹角接近 0（三点内部夹角接近 180°）即视为同一直线上的冗余点。容差可
 * 注入，默认取一个小角度，避免轻微手抖被当成折点保留。
 *
 * 〔边界口径〕阈值非法不整批拒收，回落默认 1px 并标 [invalid]；抽稀后不足两点属于
 * 防御性退化，回退原列前两点并标 [degenerate]，不返回空列让上层崩。
 */
object Thin {

    /** 默认最小保留距离（px）：相邻保留点间距小于此值即视为冗余。 */
    const val DEFAULT_MIN_DIST_PX: Float = 1f

    /** 默认共线转向角容差（弧度）：转向角小于此值判共线；约 2.9°。 */
    const val DEFAULT_COLLINEAR_TOL_RAD: Float = 0.05f

    /**
     * 入口：距离抽稀 → 共线剔除 → 退化兜底。
     *
     * @param points 清洗后触点列。
     * @param minDistPx 最小保留距离；非有限或 ≤0 时回落 [DEFAULT_MIN_DIST_PX] 并标 invalid。
     * @param collinearTolRad 共线转向角容差（弧度）；非有限或 <0 时回落默认值。
     */
    fun thin(
        points: List<CleanSample>,
        minDistPx: Float = DEFAULT_MIN_DIST_PX,
        collinearTolRad: Float = DEFAULT_COLLINEAR_TOL_RAD,
    ): ThinOut {
        var invalid = 0
        var dist = minDistPx
        if (!dist.isFinite() || dist <= 0f) {
            invalid += 1
            dist = DEFAULT_MIN_DIST_PX
        }
        var tol = collinearTolRad
        if (!tol.isFinite() || tol < 0f) {
            tol = DEFAULT_COLLINEAR_TOL_RAD
        }
        // 不足两点：折线无从构成，直接按退化兜底（原列即前两点或空列）。
        if (points.size < 2) {
            return ThinOut(points = points, invalid = invalid, collinear = 0, degenerate = true)
        }
        // 第一道：距离闸。首点必留；后续点距上一保留点不足阈值则跳过。
        val byDistance = mutableListOf<CleanSample>()
        for (point in points) {
            if (byDistance.isEmpty()) {
                byDistance += point
                continue
            }
            val last = byDistance.last()
            if (hypot(point.x - last.x, point.y - last.y) >= dist) {
                byDistance += point
            }
        }
        // 第二道：共线闸。首末点受保护，只剔中间点；剔除后原位重判新三点，避免漏掉连续共线段。
        var collinear = 0
        val kept = byDistance.toMutableList()
        if (kept.size >= 3) {
            var index = 1
            while (index < kept.size - 1) {
                val a = kept[index - 1]
                val b = kept[index]
                val c = kept[index + 1]
                if (isCollinear(a, b, c, tol)) {
                    kept.removeAt(index)
                    collinear += 1
                } else {
                    index += 1
                }
            }
        }
        // 退化兜底：抽稀后不足两点，回原列前两点，端点位置不丢。
        if (kept.size < 2) {
            return ThinOut(points = points.take(2), invalid = invalid, collinear = collinear, degenerate = true)
        }
        return ThinOut(points = kept, invalid = invalid, collinear = collinear, degenerate = false)
    }

    /**
     * 三点共线判定：入射方向 a→b 与出射方向 b→c 近乎同向平行。
     *
     * 〔为什么不用角度反余弦〕正弦（叉积 / 模长积）已经够判平行，省掉反余弦；再要求点积
     * 为正，排除「原路折返」被误判成共线。重合段（任一向量为零向量）不判共线，避免把
     * 叠点误删成空段。
     */
    private fun isCollinear(a: CleanSample, b: CleanSample, c: CleanSample, tolRad: Float): Boolean {
        val d1x = b.x - a.x
        val d1y = b.y - a.y
        val d2x = c.x - b.x
        val d2y = c.y - b.y
        val len1 = hypot(d1x, d1y)
        val len2 = hypot(d2x, d2y)
        if (len1 == 0f || len2 == 0f) {
            return false
        }
        val cross = d1x * d2y - d1y * d2x
        val sinTurn = abs(cross) / (len1 * len2)
        val dot = d1x * d2x + d1y * d2y
        return dot >= 0f && sinTurn <= sin(tolRad)
    }
}
