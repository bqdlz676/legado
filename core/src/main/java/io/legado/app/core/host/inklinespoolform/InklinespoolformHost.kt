package io.legado.app.core.host.inklinespoolform

import kotlin.math.PI
import kotlin.math.min

/**
 * 斗身形制测算宿主：把斗身长宽、线轮径、墨槽深换算成储线量、需墨量、可弹线长。
 * 职责边界：本类只做几何折算与档位判错，不读写持久层、不接平台依赖；
 * 越界一律返回带错误码的确定结果，不抛异常，保证弹线注记流程不会中断。
 */
class InklinespoolformHost {

    /**
     * 主入口：接收规格对象并返回测算结果。
     * 判错顺序刻意排成“先有限性、再符号、再量级”：NaN 参与大小比较会全部落空，
     * 所以必须最先拦；符号问题其次；上下限最后判，避免非法值先污染算式。
     */
    fun compute(spec: InklinespoolformSpec): InklinespoolformResult {
        val length = spec.bodyLength
        val width = spec.bodyWidth
        val reel = spec.reelDiameter
        val groove = spec.inkGrooveDepth

        if (!length.isFinite() || !width.isFinite() || !reel.isFinite() || !groove.isFinite()) {
            return fail(InklinespoolformCode.NON_FINITE, "参数含 NaN 或无穷，无法折算")
        }
        if (length <= 0.0) {
            return fail(InklinespoolformCode.BAD_LENGTH, "斗身长必须为正数")
        }
        if (width <= 0.0) {
            return fail(InklinespoolformCode.BAD_WIDTH, "斗身宽必须为正数")
        }
        if (reel <= 0.0) {
            // 线轮径为零时储线算式要除以直径，先在这里拦住，保证后面不出现除零。
            return fail(InklinespoolformCode.BAD_REEL, "线轮径必须为正数")
        }
        if (groove <= 0.0) {
            return fail(InklinespoolformCode.BAD_GROOVE, "墨槽深必须为正数")
        }
        if (length > InklinespoolformConst.MAX_DIM || width > InklinespoolformConst.MAX_DIM ||
            reel > InklinespoolformConst.MAX_DIM || groove > InklinespoolformConst.MAX_DIM
        ) {
            return fail(InklinespoolformCode.OVER_LIMIT, "任一维度超过斗具加工上限")
        }
        if (length < InklinespoolformConst.MIN_DIM || width < InklinespoolformConst.MIN_DIM ||
            reel < InklinespoolformConst.MIN_DIM || groove < InklinespoolformConst.MIN_DIM
        ) {
            return fail(InklinespoolformCode.UNDER_LIMIT, "任一维度低于成斗下限")
        }

        val stored = storedLine(length, width, reel)
        val ink = inkNeeded(length, width, groove)
        val paintable = paintableLength(stored, ink)
        return InklinespoolformResult(stored, ink, paintable, InklinespoolformCode.OK, "形制合规，可放线")
    }

    /** 浮点入参的便捷重载：把四个裸数包成规格对象，调用方不必手写 data class。 */
    fun compute(length: Double, width: Double, reel: Double, groove: Double): InklinespoolformResult {
        return compute(InklinespoolformSpec(length, width, reel, groove))
    }

    /**
     * 单轮储线量：周长乘容纳圈数。
     * 周长 = π × 线轮径；容纳圈数按斗身底面积折算到轮径平方，
     * 即斗身底面能排下多少圈轮径截面。适用条件：轮径已在上游确认大于零。
     */
    private fun storedLine(bodyLength: Double, bodyWidth: Double, reel: Double): Double {
        val area = bodyLength * bodyWidth
        val windingCount = area / (reel * reel)
        return PI * reel * windingCount
    }

    /**
     * 需墨量：墨槽按斗身底面积乘槽深得容积，再乘容墨密度系数。
     * 为什么不用线长反推墨量：槽容墨是斗具本身的装载能力，与出线长度无关，
     * 先算装载量，再在可弹线长里与储线取较小约束，两道口径互不顶替。
     */
    private fun inkNeeded(bodyLength: Double, bodyWidth: Double, groove: Double): Double {
        val volume = bodyLength * bodyWidth * groove
        return volume * InklinespoolformConst.INK_DENSITY
    }

    /**
     * 可弹线长：储线经上墨利用率打折后，与墨量支撑的线长取较小值。
     * 取 min 的理由：线再多，墨接不上也弹不出连续墨线；墨再足，线轮已空同样断档。
     * 墨量支撑线长 = 需墨量 ÷ 每毫米耗墨；上游已保证耗墨系数为正，此处不除零。
     */
    private fun paintableLength(stored: Double, ink: Double): Double {
        val inkBackedLength = ink / InklinespoolformConst.INK_PER_MM
        val lineBackedLength = stored * InklinespoolformConst.UTILIZATION
        return min(lineBackedLength, inkBackedLength)
    }

    /** 统一构造失败结果：三个量纲字段落零，避免上层读到半截脏数据。 */
    private fun fail(code: Int, note: String): InklinespoolformResult {
        return InklinespoolformResult(0.0, 0.0, 0.0, code, note)
    }

