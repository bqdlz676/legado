package io.legado.app.core.host.winnowerform

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 箕身形制推算宿主。
 * 纯函数口径：入参非法返回带错误码的确定对象，绝不抛异常；所有除法先由校验保证分母非零。
 */
object WinnowerFormHost {

    // 先做有限值排查：NaN/Infinity 若直接进区间比较会全部落进“越界”，混淆根因，故单列 104。
    private fun isFinite(v: Double): Boolean = v.isFinite()

    // 箕口宽校验：有限值优先，再卡上下界；返回错误码，0 表示通过。
    private fun checkMouth(v: Double): Int = when {
        !isFinite(v) -> FORM_ERR_NONFINITE
        v < WinnowerFormConst.MOUTH_MIN || v > WinnowerFormConst.MOUTH_MAX -> FORM_ERR_MOUTH
        else -> FORM_OK
    }

    // 箕深校验：口径同口宽，区间见常量定义。
    private fun checkDepth(v: Double): Int = when {
        !isFinite(v) -> FORM_ERR_NONFINITE
        v < WinnowerFormConst.DEPTH_MIN || v > WinnowerFormConst.DEPTH_MAX -> FORM_ERR_DEPTH
        else -> FORM_OK
    }

    // 帮高校验：口径同口宽，区间见常量定义。
    private fun checkHeight(v: Double): Int = when {
        !isFinite(v) -> FORM_ERR_NONFINITE
        v < WinnowerFormConst.HEIGHT_MIN || v > WinnowerFormConst.HEIGHT_MAX -> FORM_ERR_HEIGHT
        else -> FORM_OK
    }

    // 汇总校验：按口宽→箕深→帮高顺序取首个错误位；任一不通过即不进入推算。
    fun validate(input: WinnowerFormInput): Int {
        val mouthCode = checkMouth(input.mouthWidth)
        if (mouthCode != FORM_OK) return mouthCode
        val depthCode = checkDepth(input.depth)
        if (depthCode != FORM_OK) return depthCode
        return checkHeight(input.sideHeight)
    }

    // 错误码转人话备注：供结果对象落字段，不依赖上层再翻一次码表。
    private fun noteFor(code: Int): String = when (code) {
        FORM_ERR_MOUTH -> "箕口宽越界（${WinnowerFormConst.MOUTH_MIN}–${WinnowerFormConst.MOUTH_MAX} cm）"
        FORM_ERR_DEPTH -> "箕深越界（${WinnowerFormConst.DEPTH_MIN}–${WinnowerFormConst.DEPTH_MAX} cm）"
        FORM_ERR_HEIGHT -> "帮高越界（${WinnowerFormConst.HEIGHT_MIN}–${WinnowerFormConst.HEIGHT_MAX} cm）"
        FORM_ERR_NONFINITE -> "参数含 NaN 或无穷大"
        else -> "形制推算完成"
    }

    /** 主入口：推算承粮容量、篾条用量、扬簸幅度；非法入参返回零值产物与错误码。 */
    fun analyze(input: WinnowerFormInput): WinnowerFormResult {
        val code = validate(input)
        if (code != FORM_OK) {
            // 非法入参不给半截推算：三项产物置 0，备注写明错误位，调用方按 code 分流。
            return WinnowerFormResult(0.0, 0.0, 0.0, code, noteFor(code))
        }
        val capacity = capacityLiter(input.mouthWidth, input.depth, input.sideHeight)
        val strips = stripUsageCm(input.mouthWidth, input.depth, input.sideHeight)
        val toss = tossAmplitude(input.mouthWidth, input.sideHeight)
        return WinnowerFormResult(capacity, strips, toss, FORM_OK, noteFor(FORM_OK))
    }

    /**
     * 承粮容量（升）。
     * 浅斗近似：口宽×箕深×帮高得方形上界体积（cm³），再折算升；侧壁外张使实际容积略小，
     * 选材按上界留余量，故不取锥台精确式。适用：三项尺寸均在有效区间。
     */
    internal fun capacityLiter(mouth: Double, depth: Double, height: Double): Double {
        val cm3 = mouth * depth * height
        return cm3 / WinnowerFormConst.CM3_PER_LITER
    }

    /**
     * 篾条总用量（cm）。
     * 底篾：沿口宽方向排条，条数=口宽/篾宽向上取整，每条长=箕深；
     * 帮篾：沿四周边框盘旋，道数=帮高/间距向上取整，每道周长=2×(口宽+箕深)。
     * 适用：尺寸有效；分母篾宽与间距为常量，不存在除零。
     */
    internal fun stripUsageCm(mouth: Double, depth: Double, height: Double): Double {
        val baseCount = ceil(mouth / WinnowerFormConst.STRIP_WIDTH)
        val baseTotal = baseCount * depth
        val sidePasses = ceil(height / WinnowerFormConst.SIDE_GAP)
        val sideTotal = sidePasses * 2.0 * (mouth + depth)
        return baseTotal + sideTotal
    }

    /**
     * 扬簸幅度（cm 抛程）。
     * 抛程由帮高/口宽比值决定：帮高抬粮、口宽摊粮；口宽已由校验保证非零，此处不除零。
     * 结果夹到 TOSS_MIN–TOSS_MAX，避免极端比值给出脱离手腕活动范围的幅度。
     */
    internal fun tossAmplitude(mouth: Double, height: Double): Double {
        val ratio = height / mouth
        val raw = ratio * WinnowerFormConst.TOSS_BASE
        return min(max(raw, WinnowerFormConst.TOSS_MIN), WinnowerFormConst.TOSS_MAX)
    }

