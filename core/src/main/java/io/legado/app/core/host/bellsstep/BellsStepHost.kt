package io.legado.app.core.host.bellsstep

import io.legado.app.core.host.bellsstep.BellsStepCode as Code
import io.legado.app.core.host.bellsstep.BellsStepBounds as B

/**
 * 节拍阶 Host 层：BPM → 五阶判定的唯一收口。
 * 等值归属写死：40 归慢板、60 归中板、90 归快板、120 归急板（下界闭、上界开）。
 * 非法输入返回带错误码的结果对象，不抛异常、不返回 null。
 */
class BellsStepHost {

    /** 主入口：单个 BPM 落阶；五阶判定唯一收口，外部不绕过校验直接构造阶位，保证边界归属口径只有一处。 */
    fun resolve(bpm: Double): BellsStepResult {
        if (bpm.isNaN()) {
            return invalid(bpm, Code.ERR_NAN, "BPM 缺失（NaN），无法落阶")
        }
        if (kotlin.math.abs(bpm) > B.EXTREME) {
            return invalid(bpm, Code.ERR_EXTREME, "BPM 极巨，超出可统计范围")
        }
        if (bpm < 0.0) {
            return invalid(bpm, Code.ERR_NEGATIVE, "BPM 不能为负值")
        }
        return when {
            bpm < B.SANBAN_TOP -> band(BellsStepTier.SANBAN, bpm, 0.0, B.SANBAN_TOP)
            bpm < B.MANBAN_TOP -> band(BellsStepTier.MANBAN, bpm, B.MANBAN_FLOOR, B.MANBAN_TOP)
            bpm < B.ZHONGBAN_TOP -> band(BellsStepTier.ZHONGBAN, bpm, B.ZHONGBAN_FLOOR, B.ZHONGBAN_TOP)
            bpm < B.KUAIBAN_TOP -> band(BellsStepTier.KUAIBAN, bpm, B.KUAIBAN_FLOOR, B.KUAIBAN_TOP)
            else -> band(BellsStepTier.JIBAN, bpm, B.JIBAN_FLOOR, Double.POSITIVE_INFINITY)
        }
    }

    /** 批量入口：逐条独立落阶，顺序与输入一致；空表返回空表。 */
    fun resolveAll(bpms: List<Double>): List<BellsStepResult> = bpms.map { resolve(it) }

    /** 阶区间查表：按阶序返回闭下界、开上界的区间描述。 */
    fun bandOf(tier: BellsStepTier): BellsStepBand = when (tier) {
        BellsStepTier.SANBAN -> BellsStepBand(tier, 0.0, B.SANBAN_TOP)
        BellsStepTier.MANBAN -> BellsStepBand(tier, B.MANBAN_FLOOR, B.MANBAN_TOP)
        BellsStepTier.ZHONGBAN -> BellsStepBand(tier, B.ZHONGBAN_FLOOR, B.ZHONGBAN_TOP)
        BellsStepTier.KUAIBAN -> BellsStepBand(tier, B.KUAIBAN_FLOOR, B.KUAIBAN_TOP)
        BellsStepTier.JIBAN -> BellsStepBand(tier, B.JIBAN_FLOOR, Double.POSITIVE_INFINITY)
    }

    /** 相邻慢阶：散板无前阶；返回 null 表示已在最慢阶。 */
    fun slowerOf(tier: BellsStepTier): BellsStepTier? =
        BellsStepTier.byIndex(tier.index - 1)

    /** 相邻快阶：急板无后阶；返回 null 表示已在最快阶。 */
    fun fasterOf(tier: BellsStepTier): BellsStepTier? =
        BellsStepTier.byIndex(tier.index + 1)

    /** 阶间距离：按阶序差绝对值度量，供统计层衡量节奏起伏。 */
    fun gap(a: BellsStepTier, b: BellsStepTier): Int = kotlin.math.abs(a.index - b.index)

    /** 阶位编排说明：直接取描述表，界面不再另造文案。 */
    fun describe(tier: BellsStepTier): String = BellsStepDescriptions.of(tier)

    /**
     * 相邻跃迁序列：扫一遍有效结果，相邻有效且不同阶时记一条跃迁。
     * 为什么打断即断档：无效条目代表节奏信息缺失，跨断档连接会把两段不相连的速度误判成一次变速。
     */
    fun transitionsOf(results: List<BellsStepResult>): List<BellsStepTransition> {
        val out = mutableListOf<BellsStepTransition>()
        var prev: BellsStepTier? = null
        for (r in results) {
            if (!r.ok) {
                prev = null
                continue
            }
            val cur = r.tier
            if (prev != null && prev != cur) {
                out.add(BellsStepTransition(prev, cur, gap(prev, cur)))
            }
            prev = cur
        }
        return out.toList()
    }

    /** 两阶是否相邻：阶距为 1 即平滑衔接，跨两阶以上算变速明显。 */
    fun isAdjacent(a: BellsStepTier, b: BellsStepTier): Boolean = gap(a, b) == 1

    /** 阶序反查：越序返回 null，与枚举 companion 口径一致。 */
    fun tierByIndex(index: Int): BellsStepTier? = BellsStepTier.byIndex(index)

    /** BPM 夹取：负值抬到 0，极巨压到急板下界内的统计上限；NaN 原样交给判定。 */
    fun clampBpm(bpm: Double): Double = when {
        bpm.isNaN() -> bpm
        bpm < 0.0 -> 0.0
        bpm > B.EXTREME -> B.EXTREME
        else -> bpm
    }

    /** 结果整句描述：有效条目带出阶名与区间，无效条目带出错误说明。 */
    fun describeResult(result: BellsStepResult): String = if (result.ok) {
        "${result.bpm} BPM 落入${result.tier.label}（[${result.lower}, ${result.upper})）"
    } else {
        "未落阶：${result.message}"
    }

    /** 阶位排序键：阶序越大越快，供需要显式排序的场景取用。 */
    fun speedKey(tier: BellsStepTier): Int = tier.index

    /** 错误码释义：与测试断言共用。 */
    fun explain(code: Int): String = when (code) {
        Code.OK -> "有效落阶"
        Code.ERR_NAN -> "BPM 缺失"
        Code.ERR_NEGATIVE -> "BPM 为负"
        Code.ERR_EXTREME -> "极巨 BPM"
        else -> "未知错误码"
    }

    /** 有效结果构造：tier、阶序、区间一并回填。 */
    private fun band(
        tier: BellsStepTier,
        bpm: Double,
        lower: Double,
        upper: Double
    ): BellsStepResult = BellsStepResult(
        bpm = bpm,
        tier = tier,
        tierIndex = tier.index,
        lower = lower,
        upper = upper,
        code = Code.OK,
        message = "落入${tier.label}"
    )

    /** 无效结果构造：阶位占位散板，区间清零，错误码与说明带出。 */
    private fun invalid(bpm: Double, code: Int, message: String): BellsStepResult =
        BellsStepResult(
            bpm = bpm,
            tier = BellsStepTier.SANBAN,
            tierIndex = -1,
            lower = 0.0,
            upper = 0.0,
            code = code,
            message = message
        )
}
