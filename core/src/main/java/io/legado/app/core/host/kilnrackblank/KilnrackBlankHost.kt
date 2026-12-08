package io.legado.app.core.host.kilnrackblank

import kotlin.math.PI
import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 窑具空态兜底执行层：六类边界输入各走确定分支，钳制后再算容积与负荷。
 * 判定优先级（写死，不可调换）：全 NaN > 全零 > 极巨 > 极微 > 零壁厚 > 负层数 > 正常。
 * 为什么优先级这样排：NaN 参与任何比较都不可靠，必须最先隔离；全零是明确空态，先于钳制。
 */
class KilnrackBlankHost {

    /**
     * 兜底主入口：由入参模型解析为确定结果。
     */
    fun resolve(input: RackBlankInput): RackBlankResult {
        val d = input.diameterMm
        val h = input.heightMm
        val w = input.wallMm
        val t = input.tiers
        val y = input.yieldRate

        // 分支一：四个浮点全为 NaN。层数为整型不参与 NaN 判定，给默认层数与成品率。
        if (d.isNaN() && h.isNaN() && w.isNaN() && y.isNaN()) {
            return build(
                code = RackCode.ALL_NAN,
                message = "全 NaN，已套默认尺寸与默认层数",
                d = RackBlankConst.DEFAULT_DIAMETER,
                h = RackBlankConst.DEFAULT_HEIGHT,
                w = RackBlankConst.DEFAULT_WALL,
                t = RackBlankConst.DEFAULT_TIER,
                y = RackBlankConst.DEFAULT_YIELD
            )
        }

        // 分支二：空匣钵，五项全零。返回全零对象，不套默认值，保留空态语义。
        if (d == 0.0 && h == 0.0 && w == 0.0 && t == 0 && y == 0.0) {
            return build(RackCode.EMPTY_ZERO, "空匣钵，全零入参", 0.0, 0.0, 0.0, 0, 0.0)
        }

        // 极巨与极微只对有限值钳制；非有限且非 NaN（无穷大）按极巨处理，钳到上限。
        var cd = clampHuge(d, RackBlankConst.MAX_DIAMETER_MM)
        var ch = clampHuge(h, RackBlankConst.MAX_HEIGHT_MM)
        var cw = clampHuge(w, RackBlankConst.MAX_WALL_MM)
        var cy = normalizeYield(y)
        var ct = when {
            t > RackBlankConst.MAX_TIER -> RackBlankConst.MAX_TIER
            else -> t
        }

        var code = RackCode.OK
        var message = "正常入参"

        // 分支三：任一项有限值超上限，钳到上限并记极巨码。
        if (d > RackBlankConst.MAX_DIAMETER_MM || h > RackBlankConst.MAX_HEIGHT_MM ||
            w > RackBlankConst.MAX_WALL_MM || t > RackBlankConst.MAX_TIER || !d.isFinite() ||
            !h.isFinite() || !w.isFinite()
        ) {
            code = RackCode.CLAMP_HUGE
            message = "极巨入参，已钳到安全上限"
        }

        // 分支四：正数但小于 epsilon，钳到 epsilon；零与负值不在本分支处理。
        if (code == RackCode.OK && isTinyPositive(d, h, w)) {
            cd = clampTiny(cd)
            ch = clampTiny(ch)
            cw = clampTiny(cw)
            code = RackCode.CLAMP_TINY
            message = "极微入参，已钳到正数下限"
        }

        // 分支五：零壁厚。内腔等于外廓，记告警码；壁厚为负一并钳到零。
        if (code == RackCode.OK && cw <= 0.0) {
            cw = 0.0
            code = RackCode.ZERO_WALL
            message = "零壁厚，按内腔等于外廓计算"
        }

        // 分支六：负层数钳到零；成品率越界一并钳到 [0,1]，保证负荷可算。
        if (ct < 0) {
            ct = 0
            if (code == RackCode.OK) {
                code = RackCode.NEG_TIER
                message = "负层数，已钳为零"
            }
        }

        return build(code, message, cd, ch, cw, ct, cy)
    }

    /** 便捷重载：直接传五项，内部走同一解析链路。 */
    fun resolve(diameterMm: Double, heightMm: Double, wallMm: Double, tiers: Int, yieldRate: Double): RackBlankResult {
        return resolve(RackBlankInput(diameterMm, heightMm, wallMm, tiers, yieldRate))
    }