    /**
     * 复核一轮：同一份规格再算一次，结果应与首次完全一致。
     * 为什么提供幂等复核：放线注记要留档，重复取数不得出现两次不同的线长，
     * 调用方可借此在落档前自检测算是否稳定。
     */
    fun recompute(spec: InklinespoolformSpec): InklinespoolformResult {
        return compute(spec)
    }

    /**
     * 底面轮廓复核：返回底面积、长宽比与可排圈数。
     * 非法规格返回零值轮廓，长宽比分母为零处先判兜底，不做除零。
     */
    fun footprint(spec: InklinespoolformSpec): InklinespoolformFootprint {
        val result = compute(spec)
        if (!result.ok) {
            return InklinespoolformFootprint(0.0, 0.0, 0.0)
        }
        val area = spec.bodyLength * spec.bodyWidth
        val ratio = if (spec.bodyWidth > InklinespoolformConst.MIN_DIM) {
            spec.bodyLength / spec.bodyWidth
        } else {
            0.0
        }
        val winding = if (spec.reelDiameter > InklinespoolformConst.MIN_DIM) {
            area / (spec.reelDiameter * spec.reelDiameter)
        } else {
            0.0
        }
        return InklinespoolformFootprint(area, ratio, winding)
    }

    /**
     * 两只斗具横向对照：按可弹线长降序返回名次差。
     * 返回 1 表示 first 更可用，-1 表示 second 更可用，0 表示持平；
     * 非法斗具排在合法斗具之后，便于批次里先挑能上线的料。
     */
    fun compare(first: InklinespoolformResult, second: InklinespoolformResult): Int {
        if (first.ok && !second.ok) return 1
        if (!first.ok && second.ok) return -1
        return when {
            first.paintableLineLength > second.paintableLineLength -> 1
            first.paintableLineLength < second.paintableLineLength -> -1
            else -> 0
        }
    }

    /** 墨量支撑线长：需墨量除以每毫米耗墨，供注记单独展示墨力边界。 */
    fun inkBackedLine(inkNeeded: Double): Double {
        if (inkNeeded <= 0.0) return 0.0
        return inkNeeded / InklinespoolformConst.INK_PER_MM
    }

    /** 储线打折后的可用线长：留出起收线头与风干损耗后的上线量。 */
    fun utilizedStored(storedLine: Double): Double {
        if (storedLine <= 0.0) return 0.0
        return storedLine * InklinespoolformConst.UTILIZATION
    }

    /**
     * 一次性收集全部非法项：返回未通过的错误码列表，供验收注记一次列全。
     * 与 compute 的首错即停互补：落档复核要看全量问题，而不是改完一处再看下一处。
     */
    fun validateAll(spec: InklinespoolformSpec): List<Int> {
        val faults = mutableListOf<Int>()
        val length = spec.bodyLength
        val width = spec.bodyWidth
        val reel = spec.reelDiameter
        val groove = spec.inkGrooveDepth
        if (!length.isFinite() || !width.isFinite() || !reel.isFinite() || !groove.isFinite()) {
            faults.add(InklinespoolformCode.NON_FINITE)
            return faults
        }
        if (length <= 0.0) faults.add(InklinespoolformCode.BAD_LENGTH)
        if (width <= 0.0) faults.add(InklinespoolformCode.BAD_WIDTH)
        if (reel <= 0.0) faults.add(InklinespoolformCode.BAD_REEL)
        if (groove <= 0.0) faults.add(InklinespoolformCode.BAD_GROOVE)
        if (faults.isNotEmpty()) return faults
        if (length > InklinespoolformConst.MAX_DIM || width > InklinespoolformConst.MAX_DIM ||
            reel > InklinespoolformConst.MAX_DIM || groove > InklinespoolformConst.MAX_DIM
        ) {
            faults.add(InklinespoolformCode.OVER_LIMIT)
        }
        if (length < InklinespoolformConst.MIN_DIM || width < InklinespoolformConst.MIN_DIM ||
            reel < InklinespoolformConst.MIN_DIM || groove < InklinespoolformConst.MIN_DIM
        ) {
            faults.add(InklinespoolformCode.UNDER_LIMIT)
        }
        return faults
    }

    /** 错误码转中文注记：码表之外回落到通用注记，避免上层出现裸数字。 */
    fun describeCode(code: Int): String {
        return when (code) {
            InklinespoolformCode.OK -> "形制合规"
            InklinespoolformCode.BAD_LENGTH -> "斗身长非法"
            InklinespoolformCode.BAD_WIDTH -> "斗身宽非法"
            InklinespoolformCode.BAD_REEL -> "线轮径非法"
            InklinespoolformCode.BAD_GROOVE -> "墨槽深非法"
            InklinespoolformCode.NON_FINITE -> "含 NaN 或无穷"
            InklinespoolformCode.OVER_LIMIT -> "超过加工上限"
            InklinespoolformCode.UNDER_LIMIT -> "低于成斗下限"
            else -> "未知错误码"
        }
    }
}
