package io.legado.app.core.pagefold.springsettle

import kotlin.math.abs

/**
 * 过冲回查回执。
 *
 * @property maxReverse 反向位移峰值（相对初始位移方向）；超上限时钳到 [reverseCap]
 * @property crossings 轨迹穿越平衡点的次数（相邻帧位移异号）
 * @property suppressed 反向峰值超上限、已在留痕层钳回
 * @property valid 初位移与峰值上限是否成立；false 时计数不可用
 */
data class OvershootReport(
    val maxReverse: Double,
    val crossings: Int,
    val suppressed: Boolean,
    val valid: Boolean,
)

/**
 * 过冲抑制回查：统计穿越次数与反向位移峰值，超上限在回执层钳回。
 *
 * 〔为什么需要本件〕欠阻尼回弹会冲过平衡点再荡回来；过冲幅度决定折面是否甩过头。
 * 本件只回查历史轨迹、不改运动本身；峰值超限时在留痕层钳回并标 [suppressed]，
 * 由上层决定是否补吸附帧。
 *
 * 〔规则〕
 * - 初位移非有限、或峰值上限非有限 / 为负：[valid]=false，计数记 0。
 * - 穿越次数：相邻两帧位移异号（乘积 <0）计一次；零位移不参与异号判定。
 * - 反向峰值：与初位移异号的样本中 |x| 的最大值；初位移为 0 时反向侧无定义，记 0。
 * - 峰值 > 上限：钳到上限并标 [suppressed]（留痕收口，不回改已发生的帧）。
 *
 * 〔纯度承诺〕纯函数；无 IO、无 clock、无随机。
 */
object SpringOvershoot {

    /**
     * 回查一段轨迹的过冲情况。
     *
     * @param initialX 初始位移，定反向侧参照方向
     * @param samples 逐帧相位序列（按时间序）
     * @param reverseCap 反向位移峰值上限，≥0
     */
    fun measure(
        initialX: Double,
        samples: List<SpringPhase>,
        reverseCap: Double,
    ): OvershootReport {
        if (!initialX.isFinite() || !reverseCap.isFinite() || reverseCap < 0.0) {
            return OvershootReport(maxReverse = 0.0, crossings = 0, suppressed = false, valid = false)
        }
        var crossings = 0
        var previous: SpringPhase? = null
        var maxReverse = 0.0
        for (sample in samples) {
            // 脏帧跳过：不参与穿越与峰值统计，避免 NaN 污染整段回查。
            if (!sample.isFinite()) {
                continue
            }
            val prev = previous
            if (prev != null && prev.x * sample.x < 0.0) {
                crossings += 1
            }
            if (initialX != 0.0 && sample.x * initialX < 0.0) {
                val mag = abs(sample.x)
                if (mag > maxReverse) maxReverse = mag
            }
            previous = sample
        }
        val suppressed = maxReverse > reverseCap
        val reported = if (suppressed) reverseCap else maxReverse
        return OvershootReport(
            maxReverse = reported,
            crossings = crossings,
            suppressed = suppressed,
            valid = true,
        )
    }
}