    /** 批量解析：保留顺序，每件都返回确定结果，不因单件异常中断整批。 */
    fun resolveAll(inputs: List<RackBlankInput>): List<RackBlankResult> {
        return inputs.map { resolve(it) }
    }

    /** 错误码中文标签：供统计与注记回查，标签口径与模型注释一致。 */
    fun codeLabel(code: Int): String {
        return when (code) {
            RackCode.OK -> "正常"
            RackCode.EMPTY_ZERO -> "空匣钵"
            RackCode.ZERO_WALL -> "零壁厚"
            RackCode.NEG_TIER -> "负层数钳零"
            RackCode.ALL_NAN -> "全 NaN 兜底"
            RackCode.CLAMP_HUGE -> "极巨钳顶"
            RackCode.CLAMP_TINY -> "极微钳底"
            else -> "未知码"
        }
    }

    /** 结果有限性回查：与构造时的 finite 标记一致，供测试与上层断言。 */
    fun isFinite(result: RackBlankResult): Boolean = result.finite

    /**
     * 单件每层负荷：总负荷除以层数；层数为零时记零。
     * 适用条件：比较不同叠法的单层压力，仅作注记口径。
     */
    fun loadPerTier(result: RackBlankResult): Double {
        if (result.tiers <= 0) return 0.0
        return result.tierLoad / result.tiers
    }

    /** 按错误码归并兜底类别：正常、空态、钳制、告警四类，便于粗分批次。 */
    fun fallbackCategory(result: RackBlankResult): String {
        return when (result.code) {
            RackCode.OK -> "正常"
            RackCode.EMPTY_ZERO -> "空态"
            RackCode.CLAMP_HUGE, RackCode.CLAMP_TINY, RackCode.NEG_TIER -> "钳制"
            RackCode.ZERO_WALL, RackCode.ALL_NAN -> "告警"
            else -> "未知"
        }
    }

    /** 极巨钳制：非有限或超上限返回上限；否则原值。 */
    private fun clampHuge(value: Double, max: Double): Double {
        return if (!value.isFinite() || value > max) max else value
    }

    /** 极微判定：任一尺寸为正且小于 epsilon。 */
    private fun isTinyPositive(d: Double, h: Double, w: Double): Boolean {
        return (d in 0.0..RackBlankConst.EPS) ||
            (h in 0.0..RackBlankConst.EPS) ||
            (w in 0.0..RackBlankConst.EPS)
    }

    /** 极微钳制：正值小于 epsilon 提到 epsilon；非正保持原样交后续分支。 */
    private fun clampTiny(value: Double): Double {
        return if (value > 0.0 && value < RackBlankConst.EPS) RackBlankConst.EPS else value
    }

    /** 成品率归一：非有限记零；越界钳到 [0,1]；正常值原样返回。 */
    private fun normalizeYield(y: Double): Double {
        if (!y.isFinite()) return RackBlankConst.DEFAULT_YIELD
        if (y < 0.0) return 0.0
        if (y > 1.0) return 1.0
        return y
    }

    /**
     * 统一构造：钳制后几何兜底为非正半径/高度时容积记零；负荷为层数乘成品率。
     * 为什么在这里再兜底一次：钳制组合后仍可能出现壁厚不抵半径，容积不可为负。
     */
    private fun build(
        code: Int,
        message: String,
        d: Double,
        h: Double,
        w: Double,
        t: Int,
        y: Double
    ): RackBlankResult {
        val outerRadius = d / 2.0
        val innerRadius = outerRadius - w
        val innerHeight = h - w
        val outerVolume = PI * outerRadius * outerRadius * h
        val volume = if (innerRadius > 0.0 && innerHeight > 0.0) {
            PI * innerRadius * innerRadius * innerHeight
        } else {
            0.0
        }
        // 容积比：内腔除外廓；外廓为零时记零，避免除零。
        val volumeRatio = if (outerVolume > 0.0) volume / outerVolume else 0.0
        val tierLoad = t.toDouble() * y
        // finite 标记：钳制后五项与两个派生量都必须有限，否则兜底为零值。
        val finite = d.isFinite() && h.isFinite() && w.isFinite() && y.isFinite() &&
            volume.isFinite() && tierLoad.isFinite()
        return RackBlankResult(
            code = code,
            message = message,
            diameterMm = d,
            heightMm = h,
            wallMm = w,
            tiers = t,
            yieldRate = y,
            volumeMm3 = volume,
            tierLoad = tierLoad,
            volumeRatio = volumeRatio,
            finite = finite
        )
    }
}
