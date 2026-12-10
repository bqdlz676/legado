package io.legado.app.core.host.penrackform

/**
 * 笔架山·峰形形制注记（form 包）。
 * 只做工艺口径推算：由架长、峰高、峰数推凹槽总数、可架笔数、底面接触面积。
 * 适用条件：不接 Android 平台类型；越界一律返回状态码，不抛异常；所有除法先判零，杜绝除零。
 */

/** 形制推算状态码：0 为成功，其余为越界或非法入参，Host 与上层据此分流，不靠异常控制流程。 */
object PenrackformCode {
    /** 入参齐全且落在工艺尺度内，推算有效。 */
    const val OK = 0

    /** 任一数值为 NaN：NaN 参与大小比较恒失真，必须先拦下来，避免污染后续推算。 */
    const val ERR_NAN = 1

    /** 架长或峰高为负：尺寸不能为负，负号视为录入错误而非可折算尺寸。 */
    const val ERR_NEGATIVE = 2

    /** 峰数小于 1：无峰不成架，凹槽与底足都无从谈起。 */
    const val ERR_ZERO_COUNT = 3

    /** 尺寸或峰数超工艺上限：超出传统文房笔架可制作尺度，判不可成器。 */
    const val ERR_OVERSIZE = 4

    /** 尺寸低于工艺下限：料太小不足以成架，判不可成器。 */
    const val ERR_TINY = 5
}

/** 工艺尺度上下限（单位 mm）与结构比例常量，取值参照传统文房笔架常用规格。 */
object PenrackformLimit {
    /** 架长下限：短于此尺寸连一峰一槽都布置不下。 */
    const val MIN_LENGTH = 20.0

    /** 架长上限：长于此尺度超出桌面笔架常规幅面。 */
    const val MAX_LENGTH = 2000.0

    /** 峰高下限：低于此高度笔尖搭放时没有抬笔空间。 */
    const val MIN_HEIGHT = 10.0

    /** 峰高上限：高于此比例头重脚轻，底足难以稳压。 */
    const val MAX_HEIGHT = 300.0

    /** 峰数下限：至少一峰。 */
    const val MIN_COUNT = 1

    /** 峰数上限：峰过密则凹槽过窄，笔杆无处安放。 */
    const val MAX_COUNT = 32

    /** 可架笔的最小槽宽：对应笔杆常见直径，槽宽不足则笔滚落，不计入可架数。 */
    const val MIN_GROOVE_WIDTH = 4.0

    /** 底足深度占峰高比例：峰越高底足越深，用以压低重心求稳。 */
    const val FOOT_DEPTH_RATIO = 0.55
}

/** 形制输入：架长、峰高、峰数；字段均为非空数值，空值形态由兜底包另管。 */
data class PenrackformInput(
    val rackLength: Double,
    val peakHeight: Double,
    val peakCount: Int,
)

/** 形制结果：凹槽数、可架笔数、单槽宽、底面积与状态码；失败时数值字段回退零值，保证调用方拿到确定对象。 */
data class PenrackformResult(
    val code: Int,
    val grooves: Int,
    val capacity: Int,
    val grooveWidth: Double,
    val baseArea: Double,
    val message: String,
)

/**
 * 形制纯计算集合：校验与推算都不持有可变状态，便于幂等复算与单测逐项核对。
 * 为什么把纯函数放在 Model 层：Host 只做编排，Stats 只做汇总，计算口径集中一处可回源。
 */
object PenrackformCalc {

    /**
     * 校验入参并返回状态码。
     * 判定顺序写死为 NaN → 负值 → 峰数 → 超上限 → 极微：先拦 NaN，是因为 NaN 与任何值比较都为 false，
     * 若先比大小会漏判；其余顺序按"录入错误优先于尺度错误"排列，便于日志定位。
     */
    fun validate(input: PenrackformInput): Int {
        // 先查 NaN：架长、峰高任一为 NaN 即判非法，峰数为整型不存在 NaN。
        if (input.rackLength.isNaN() || input.peakHeight.isNaN()) {
            return PenrackformCode.ERR_NAN
        }
        // 再查负值：长度、高度不能为负，负号按录入错误处理。
        if (input.rackLength < 0.0 || input.peakHeight < 0.0) {
            return PenrackformCode.ERR_NEGATIVE
        }
        // 峰数必须为正整数，零峰或负峰数直接拦截。
        if (input.peakCount < PenrackformLimit.MIN_COUNT) {
            return PenrackformCode.ERR_ZERO_COUNT
        }
        // 超上限：架长、峰高、峰数任一越上界即判超尺寸。
        if (input.rackLength > PenrackformLimit.MAX_LENGTH ||
            input.peakHeight > PenrackformLimit.MAX_HEIGHT ||
            input.peakCount > PenrackformLimit.MAX_COUNT
        ) {
            return PenrackformCode.ERR_OVERSIZE
        }
        // 极微：架长或峰高低于下界即判料小不成器；峰数下界已在前面拦截。
        if (input.rackLength < PenrackformLimit.MIN_LENGTH ||
            input.peakHeight < PenrackformLimit.MIN_HEIGHT
        ) {
            return PenrackformCode.ERR_TINY
        }
        // 全部通过：入参落在工艺尺度内。
        return PenrackformCode.OK
    }

