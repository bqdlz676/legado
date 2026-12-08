package io.legado.app.core.host.ringcaststep

import kotlin.math.abs

/**
 * 铸环分阶 Host。
 * 边界归属写死：左闭右开，恰在边界值时归入上方（温度更高）一阶。
 * 理由：测温仪存在正负误差，贴边时按更热工况判定可及时升炉备料；
 * 若向下归阶，刚过熔点的料会被误判为未化，延误浇铸。
 * 适用条件：炉温单位摄氏度；非法读数以错误码回退，不抛异常、不除零。
 */
object RingcastStepHost {

    /**
     * 量程校验：先 NaN 后绝对量程，返回 STEP_OK 或错误码。
     * 与落阶判定分开，避免错误码与阶码共用 0/1 造成归属混淆。
     */
    fun validate(tempC: Double): Int {
        if (tempC.isNaN()) {
            return STEP_ERR_NAN
        }
        if (tempC < TEMP_MIN || tempC > TEMP_MAX) {
            return STEP_ERR_RANGE
        }
        return STEP_OK
    }

    /**
     * 炉温落阶主判定（调用前须先 validate 通过）。
     * 四档边界逐段收窄，每段均为左闭右开，边界值由上方一阶承接。
     */
    fun classify(tempC: Double): Int {
        return when {
            tempC < BOUNDARY_B1 -> STAGE_MOLD
            tempC < BOUNDARY_B2 -> STAGE_MELT
            tempC < BOUNDARY_B3 -> STAGE_POUR
            tempC < BOUNDARY_B4 -> STAGE_CHASE
            else -> STAGE_FIT
        }
    }

    /** 阶码转中文名；未登记码值归为未知阶，避免界面出现空名。 */
    fun stageName(code: Int): String {
        return when (code) {
            STAGE_MOLD -> "制范"
            STAGE_MELT -> "化铜"
            STAGE_POUR -> "浇铸"
            STAGE_CHASE -> "錾纹"
            STAGE_FIT -> "上环"
            else -> "未知阶"
        }
    }

    /**
     * 各阶温度窗口（低, 高）。窗口与 classify 的分段严格对应；
     * 首阶下限取量程下限，末阶上限取量程上限，仅作展示用，不参与落阶。
     */
    fun window(code: Int): Pair<Double, Double> {
        return when (code) {
            STAGE_MOLD -> TEMP_MIN to BOUNDARY_B1
            STAGE_MELT -> BOUNDARY_B1 to BOUNDARY_B2
            STAGE_POUR -> BOUNDARY_B2 to BOUNDARY_B3
            STAGE_CHASE -> BOUNDARY_B3 to BOUNDARY_B4
            STAGE_FIT -> BOUNDARY_B4 to TEMP_MAX
            else -> 0.0 to 0.0
        }
    }

    /**
     * 距下一阶上边界的温差（摄氏度）：正值表示尚在本阶区间内；
     * 末阶无上边界，回距量程上限的温差；非法阶码回 0。
     */
    fun deltaToNext(tempC: Double, code: Int): Double {
        val (_, high) = window(code)
        if (high <= 0.0) {
            return 0.0
        }
        return high - tempC
    }

    /** 是否贴边：炉温与任一四档边界的距离在容差内即记贴边，提示准备换阶。 */
    fun isAtBoundary(tempC: Double): Boolean {
        if (tempC.isNaN()) {
            return false
        }
        val boundaries = listOf(BOUNDARY_B1, BOUNDARY_B2, BOUNDARY_B3, BOUNDARY_B4)
        for (b in boundaries) {
            if (abs(tempC - b) <= BOUNDARY_TOLERANCE) {
                return true
            }
        }
        return false
    }

    /** 错误码转备注；未登记码值归为未知错误。 */
    fun noteOf(status: Int): String {
        return when (status) {
            STEP_OK -> "落阶成功"
            STEP_ERR_NAN -> "炉温读数缺失（NaN），需复检仪表"
            STEP_ERR_RANGE -> "炉温超出量程，判为仪表异常"
            else -> "未知落阶错误"
        }
    }

    /** 主入口：先校验再落阶；失败时阶码记 -1、数值回 0，批次号原样留档。 */
    fun evaluate(input: RingcastStepInput): RingcastStepResult {
        val status = validate(input.tempC)
        if (status != STEP_OK) {
            return RingcastStepResult(
                status = status,
                stageCode = -1,
                stageName = "未知阶",
                tempC = input.tempC,
                windowLow = 0.0,
                windowHigh = 0.0,
                deltaToNext = 0.0,
                batchId = input.batchId,
                note = noteOf(status)
            )
        }
        val code = classify(input.tempC)
        val (low, high) = window(code)
        return RingcastStepResult(
            status = STEP_OK,
            stageCode = code,
            stageName = stageName(code),
            tempC = input.tempC,
            windowLow = low,
            windowHigh = high,
            deltaToNext = deltaToNext(input.tempC, code),
            batchId = input.batchId,
            note = noteOf(STEP_OK)
        )
    }

    /** 便捷重载：直接传炉温，批次号留空。 */
    fun evaluate(tempC: Double): RingcastStepResult {
        return evaluate(RingcastStepInput(tempC, ""))
    }

    /** 合法判定：供统计层分流，避免重复做量程判断。 */
    fun isValid(result: RingcastStepResult): Boolean {
        return result.status == STEP_OK
    }

    /** 两炉温是否落同一阶：用于等值归属与批次稳定性核对。 */
    fun sameStage(a: Double, b: Double): Boolean {
        if (validate(a) != STEP_OK || validate(b) != STEP_OK) {
            return false
        }
        return classify(a) == classify(b)
    }

    /** 工序次序：阶码本身即工艺先后次序；未知阶回 -1，供顺序比较与回跳统计。 */
    fun stageOrder(code: Int): Int {
        return if (code in STAGE_MOLD..STAGE_FIT) code else -1
    }

    /** 下一阶码：末阶或未知阶回 -1，表示无后续工序，避免越界取阶名。 */
    fun nextStage(code: Int): Int {
        return if (code in STAGE_MOLD until STAGE_FIT) code + 1 else -1
    }

    /** 上一阶码：首阶或未知阶回 -1，表示无前序工序，供回炉追溯。 */
    fun prevStage(code: Int): Int {
        return if (code in (STAGE_MOLD + 1)..STAGE_FIT) code - 1 else -1
    }

    /** 是否正向推进：to 须为 from 的紧邻下一阶；同阶不算推进，回跳记假。 */
    fun isForward(from: Int, to: Int): Boolean {
        return nextStage(from) == to
    }

    /** 阶别温度窗口跨度（摄氏度）：高减低；未知阶回 0，供各阶保温时长估算。 */
    fun windowSpan(code: Int): Double {
        val (low, high) = window(code)
        return if (high <= 0.0) 0.0 else high - low
    }

    /** 炉温是否落在指定阶窗口内：用于复核落阶结果与窗口标注是否一致。 */
    fun tempInWindow(tempC: Double, code: Int): Boolean {
        if (validate(tempC) != STEP_OK) {
            return false
        }
        val (low, high) = window(code)
        return tempC >= low && tempC < high
    }

    /** 按序号取边界值：序号 0–3 对应 B1–B4；越序回 NaN，由调用方判废。 */
    fun boundaryAt(index: Int): Double {
        return when (index) {
            0 -> BOUNDARY_B1
            1 -> BOUNDARY_B2
            2 -> BOUNDARY_B3
            3 -> BOUNDARY_B4
            else -> Double.NaN
        }
    }
}
