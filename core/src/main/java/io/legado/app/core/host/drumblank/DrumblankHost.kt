package io.legado.app.core.host.drumblank

import kotlin.math.PI

/**
 * 六种兜底宿主：空卷筒、零摇柄半径、负井深、全 NaN、极巨、极微各返确定对象。
 * 分层理由：Model 管类别口径与数据结构，Host 管判定顺序、安全夹取与示意派生，Stats 只做计数聚合。
 * 硬口径：全程不抛异常、不返回 null；安全字段必须是有限值，派生量不得出现 NaN 或无穷。
 */
class DrumblankHost {

    companion object {
        /** 直径可行区间（米）：下限防零尺寸，上限防形制残误 */
        const val MIN_DIAMETER = 0.05
        const val MAX_DIAMETER = 2.0
        /** 摇柄半径可行区间（米） */
        const val MIN_CRANK = 0.05
        const val MAX_CRANK = 1.5
        /** 井深可行区间（米） */
        const val MIN_DEPTH = 0.1
        const val MAX_DEPTH = 200.0
        /** 标准满桶容量（升）：缺实测桶容时按此折算示意提水量 */
        const val BUCKET_CAPACITY_L = 12.0
        /** 标准半径下每转耗时（秒）：人力匀速摇转经验值 */
        const val BASE_TURN_SECONDS = 1.2
        /** 标准摇柄半径（米）：耗时比例折算参照 */
        const val REF_CRANK_RADIUS = 0.25
    }

    /**
     * 兜底判定主入口：三项入参以米计，按固定顺序分派到六类之一或有效态。
     * 分派顺序理由：NaN 会污染所有比较与夹取，必须最先拦截；再排非正与负值；最后核上下限。
     */
    fun resolve(input: BlankInput): BlankResult {
        val nan = !input.drumDiameter.isFinite() ||
            !input.crankRadius.isFinite() ||
            !input.wellDepth.isFinite()
        if (nan) {
            return build(BlankKind.ALL_NAN, input)
        }
        if (input.drumDiameter <= 0.0) {
            return build(BlankKind.EMPTY_DRUM, input)
        }
        if (input.crankRadius <= 0.0) {
            return build(BlankKind.ZERO_CRANK, input)
        }
        if (input.wellDepth < 0.0) {
            return build(BlankKind.NEG_DEPTH, input)
        }
        val overMax = input.drumDiameter > MAX_DIAMETER ||
            input.crankRadius > MAX_CRANK ||
            input.wellDepth > MAX_DEPTH
        if (overMax) {
            return build(BlankKind.HUGE, input)
        }
        val belowMin = input.drumDiameter < MIN_DIAMETER ||
            input.crankRadius < MIN_CRANK ||
            input.wellDepth < MIN_DEPTH
        if (belowMin) {
            return build(BlankKind.TINY, input)
        }
        // 参数落在可行区间：安全字段即原值，派生量按正式口径估算
        val derived = derive(input.drumDiameter, input.crankRadius, input.wellDepth)
        return BlankResult(
            kind = BlankKind.NONE,
            rawDiameter = input.drumDiameter,
            rawCrank = input.crankRadius,
            rawDepth = input.wellDepth,
            safeDiameter = input.drumDiameter,
            safeCrank = input.crankRadius,
            safeDepth = input.wellDepth,
            fallbackTurns = derived.first,
            fallbackVolumeL = derived.second,
            fallbackTimeSeconds = derived.third,
            errorCode = 0,
            message = "参数有效"
        )
    }

    /** 空卷筒样例：直径按零输入，摇柄与井深给中性参照值 */
    fun emptyDrum(): BlankResult {
        return resolve(BlankInput(0.0, 0.25, 10.0))
    }

    /** 零摇柄半径样例：直径与井深正常，摇柄半径为零 */
    fun zeroCrank(): BlankResult {
        return resolve(BlankInput(0.4, 0.0, 10.0))
    }

    /** 负井深样例：直径与摇柄正常，井深为负 */
    fun negativeDepth(): BlankResult {
        return resolve(BlankInput(0.4, 0.25, -6.0))
    }

