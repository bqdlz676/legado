package io.legado.app.core.text.layout.rhythm

import kotlin.math.abs
import kotlin.math.max

/**
 * 全章平滑结果：拉平后的倍数集序列、逐段 smoothed 标记、平滑前后相邻最大跳变量。
 *
 * 〔口径〕跳变量取相邻两段三项倍数（行距 / 段前距 / 留白）差绝对值的最大值；
 * [rawMaxJump] 为平滑前原始序列最大跳变，[smoothedMaxJump] 为拉平后剩余最大跳变。
 */
data class SmoothResult(
    val profiles: List<RhythmProfile>,
    val smoothed: List<Boolean>,
    val rawMaxJump: Double,
    val smoothedMaxJump: Double,
)

/**
 * 相邻段系数平滑：首段不参与比较；相邻跳变超注入上限时，按 `cap / 原始跳变` 的系数把当前段
 * 线性插值到上一段一侧，使残余跳变恰为上限；未超限段原样保留、不插值。
 *
 * 〔为什么逐段单向拉〕排版是自上而下的时序序列，前一段落位后后一段跟随；双向回头改会牵动已落页码，
 * 故只把当前段往已定型的上一段方向收，拉平口径可复现、不回改历史段。
 * 空序列直接返回空结果，跳变量记 0.0；上限 ≤ 0 时相邻段一律贴齐上一段，属退化兜底。
 */
object Smoothness {

    /** 对整章倍数序列做一次平滑；同输入两次结果逐值一致。 */
    fun smooth(profiles: List<RhythmProfile>, cap: Double): SmoothResult {
        if (profiles.isEmpty()) {
            return SmoothResult(emptyList(), emptyList(), rawMaxJump = 0.0, smoothedMaxJump = 0.0)
        }

        val out = ArrayList<RhythmProfile>(profiles.size)
        val flags = ArrayList<Boolean>(profiles.size)
        var rawMax = 0.0
        var smoothedMax = 0.0
        var prev: RhythmProfile? = null

        for (current in profiles) {
            val anchor = prev
            if (anchor == null) {
                out += current
                flags += false
            } else {
                val rawGap = jump(anchor, current)
                rawMax = max(rawMax, rawGap)
                if (rawGap > cap) {
                    val factor = if (rawGap > 0.0) cap / rawGap else 0.0
                    val pulled = lerp(anchor, current, factor)
                    out += pulled
                    flags += true
                    smoothedMax = max(smoothedMax, jump(anchor, pulled))
                } else {
                    out += current
                    flags += false
                    smoothedMax = max(smoothedMax, rawGap)
                }
            }
            prev = out.last()
        }
        return SmoothResult(out, flags, rawMax, smoothedMax)
    }

    /** 相邻两段三项倍数差绝对值的最大值。 */
    private fun jump(a: RhythmProfile, b: RhythmProfile): Double = max(
        max(abs(a.lineGapScale - b.lineGapScale), abs(a.spaceBeforeScale - b.spaceBeforeScale)),
        abs(a.marginScale - b.marginScale),
    )

    /** 在上一段与当前段之间按系数线性插值；factor=0 贴齐上一段，factor=1 保留当前段。 */
    private fun lerp(from: RhythmProfile, to: RhythmProfile, factor: Double): RhythmProfile = RhythmProfile(
        breathing = to.breathing,
        lineGapScale = from.lineGapScale + (to.lineGapScale - from.lineGapScale) * factor,
        spaceBeforeScale = from.spaceBeforeScale + (to.spaceBeforeScale - from.spaceBeforeScale) * factor,
        marginScale = from.marginScale + (to.marginScale - from.marginScale) * factor,
    )
}