    /** 底框周长（cm）：口宽与箕深各两直边，是帮篾每道盘旋的走线长度。 */
    internal fun perimeterCm(mouth: Double, depth: Double): Double = 2.0 * (mouth + depth)

    /** 底篾条数：口宽方向按篾宽排条，向上取整；篾宽为常量，不存在除零。 */
    internal fun baseStripCount(mouth: Double): Int =
        ceil(mouth / WinnowerFormConst.STRIP_WIDTH).toInt()

    /** 帮篾道数：帮高方向按间距叠道，向上取整；间距为常量，不存在除零。 */
    internal fun sidePasses(height: Double): Int =
        ceil(height / WinnowerFormConst.SIDE_GAP).toInt()

    /**
     * 缝面占比：底篾缝隙总面积/箕底面积。
     * 缝宽×条数×箕深为缝面估算，分母为口宽×箕深；箕深与口宽已由校验保证非零。
     * 占比越高漏尘透气越好，但漏小粒粮的风险也越大，故只作参考不参与容量推算。
     */
    internal fun gapRatio(mouth: Double, depth: Double): Double {
        val seamArea = WinnowerFormConst.GAP_WIDTH * baseStripCount(mouth) * depth
        val baseArea = mouth * depth
        if (baseArea <= 1e-12) return 0.0
        return seamArea / baseArea
    }

    /**
     * 形制明细：合法入参才填中间量，非法入参各项置 0。
     * 明细与主结果同源推算，避免两条公式日后各改各的造成下料单与汇总对不上。
     */
    fun detail(input: WinnowerFormInput): WinnowerFormDetail {
        if (validate(input) != FORM_OK) {
            return WinnowerFormDetail(0.0, 0, 0, 0.0, 0.0, 0.0, 0.0)
        }
        val volume = input.mouthWidth * input.depth * input.sideHeight
        return WinnowerFormDetail(
            volumeCm3 = volume,
            baseStripCount = baseStripCount(input.mouthWidth),
            sidePasses = sidePasses(input.sideHeight),
            perimeterCm = perimeterCm(input.mouthWidth, input.depth),
            handleLength = WinnowerFormConst.HANDLE_LEN,
            tiltDegree = WinnowerFormConst.TILT_DEGREE,
            gapRatio = gapRatio(input.mouthWidth, input.depth)
        )
    }

    // 全量校验明细：逐参数返回错误码列表，空表表示全过；便于表单逐字段标红。
    fun checkAll(input: WinnowerFormInput): List<Int> {
        val issues = mutableListOf<Int>()
        val mouthCode = checkMouth(input.mouthWidth)
        if (mouthCode != FORM_OK) issues.add(mouthCode)
        val depthCode = checkDepth(input.depth)
        if (depthCode != FORM_OK) issues.add(depthCode)
        val heightCode = checkHeight(input.sideHeight)
        if (heightCode != FORM_OK) issues.add(heightCode)
        return issues
    }

    /** 箕型档位：按容量落档；边界 2 升归中箕、8 升归大箕（左闭右开），与分阶口径一致。 */
    internal fun bandOf(capacityLiter: Double): SizeBand = when {
        capacityLiter < WinnowerFormConst.BAND_SMALL_LITER -> SizeBand.SMALL
        capacityLiter < WinnowerFormConst.BAND_MID_LITER -> SizeBand.MID
        else -> SizeBand.LARGE
    }

    /**
     * 端重估算（kg）：容量×参考容重。
     * 只算净谷自重，不含篾箕自重；容量非正时记 0，避免出现负端重。
     */
    internal fun grainWeightKg(capacityLiter: Double): Double {
        if (capacityLiter <= 0.0) return 0.0
        return capacityLiter * WinnowerFormConst.GRAIN_BULK_DENSITY
    }

    /**
     * 端握轻便指数：端重/口宽。
     * 指数越低越省力；口宽已由校验保证非零，此处不除零。非法箕形不进本方法。
     */
    internal fun comfortIndex(capacityLiter: Double, mouth: Double): Double {
        if (mouth <= 1e-12) return 0.0
        return grainWeightKg(capacityLiter) / mouth
    }

    /**
     * 两箕对比：容量差与篾长差均以 first 减 second；
     * 布尔位供选配直读，差值供排序；任一箕非法时差值按 0 记，不抛异常。
     */
    fun compare(first: WinnowerFormResult, second: WinnowerFormResult): FormCompare {
        val firstValid = first.code == FORM_OK
        val secondValid = second.code == FORM_OK
        val capacityDelta = if (firstValid && secondValid) first.capacityLiter - second.capacityLiter else 0.0
        val stripDelta = if (firstValid && secondValid) first.stripUsageCm - second.stripUsageCm else 0.0
        return FormCompare(
            firstHoldsMore = capacityDelta > 0.0,
            firstUsesLessStrip = stripDelta < 0.0,
            capacityDelta = capacityDelta,
            stripDelta = stripDelta
        )
    }

    // 便捷重载：三项数值直接入参，内部包成输入对象，便于脚本式调用。
    fun analyze(mouthWidth: Double, depth: Double, sideHeight: Double): WinnowerFormResult =
        analyze(WinnowerFormInput(mouthWidth, depth, sideHeight))
}
