package io.legado.app.core.host.guqinform

/**
 * 古琴音位—律吕—徽位采样模型。
 * 口径约束：纯比例运算，不引任何音频库；所有数值都由弦长、张力、线密度推出。
 * 适用条件：同一组采样内做相对比较；跨乐器比较时必须显式给出线密度。
 */

/**
 * 单根弦的一次采样：弦长 L、张力 T、线密度 μ。
 * 为什么带线密度：基频公式 f = 1/(2L)·sqrt(T/μ)，缺 μ 时默认 1.0，
 * 仅用于同材质弦之间的相对比较，不能直接换成绝对音高。
 */
data class StringSample(
    val length: Double,
    val tension: Double,
    val linearMass: Double = 1.0
)

/**
 * 一条泛音记录：阶次 n、相对基频的频率比 n、绝对赫兹。
 * hertz 为 null 表示当前没有可参考的基准弦，只能给出相对比值，不硬填假数值。
 */
data class Overtone(
    val order: Int,
    val ratio: Double,
    val hertz: Double?
)

/**
 * 一个徽位：徽号（自岳山起 1..13）、节点在弦上的长度比、与空弦的音高比。
 * noteRatio 为 null 表示该节点在当前弦长下无法定位，保留空位而不是给 0 冒充有效。
 */
data class HuiPosition(
    val markIndex: Int,
    val nodeRatio: Double,
    val noteRatio: Double?
)

/**
 * 计算结果对象。ok=false 时数值字段给安全默认值，错误码见 Host 码表；
 * 整条链路只返回对象，不抛异常，调用方靠 errorCode 分支处理。
 */
data class FormResult(
    val ok: Boolean,
    val errorCode: Int,
    val baseFreq: Double,
    val freqRatio: Double?,
    val overtones: List<Overtone>,
    val hui: List<HuiPosition>,
    val overtoneCount: Int
)

/**
 * 汇总统计：采样总数、有效数、错误码计数、平均基频比、泛音与徽位条数。
 * 平均基频比只在 ok 的结果上取，避免错误码样本把均值拖成 NaN。
 */
data class FormStats(
    val sampleCount: Int,
    val validCount: Int,
    val errorByCode: Map<Int, Int>,
    val meanFreqRatio: Double,
    val overtoneTotal: Int,
    val huiTotal: Int
)