    /** 全 NaN 样例：三项均为 NaN，检验非有限拦截路径 */
    fun allNan(): BlankResult {
        return resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN))
    }

    /** 极巨样例：三项均超上限，检验上限夹取路径 */
    fun hugeInput(): BlankResult {
        return resolve(BlankInput(5.0, 3.0, 300.0))
    }

    /** 极微样例：三项均低于下限，检验下限夹取路径 */
    fun tinyInput(): BlankResult {
        return resolve(BlankInput(1e-9, 1e-9, 1e-9))
    }

    /**
     * 兜底构造：按类别夹取安全三项，再算示意派生量。
     * 夹取口径：NaN 落到下限，无穷落到上限；安全区间内永不出现除零。
     */
    private fun build(kind: BlankKind, input: BlankInput): BlankResult {
        val safeD = clamp(input.drumDiameter, MIN_DIAMETER, MAX_DIAMETER)
        val safeC = clamp(input.crankRadius, MIN_CRANK, MAX_CRANK)
        val safeH = clamp(input.wellDepth, MIN_DEPTH, MAX_DEPTH)
        val derived = derive(safeD, safeC, safeH)
        val message = when (kind) {
            BlankKind.NONE -> "参数有效"
            BlankKind.EMPTY_DRUM -> "卷筒直径非正，按中性直径兜底"
            BlankKind.ZERO_CRANK -> "摇柄半径非正，按中性半径兜底"
            BlankKind.NEG_DEPTH -> "井深为负，按中性井深兜底"
            BlankKind.ALL_NAN -> "参数含 NaN 或无穷，按中性参照值兜底"
            BlankKind.HUGE -> "参数超上限，夹取到上限内"
            BlankKind.TINY -> "参数低于下限，夹取到下限以上"
        }
        return BlankResult(
            kind = kind,
            rawDiameter = input.drumDiameter,
            rawCrank = input.crankRadius,
            rawDepth = input.wellDepth,
            safeDiameter = safeD,
            safeCrank = safeC,
            safeDepth = safeH,
            fallbackTurns = derived.first,
            fallbackVolumeL = derived.second,
            fallbackTimeSeconds = derived.third,
            errorCode = kind.errorCode,
            message = message
        )
    }

    /**
     * 安全夹取：把任意值压到 [min, max]；非有限值按方向归到边界，禁止 NaN 流出。
     */
    private fun clamp(value: Double, min: Double, max: Double): Double {
        if (value.isNaN()) return min
        if (value.isInfinite()) return if (value > 0.0) max else min
        return value.coerceIn(min, max)
    }

    /**
     * 示意派生量：转数、每转提水量、整程耗时。
     * 口径与形制包一致：周长 π×直径；转数 = 井深/周长；提水量按满桶分摊；耗时按半径比放大。
     * 入参已在安全区间内，分母周长与井深均为正，不会除零。
     */
    private fun derive(diameter: Double, crank: Double, depth: Double): Triple<Double, Double, Double> {
        val circumference = PI * diameter
        val turns = depth / circumference
        val volume = BUCKET_CAPACITY_L * circumference / depth
        val turnSeconds = BASE_TURN_SECONDS * (crank / REF_CRANK_RADIUS)
        val time = turns * turnSeconds
        return Triple(turns, volume, time)
    }

    /**
     * 批量兜底：逐条分派后原样交回清单，Stats 再做计数聚合。
     */
    fun resolveAll(inputs: List<BlankInput>): List<BlankResult> {
        return inputs.map { resolve(it) }
    }

    /**
     * 类别码反查：按码取回类别，查不到返回 NONE 而不抛异常。
     */
    fun kindOf(code: String): BlankKind {
        return BlankKind.values().firstOrNull { it.code == code } ?: BlankKind.NONE
    }

    /**
     * 安全字段是否全部有限：供测试与表单前置校验，防止 NaN 流进界面。
     */
    fun safeIsFinite(result: BlankResult): Boolean {
        return result.safeDiameter.isFinite() &&
            result.safeCrank.isFinite() &&
            result.safeDepth.isFinite() &&
            result.fallbackTurns.isFinite() &&
            result.fallbackVolumeL.isFinite() &&
            result.fallbackTimeSeconds.isFinite()
    }

    /** 人读描述：拼出类别与安全参照值；有效条目注明参数可用，兜底条目带出夹取后的参照值供排查。 */
    fun describe(result: BlankResult): String {
        if (result.isOk) return "参数有效，井深 %.2f 米".format(result.safeDepth)
        return "${result.kind.label}：${result.message}；参照直径 %.2f、半径 %.2f、井深 %.2f".format(
            result.safeDiameter,
            result.safeCrank,
            result.safeDepth
        )
    }
}
