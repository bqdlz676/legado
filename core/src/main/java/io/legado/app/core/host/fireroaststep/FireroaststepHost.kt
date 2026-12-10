package io.legado.app.core.host.fireroaststep

import kotlin.math.max

/**
 * 火候分阶判定宿主。
 * 边界归属写死为「归低阶」：温度恰等于边界值时，归入上一道（较低温）工序。
 * 理由：边界温度是上一阶的收尾温度，工艺上到温即转，触及边界即视为该阶完成；
 * 若归高阶，会在边界处重复升阶，与焙坊"到温转下一焙"的操作习惯不符。
 */
class FireroaststepHost {

    /** 主入口：按炉温落阶；非法输入返回带错误码的确定对象，不抛异常。
     *  先做有限性与下限预校验再取阶，避免 NaN/无穷参与边界比较而误判越界。 */
    fun resolve(temperatureC: Double): FireroaststepResult {
        val pre = precheck(temperatureC)
        if (pre != FireroaststepConst.OK) {
            return fail(temperatureC, pre)
        }
        // 注意比较顺序：先判 ≤ 低边界，命中即归低阶；
        // 恰等于 30/80/120/150 的样本因此落在摊青/杀青/初焙/复焙，而不是高阶。
        val stage = when {
            temperatureC <= FireroaststepConst.BOUNDARY_SPREAD_FIX ->
                FireroaststepStage.SPREAD
            temperatureC <= FireroaststepConst.BOUNDARY_FIX_FIRST ->
                FireroaststepStage.FIX
            temperatureC <= FireroaststepConst.BOUNDARY_FIRST_SECOND ->
                FireroaststepStage.FIRST_ROAST
            temperatureC <= FireroaststepConst.BOUNDARY_SECOND_DRY ->
                FireroaststepStage.SECOND_ROAST
            else -> FireroaststepStage.DRY
        }
        val boundary = boundaryOf(stage, temperatureC)
        val gap = gapToNext(stage, temperatureC)
        return FireroaststepResult(
            temperatureC = temperatureC,
            stageCode = stage.code,
            stageLabel = stage.label,
            matchedBoundary = boundary,
            suggestedMinutes = stage.suggestedMinutes,
            gapToNextC = gap,
            errorCode = FireroaststepConst.OK,
            message = "OK"
        )
    }

    /**
     * 阶序推进：从当前阶走到下一阶；已在足干阶则封顶不再升，非法阶返回 -1。
     * 适用条件：调用方已持有合法阶码；推进只改阶序，不反推温度。
     */
    fun advance(stageCode: Int): Int {
        val current = FireroaststepStage.byCode(stageCode) ?: return FireroaststepConst.STAGE_INVALID
        return if (current == FireroaststepStage.DRY) {
            FireroaststepStage.DRY.code
        } else {
            current.code + 1
        }
    }

    /** 判断温度是否恰落在四档边界之一；NaN 不算边界。 */
    fun isBoundary(temperatureC: Double): Boolean {
        if (!temperatureC.isFinite()) return false
        return temperatureC == FireroaststepConst.BOUNDARY_SPREAD_FIX ||
            temperatureC == FireroaststepConst.BOUNDARY_FIX_FIRST ||
            temperatureC == FireroaststepConst.BOUNDARY_FIRST_SECOND ||
            temperatureC == FireroaststepConst.BOUNDARY_SECOND_DRY
    }

    /** 取某阶参考时长；非法阶返回 0，不抛异常。 */
    fun durationFor(stageCode: Int): Int =
        FireroaststepStage.byCode(stageCode)?.suggestedMinutes ?: 0

    /**
     * 预校验：有限性先于区间；非有限数与边界比较不可靠，先挡下避免误判越界。
     * 返回错误码，供录入侧即时提示，不出量值。
     */
    fun precheck(temperatureC: Double): Int {
        if (!temperatureC.isFinite()) return FireroaststepConst.ERR_NOT_FINITE
        if (temperatureC < FireroaststepConst.TEMP_MIN_C) return FireroaststepConst.ERR_TEMP_OUT
        return FireroaststepConst.OK
    }

    /**
     * 生成可读注记一行：工序、炉温、参考时长、距转阶温差。
     * 适用条件：errorCode 为正常；失败记录直接取 message。
     */
    fun describe(result: FireroaststepResult): String {
        if (result.errorCode != FireroaststepConst.OK) return result.message
        return "${result.stageLabel}｜炉温 ${"%.1f".format(result.temperatureC)}℃｜" +
            "参考 ${result.suggestedMinutes} 分钟｜距转阶 ${"%.1f".format(result.gapToNextC)}℃"
    }

    /** 是否到达本阶收尾温度：恰等于本阶上沿边界即视为可转阶。 */
    fun isFinishedLine(result: FireroaststepResult): Boolean {
        if (result.errorCode != FireroaststepConst.OK) return false
        return isBoundary(result.temperatureC)
    }

