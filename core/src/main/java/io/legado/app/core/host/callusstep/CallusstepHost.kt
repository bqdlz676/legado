package io.legado.app.core.host.callusstep

/**
 * 笔力五阶裁决器：纯函数落阶，不抛异常。
 * 非法分数归错误码并返回未定档对象；边界等值归属由模型层常量写死。
 */
class CallusstepHost {

    /** 校验：先判非有限，再判区间；越界分数不落任何一阶，避免把负值算成飞白。 */
    fun validate(input: CallusStepInput): Int {
        if (!input.forceScore.isFinite()) {
            return CallusStepCode.ERR_NONFINITE
        }
        if (input.forceScore < CallusStepBoundary.MIN_FORCE ||
            input.forceScore > CallusStepBoundary.MAX_FORCE
        ) {
            return CallusStepCode.ERR_RANGE
        }
        return CallusStepCode.OK
    }

    /** 边界识别：正落在四条内边界或上下端点上记为边界落阶，供统计与提示区分。 */
    fun isBoundary(force: Double): Boolean {
        return force == CallusStepBoundary.EDGE_TWO ||
            force == CallusStepBoundary.EDGE_FOUR ||
            force == CallusStepBoundary.EDGE_SIX ||
            force == CallusStepBoundary.EDGE_EIGHT ||
            force == CallusStepBoundary.MIN_FORCE ||
            force == CallusStepBoundary.MAX_FORCE
    }

    /** 阶归属：按枚举顺序找首个覆盖区间；等值归属已由 covers 的左闭右开写死。 */
    fun stageOf(force: Double): CallusStepStage {
        return CallusStepStage.values().firstOrNull { it.covers(force) }
            ?: CallusStepStage.FEI
    }

    /** 主落阶入口：校验通过才落阶；失败返回未定档结果，rank 记 0，不碰枚举默认值。 */
    fun classify(input: CallusStepInput): CallusStepResult {
        val code = validate(input)
        if (code != CallusStepCode.OK) {
            return CallusStepResult(
                stageLabel = "未定档",
                rank = 0,
                motionWord = "无",
                onBoundary = false,
                errorCode = code,
                message = explain(code)
            )
        }
        val stage = stageOf(input.forceScore)
        return CallusStepResult(
            stageLabel = stage.label,
            rank = stage.rank,
            motionWord = stage.motion,
            onBoundary = isBoundary(input.forceScore),
            errorCode = code,
            message = "ok"
        )
    }

    /** 阶间过渡描述：从重到轻或从轻到重给一条短句；同阶记平笔，非法输入给兜底句。 */
    fun transition(from: CallusStepStage, to: CallusStepStage): String {
        return when {
            from == to -> "平笔${from.label}"
            to.rank > from.rank -> "按笔由${from.label}入${to.label}"
            else -> "提笔由${from.label}入${to.label}"
        }
    }

    /** 相邻重阶：沿阶序表找上一阶；已是顿阶返空，由调用方兜底文案。 */
    fun heavierNeighbor(stage: CallusStepStage): CallusStepStage? {
        val ordered = CallusStepTable.ordered()
        val index = ordered.indexOf(stage)
        return if (index <= 0) null else ordered[index - 1]
    }

    /** 相邻轻阶：沿阶序表找下一阶；已是飞阶返空，由调用方兜底文案。 */
    fun lighterNeighbor(stage: CallusStepStage): CallusStepStage? {
        val ordered = CallusStepTable.ordered()
        val index = ordered.indexOf(stage)
        return if (index < 0 || index >= ordered.size - 1) null else ordered[index + 1]
    }

    /** 阶名比较：按排名从重到轻排序用；同分按枚举序兜底，保证比较结果确定。 */
    fun compareRank(a: CallusStepStage, b: CallusStepStage): Int {
        return a.rank.compareTo(b.rank)
    }

    /** 合法区间判定：供上层入口先做粗筛；非有限值直接判不合法。 */
    fun forceInRange(force: Double): Boolean {
        return force.isFinite() &&
            force >= CallusStepBoundary.MIN_FORCE &&
            force <= CallusStepBoundary.MAX_FORCE
    }

    /** 动作短句：落阶后给「顿按」这类两字词；非法分数返未定档动作。 */
    fun pressureWord(result: CallusStepResult): String {
        if (result.errorCode != CallusStepCode.OK) {
            return "无动作"
        }
        return "${result.stageLabel}${result.motionWord}"
    }

    /** 错误码文案：每条码给确定短句，非法路径也有可读说明。 */
    fun explain(code: Int): String = when (code) {
        CallusStepCode.ERR_NONFINITE -> "笔力分数非有限值"
        CallusStepCode.ERR_RANGE -> "笔力分数超出0到100区间"
        CallusStepCode.OK -> "正常"
        else -> "未知错误码"
    }

    /** 边界归属对照：返回每条边界值与其归属阶段，供测试与上层文案直接取用。 */
    fun boundaryTable(): List<Pair<Double, String>> {
        return listOf(
            CallusStepBoundary.EDGE_TWO to CallusStepStage.ZOU.label,
            CallusStepBoundary.EDGE_FOUR to CallusStepStage.XING.label,
            CallusStepBoundary.EDGE_SIX to CallusStepStage.ZHU.label,
            CallusStepBoundary.EDGE_EIGHT to CallusStepStage.DUN.label,
            CallusStepBoundary.MAX_FORCE to CallusStepStage.DUN.label,
            CallusStepBoundary.MIN_FORCE to CallusStepStage.FEI.label
        )
    }

    /** 边界归属映射：边界值到阶段文案的字典形态，上层按键取词不必再遍历列表。 */
    fun attributionMap(): Map<Double, String> {
        return boundaryTable().associate { it.first to it.second }
    }

    /** 全阶序列：从重到轻导出，供刻度条或图例一次性铺开五阶。 */
    fun allStages(): List<CallusStepStage> {
        return CallusStepTable.ordered()
    }

    /** 阶文案直取：内部落阶后只回标签；非法分数返未定档，不抛异常。 */
    fun stageLabelOf(force: Double): String {
        return classify(CallusStepInput(force)).stageLabel
    }

    /** 阶排名直取：落阶后回排名编号；非法输入排名记 0，与结果口径一致。 */
    fun rankOf(force: Double): Int {
        return classify(CallusStepInput(force)).rank
    }
}