    /**
     * 凹槽总数：两峰夹一槽，N 峰对应 N-1 槽。
     * 适用条件：峰数已通过校验为正整数；首峰外侧与末峰外侧是搭笔边位，不计入凹槽。
     */
    fun grooveCount(peakCount: Int): Int {
        return peakCount - 1
    }

    /**
     * 单槽宽度：架长均分到各凹槽。
     * 防除零：凹槽数为 0（单峰架）时不做除法，回退 0.0；单峰架没有槽，宽度本就无意义。
     */
    fun grooveWidth(rackLength: Double, grooves: Int): Double {
        if (grooves <= 0) {
            return 0.0
        }
        return rackLength / grooves
    }

    /**
     * 可架笔数：槽宽达到最小槽宽的凹槽才计一笔。
     * 为什么按槽宽逐槽判定：笔杆直径有限，窄槽承不住笔，勉强计入会高估架品容量。
     */
    fun capacity(grooves: Int, width: Double): Int {
        // 无槽则无可架笔位。
        if (grooves <= 0) {
            return 0
        }
        // 单槽宽达标即计一笔；各槽等宽，故用总槽数与达标宽度一次判定。
        return if (width >= PenrackformLimit.MIN_GROOVE_WIDTH) grooves else 0
    }

    /**
     * 底面接触面积：每峰一底足，足宽 = 架长 / (2N)，足深 = 峰高 × 足深比例。
     * 防除零：峰数为 0 时不做除法，回退 0.0；校验层已拦零峰数，此处再兜一层防二阶调用出错。
     */
    fun baseArea(rackLength: Double, peakHeight: Double, peakCount: Int): Double {
        if (peakCount <= 0) {
            return 0.0
        }
        // 足宽均分后再留一倍缝宽：足与足之间留出木缝，避免底足连成整片。
        val footWidth = footWidth(rackLength, peakCount)
        // 足深随峰高缩放：高架深足以稳压，低架浅足即可。
        val footDepth = footDepth(peakHeight)
        // 接触面积 = 峰数 × 单足宽 × 单足深。
        return peakCount * footWidth * footDepth
    }

    /** 单足足宽：架长均分到各足再留缝宽；峰数非正时回退 0.0 防除零。 */
    fun footWidth(rackLength: Double, peakCount: Int): Double {
        if (peakCount <= 0) {
            return 0.0
        }
        return rackLength / (2.0 * peakCount)
    }

    /** 单足足深：随峰高按比例缩放，峰高为负时回退 0.0，不产出负足深。 */
    fun footDepth(peakHeight: Double): Double {
        if (peakHeight <= 0.0) {
            return 0.0
        }
        return peakHeight * PenrackformLimit.FOOT_DEPTH_RATIO
    }

    /** 单足接触面积：足宽 × 足深；供底面积分解回源到单足口径。 */
    fun singleFootArea(rackLength: Double, peakHeight: Double, peakCount: Int): Double {
        return footWidth(rackLength, peakCount) * footDepth(peakHeight)
    }

    /** 架长是否落在工艺上下界内：供校验分层调用，避免 validate 内一长串条件重复出现。 */
    fun isLengthWithin(rackLength: Double): Boolean {
        return rackLength in PenrackformLimit.MIN_LENGTH..PenrackformLimit.MAX_LENGTH
    }

    /** 峰高是否落在工艺上下界内：同上，分层判定便于日志定位越界维度。 */
    fun isHeightWithin(peakHeight: Double): Boolean {
        return peakHeight in PenrackformLimit.MIN_HEIGHT..PenrackformLimit.MAX_HEIGHT
    }

    /** 峰数是否落在工艺上下界内：整型计数，区间两端闭。 */
    fun isCountWithin(peakCount: Int): Boolean {
        return peakCount in PenrackformLimit.MIN_COUNT..PenrackformLimit.MAX_COUNT
    }

    /** 单槽是否可架笔：槽宽达标即真；窄槽承不住笔杆，不计可架位。 */
    fun holdsOnePen(grooveWidth: Double): Boolean {
        return grooveWidth >= PenrackformLimit.MIN_GROOVE_WIDTH
    }

    /** 槽宽档位注记：按宽窄给出文字口径，供工艺卡片落档，不参与排序。 */
    fun grooveWidthLabel(grooveWidth: Double): String = when {
        grooveWidth <= 0.0 -> "无槽"
        grooveWidth < PenrackformLimit.MIN_GROOVE_WIDTH -> "窄槽难架笔"
        grooveWidth < 10.0 -> "常规槽"
        else -> "宽槽"
    }
}
