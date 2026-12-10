package io.legado.app.core.host.rodplacestep

/**
 * 分阶主机：纯函数判定落阶与取向；先校验后判定，越界返回错误码对象。
 * 边界归属写死：恰在阈值上的进度归高阶（下一阶）。
 * 理由：达到切换位即记前一阶已完成，临界值不回摆，避免在边界附近反复跳阶；
 * 与阶梯式迟滞口径一致——达标进高阶，未达留低阶。
 */
class RodplacestepHost {

    /** 落阶判定：四段半开区间，闭端点统一归高阶。 */
    fun stageAt(progress: Double): Stage {
        val b = StepLimits.BOUNDARIES
        return when {
            progress < b[0] -> Stage.ZHENG_ZHI
            progress < b[1] -> Stage.XIE_ZHI
            progress < b[2] -> Stage.MAN_WU
            progress < b[3] -> Stage.JIN_WEI
            else -> Stage.QING_PAN
        }
    }

    /** 数位取向：奇位纵筹、偶位绌筹，与算筹纵横相错的古法一致。 */
    fun orientationAtPlace(place: Int): Orientation = Orientation.forPlace(place)

    /** 四档数位切换位清单：返回不可变副本，外部改动不影响内部边界。 */
    fun placeSwitches(): List<Int> = StepLimits.PLACE_SWITCHES.toList()

    /** 是否已在数位切换位：当前数位落在切换清单内即记为换取向。 */
    fun isSwitchPlace(place: Int): Boolean = StepLimits.PLACE_SWITCHES.contains(place)

    /** 已跨过的进度边界：阈值不大于当前进度即记为已跨，含恰好等于的边界。 */
    fun crossedBoundaries(progress: Double): List<Double> =
        StepLimits.BOUNDARIES.filter { it <= progress }

    /** 是否恰好命中某个进度边界；命中则回传该阈值，否则 null。 */
    fun boundaryMatched(progress: Double): Double? =
        StepLimits.BOUNDARIES.firstOrNull { it == progress }

    /** 最近边界：按绝对距离取阈值；空清单回零，保证确定返回。 */
    fun nearestBoundary(progress: Double): Double =
        StepLimits.BOUNDARIES.minByOrNull { kotlin.math.abs(it - progress) } ?: 0.0

    /** 到最近边界的距离：供调度侧判断是否临近换阶，负进度由上层拦截。 */
    fun distanceToBoundary(progress: Double): Double =
        kotlin.math.abs(nearestBoundary(progress) - progress)

    /** 下一阶：末阶之后回末阶，不越界成空阶。 */
    fun nextStage(stage: Stage): Stage =
        Stage.byCode((stage.code + 1).coerceAtMost(Stage.QING_PAN.code))

    /** 上一阶：首阶之前回首阶，不越界成空阶。 */
    fun prevStage(stage: Stage): Stage =
        Stage.byCode((stage.code - 1).coerceAtLeast(Stage.ZHENG_ZHI.code))

    /** 各阶进度带宽：首段起于零，末段止于一，供节奏对照。 */
    fun stageWidths(): List<Double> {
        val b = StepLimits.BOUNDARIES
        val starts = listOf(StepLimits.MIN_PROGRESS) + b
        val ends = b + StepLimits.MAX_PROGRESS
        return starts.zip(ends) { s, e -> e - s }
    }

    /** 数位取向序列：前 n 位按奇偶循环展开，供布算排版预排。 */
    fun orientationSequence(placeCount: Int): List<Orientation> {
        if (placeCount <= 0) return emptyList()
        return (1..placeCount).map { Orientation.forPlace(it) }
    }

    /** 阶内偏移：当前进度在所属带宽内的相对位置，0–1；带宽为零回零。 */
    fun progressOffsetInStage(progress: Double): Double {
        val stage = stageAt(progress)
        val widths = stageWidths()
        val width = widths[stage.code]
        if (width <= 0.0) return 0.0
        val b = StepLimits.BOUNDARIES
        val start = when (stage) {
            Stage.ZHENG_ZHI -> StepLimits.MIN_PROGRESS
            Stage.XIE_ZHI -> b[0]
            Stage.MAN_WU -> b[1]
            Stage.JIN_WEI -> b[2]
            Stage.QING_PAN -> b[3]
        }
        return ((progress - start) / width).coerceIn(0.0, 1.0)
    }