    /**
     * 记录样本贴近的边界：边界值样本记自身；区间内样本记该阶上沿边界，
     * 足干阶上沿不存在，回记最后一道边界，便于图表对齐。
     */
    private fun boundaryOf(stage: FireroaststepStage, temperatureC: Double): Double {
        if (isBoundary(temperatureC)) return temperatureC
        return when (stage) {
            FireroaststepStage.SPREAD -> FireroaststepConst.BOUNDARY_SPREAD_FIX
            FireroaststepStage.FIX -> FireroaststepConst.BOUNDARY_FIX_FIRST
            FireroaststepStage.FIRST_ROAST -> FireroaststepConst.BOUNDARY_FIRST_SECOND
            FireroaststepStage.SECOND_ROAST -> FireroaststepConst.BOUNDARY_SECOND_DRY
            FireroaststepStage.DRY -> FireroaststepConst.BOUNDARY_SECOND_DRY
        }
    }

    /** 距下一阶上沿的温差；足干阶无上沿，记到最后一道边界，温差不取负。 */
    private fun gapToNext(stage: FireroaststepStage, temperatureC: Double): Double {
        val upper = boundaryOf(stage, temperatureC)
        return max(0.0, upper - temperatureC)
    }

    /** 五阶顺序码表，供排产与图表横轴对齐；顺序即工艺先后。 */
    fun orderedStageCodes(): List<Int> = FireroaststepStage.values().map { it.code }

    /** 阶码反查标签；非法阶返回空串，不抛异常。 */
    fun stageLabelOf(stageCode: Int): String =
        FireroaststepStage.byCode(stageCode)?.label ?: ""

    /** 是否处于冷段（≤80℃）：摊青与杀青前期，火力温和。 */
    fun isColdStage(result: FireroaststepResult): Boolean {
        if (result.errorCode != FireroaststepConst.OK) return false
        return result.temperatureC <= FireroaststepConst.COLD_LIMIT_C
    }

    /** 是否处于热段（>120℃）：复焙后期与足干，火力透骨。 */
    fun isHotStage(result: FireroaststepResult): Boolean {
        if (result.errorCode != FireroaststepConst.OK) return false
        return result.temperatureC > FireroaststepConst.HOT_LIMIT_C
    }

    /** 距转阶温差只读出口；失败记录记 0。 */
    fun gapToNextOf(result: FireroaststepResult): Double =
        if (result.errorCode == FireroaststepConst.OK) result.gapToNextC else 0.0

    /**
     * 取某阶温度上下沿(闭区间)；非法阶返回 0..0。
     * 边界归低阶，区间上沿即该阶收尾温度，与 resolve 判定口径一致。
     */
    fun bandOf(stageCode: Int): Pair<Double, Double> = when (FireroaststepStage.byCode(stageCode)) {
        FireroaststepStage.SPREAD -> Double.NEGATIVE_INFINITY to FireroaststepConst.BOUNDARY_SPREAD_FIX
        FireroaststepStage.FIX -> FireroaststepConst.BOUNDARY_SPREAD_FIX to FireroaststepConst.BOUNDARY_FIX_FIRST
        FireroaststepStage.FIRST_ROAST -> FireroaststepConst.BOUNDARY_FIX_FIRST to FireroaststepConst.BOUNDARY_FIRST_SECOND
        FireroaststepStage.SECOND_ROAST -> FireroaststepConst.BOUNDARY_FIRST_SECOND to FireroaststepConst.BOUNDARY_SECOND_DRY
        FireroaststepStage.DRY -> FireroaststepConst.BOUNDARY_SECOND_DRY to Double.POSITIVE_INFINITY
        null -> 0.0 to 0.0
    }

    /** 温度是否落在指定阶区间内；非法阶返回 false。 */
    fun isInBand(stageCode: Int, temperatureC: Double): Boolean {
        if (!temperatureC.isFinite()) return false
        val (low, high) = bandOf(stageCode)
        return temperatureC > low && temperatureC <= high
    }

    /** 失败出口：阶码置 -1，标签为空，不抛异常。 */
    private fun fail(temperatureC: Double, errorCode: Int): FireroaststepResult {
        val message = when (errorCode) {
            FireroaststepConst.ERR_NOT_FINITE -> "温度含 NaN 或 Infinity"
            FireroaststepConst.ERR_TEMP_OUT -> "温度低于物理下限"
            else -> "未知错误"
        }
        return FireroaststepResult(
            temperatureC = temperatureC,
            stageCode = FireroaststepConst.STAGE_INVALID,
            stageLabel = "",
            matchedBoundary = 0.0,
            suggestedMinutes = 0,
            gapToNextC = 0.0,
            errorCode = errorCode,
            message = message
        )
    }
}
