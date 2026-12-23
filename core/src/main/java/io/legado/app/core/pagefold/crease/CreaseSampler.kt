package io.legado.app.core.pagefold.crease

/**
 * 折痕采样回执。
 *
 * @property points 均分采样点序列；非法入参时为空表
 * @property valid 端点与段数是否成立；false 时 [points] 不可用于成形
 * @property segments 收口后实际段数；非法入参记 0
 */
data class CreaseSampleResult(
    val points: List<CreasePoint>,
    val valid: Boolean,
    val segments: Int,
)

/**
 * 折痕控制点采样：两端点之间按段数均分，逐点线性插值。
 *
 * 〔为什么需要本件〕书页折叠的折痕是一条空间折线，渲染前需要一串等参数位的控制点；
 * 采样口径收口在本件，求解层与边界层只消费点序列，不各自插值。
 *
 * 〔规则〕
 * - 端点任一非有限：[valid]=false，返回空表（脏点不进折痕链）。
 * - 段数 <1：[valid]=false，返回空表（零段或负段无法构成折线，不退化出单点）。
 * - 合法入参产出 segments+1 个点，t=i/segments，首尾分别落在两端点上。
 *
 * 〔纯度承诺〕纯函数：同输入两次采样回执一致；无 IO、无 clock、无随机。
 */
object CreaseSampler {

    /**
     * 沿 A→B 均分采样。
     *
     * @param ax 起点 x
     * @param ay 起点 y
     * @param bx 终点 x
     * @param by 终点 y
     * @param segments 折痕段数，≥1 方合法
     */
    fun sample(
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
        segments: Int,
    ): CreaseSampleResult {
        // 先判脏点：非有限值不参与插值比较，避免 NaN 把整列点拖脏。
        val endpointsFinite = ax.isFinite() && ay.isFinite() && bx.isFinite() && by.isFinite()
        if (!endpointsFinite || segments < 1) {
            return CreaseSampleResult(points = emptyList(), valid = false, segments = 0)
        }
        val points = ArrayList<CreasePoint>(segments + 1)
        for (i in 0..segments) {
            val t = i.toDouble() / segments.toDouble()
            // 线性插值：x/y 同公式，参数位 t 单独记录供贝塞尔与边界层回查。
            val x = ax + (bx - ax) * t
            val y = ay + (by - ay) * t
            points.add(CreasePoint(x = x, y = y, t = t))
        }
        return CreaseSampleResult(points = points, valid = true, segments = segments)
    }
}