    /** 主入口：先查有限性，再分字段越界，全部通过才落阶判定。 */
    fun classify(input: StepInput): StepResult {
        if (!input.progress.isFinite()) {
            return fail(StepCode.NON_FINITE, "进度含 NaN / 无穷，不参与落阶")
        }
        if (input.progress < StepLimits.MIN_PROGRESS ||
            input.progress > StepLimits.MAX_PROGRESS
        ) {
            return fail(StepCode.BAD_PROGRESS, "进度越界：须在 0.0–1.0")
        }
        if (input.rodsOnBoard < 0) {
            return fail(StepCode.BAD_RODS, "盘上筹数不可为负")
        }
        if (input.place < StepLimits.MIN_PLACE || input.place > StepLimits.MAX_PLACE) {
            return fail(StepCode.BAD_PLACE, "数位越界：须在 1–36 之间")
        }
        val stage = stageAt(input.progress)
        val orientation = orientationAtPlace(input.place)
        val matched = boundaryMatched(input.progress)
        val crossed = crossedBoundaries(input.progress)
        return StepResult(
            ok = true,
            code = StepCode.OK,
            stage = stage,
            stageIndex = stage.code,
            orientation = orientation,
            boundaryMatched = matched,
            crossedBoundaries = crossed,
            message = "落阶：${stage.label} · ${orientation.label}"
        )
    }

    /** 是否末阶（清盘）：供收尾流程判断可否收筹。 */
    fun isLastStage(result: StepResult): Boolean = result.stage == Stage.QING_PAN

    /** 相邻阶号差：同阶为零，跨档为一，供横向对比判定跳阶幅度。 */
    fun stageGap(from: Stage, to: Stage): Int = to.code - from.code

    /** 分档说明：把阈值归属理由落成可读注记，供界面与验收对照。 */
    fun boundaryNote(): String = "阈值 0.20/0.40/0.65/0.90 恰值归高阶，达标即进，临界不回摆"

    /** 阶起始进度：各阶带宽左端点，供阶内偏移与节奏对照。 */
    fun stageStart(stage: Stage): Double {
        val b = StepLimits.BOUNDARIES
        return when (stage) {
            Stage.ZHENG_ZHI -> StepLimits.MIN_PROGRESS
            Stage.XIE_ZHI -> b[0]
            Stage.MAN_WU -> b[1]
            Stage.JIN_WEI -> b[2]
            Stage.QING_PAN -> b[3]
        }
    }

    /** 阶结束进度：各阶带宽右端点，末段止于一。 */
    fun stageEnd(stage: Stage): Double {
        val b = StepLimits.BOUNDARIES
        return when (stage) {
            Stage.ZHENG_ZHI -> b[0]
            Stage.XIE_ZHI -> b[1]
            Stage.MAN_WU -> b[2]
            Stage.JIN_WEI -> b[3]
            Stage.QING_PAN -> StepLimits.MAX_PROGRESS
        }
    }

    /** 阶号反查标签：越界号回正置名，保证确定字符串。 */
    fun stageLabel(code: Int): String = Stage.byCode(code).label

    /** 取向标签：纵 / 绌两类中文注记。 */
    fun orientationLabel(orientation: Orientation): String = orientation.label

    /** 结果可读摘要：阶名、取向与跨档数拼成一行，供日志与界面注记。 */
    fun describeResult(result: StepResult): String =
        "${result.stage.label} · ${result.orientation.label} · 跨档 ${result.crossedBoundaries.size}"

    /** 是否首阶：正置用于起步流程判断。 */
    fun isFirstStage(stage: Stage): Boolean = stage == Stage.ZHENG_ZHI

    /** 阶总数：固定五阶，供进度条分段刻度对照。 */
    fun stageCountTotal(): Int = Stage.entries.size

    /** 数位取向摘要：按数位给「纵筹 / 绌筹」注记，供排布说明直接取用。 */
    fun placeOrientationLabel(place: Int): String =
        orientationAtPlace(place).label

    /** 越界兜底：落阶回正置、取向回纵筹，跨档清单为空确定对象。 */
    private fun fail(code: Int, message: String): StepResult = StepResult(
        ok = false,
        code = code,
        stage = Stage.ZHENG_ZHI,
        stageIndex = Stage.ZHENG_ZHI.code,
        orientation = Orientation.ZONG,
        boundaryMatched = null,
        crossedBoundaries = emptyList(),
        message = message
    )
}
