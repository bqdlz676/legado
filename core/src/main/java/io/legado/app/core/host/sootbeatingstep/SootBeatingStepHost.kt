package io.legado.app.core.host.sootbeatingstep

/**
 * 捶墨分阶 Host：按累计捶打次数把批次落定到五道工序之一。
 *
 * 四档边界与归属（写死，不随批次浮动）：
 * - 0 锤：归烧烟（低阶）。理由：尚未落锤，工序仍停在烧烟备料阶段，
 *   不能因为填了批次记录就算进和胶。
 * - 20 锤：归捶打（高阶）。理由：古法以捶遍计功，满二十锤才算烟胶正式开捶；
 *   不足二十次留在和胶阶段继续拌和。
 * - 80 锤：归入模（高阶）。理由：捶打至八十次烟胶融合度达标，方可入模；
 *   未足八十次继续捶打，不提前压模。
 * - 200 锤：归晾墨（高阶）。理由：累计满二百次视为出模，进入静置晾墨；
 *   此前仍记为入模阶段，避免把未定型坯体计入阴干。
 *
 * 非法入参一律返回 [StepResult.Fail]，不抛异常、不返回 null。
 */
class SootBeatingStepHost {

    /**
     * 判定入口：接收记录对象，返回分阶封装结果。
     * 适用条件：[BeatingRecord.hits] 可能为任意整数，含负值；
     * 负值在此截获并返回错误码，不进入阶段比较。
     */
    fun classify(record: BeatingRecord): StepResult {
        if (!record.isNonNegative()) {
            return StepResult.Fail(
                StepErrorCode.NEGATIVE_HITS,
                "捶打次数为负（${record.hits}），属于录入笔误，退回校核"
            )
        }
        val stage = stageForHits(record.hits)
        val info = StageInfo(stage = stage, hits = record.hits, order = stage.order)
        return StepResult.Ok(info = info, record = record)
    }

    /**
     * 便捷入口：只传次数，批次注记留空串。
     * 为什么保留整数重载：工序录入多为逐笔记锤数，省去构造记录的样板。
     */
    fun classify(hits: Int): StepResult =
        classify(BeatingRecord(hits, ""))

    /**
     * 核心落阶规则：边界归属见类注释。
     * 仅在次数非负时调用；本函数不做二次合法性校验。
     */
    private fun stageForHits(hits: Int): BeatingStage = when {
        hits == 0 -> BeatingStage.SOOT_BURNING
        hits < BEATING_MIN_HITS -> BeatingStage.GLUE_MIXING
        hits < MOLDING_MIN_HITS -> BeatingStage.BEATING
        hits < DRYING_MIN_HITS -> BeatingStage.MOLDING
        else -> BeatingStage.DRYING
    }

    /**
     * 取阶段工序序号，供进度条与排序使用。
     * 适用条件：传入已判定成功的阶段；序号含义见 [BeatingStage.order]。
     */
    fun orderOf(stage: BeatingStage): Int = stage.order

    /**
     * 各阶段进入所需的最低捶打次数。
     * 烧烟为 0；和胶 1；捶打 20；入模 80；晾墨 200。
     * 为什么单独暴露阈值：统计与进度提示需要回答“还差多少锤转阶”。
     */
    fun thresholdOf(stage: BeatingStage): Int = when (stage) {
        BeatingStage.SOOT_BURNING -> 0
        BeatingStage.GLUE_MIXING -> GLUE_MIN_HITS
        BeatingStage.BEATING -> BEATING_MIN_HITS
        BeatingStage.MOLDING -> MOLDING_MIN_HITS
        BeatingStage.DRYING -> DRYING_MIN_HITS
    }

    /**
     * 距下一阶还差的捶打次数；已到末阶返回 0。
     * 适用条件：传入合法记录；负值记录先走失败分支，不调用本函数。
     */
    fun hitsToNextStage(record: BeatingRecord): Int {
        if (record.hits < 0) {
            return 0
        }
        val current = stageForHits(record.hits)
        if (current.isFinal()) {
            return 0
        }
        val nextThreshold = thresholdOf(current.next())
        return (nextThreshold - record.hits).coerceAtLeast(0)
    }

    /**
     * 次数是否恰好落在四档边界之一上。
     * 为什么需要边界标记：台账要区分“刚达标”与“档内中段”，
     * 边界批次通常是工序交接点，需要单独留痕。
     */
    fun isBoundary(hits: Int): Boolean = when (hits) {
        GLUE_MIN_HITS, BEATING_MIN_HITS, MOLDING_MIN_HITS, DRYING_MIN_HITS -> true
        else -> false
    }

    /**
     * 生成阶段中文注记：阶段名、次数与距下一阶差额。
     * 适用条件：合法记录；注记只作留档，不回写原始记录。
     */
    fun describe(record: BeatingRecord): String {
        val result = classify(record)
        if (result is StepResult.Fail) {
            return (result as StepResult.Fail).reason
        }
        val ok = result as StepResult.Ok
        val remain = hitsToNextStage(record)
        return "${ok.info.stage.label}阶段，累计 ${record.hits} 锤，距下一阶 ${remain} 锤"
    }

    /**
     * 判断两笔记录是否处于同一阶段。
     * 为什么在 Host 内比较而不暴露判定细节：阶段边界规则集中在此处，
     * 上层只需要同阶/异阶结论，避免各自实现一遍临界比较。
     */
    fun sameStage(first: BeatingRecord, second: BeatingRecord): Boolean {
        val a = classify(first)
        val b = classify(second)
        return a is StepResult.Ok && b is StepResult.Ok && a.info.stage == b.info.stage
    }

    /**
     * 两阶段先后比较：靠前返回负，同阶返回 0，靠后返回正。
     * 为什么不直接暴露序号相减：比较语义封装在 Host，上层只取方向。
     */
    fun compareStage(first: BeatingStage, second: BeatingStage): Int =
        first.order.compareTo(second.order)

    /** 记录是否已到末阶晾墨；非法记录按未到末阶处理 */
    fun isFinalStage(record: BeatingRecord): Boolean {
        val result = classify(record)
        return result is StepResult.Ok && result.info.stage.isFinal()
    }

    /**
     * 四档边界清单：按锤数升序排列，连接相邻两阶。
     * 边界归属写死在清单中，与类注释口径一致，供台账逐条复核。
     */
    fun boundaries(): List<StepBoundary> = listOf(
        StepBoundary(GLUE_MIN_HITS, BeatingStage.SOOT_BURNING, BeatingStage.GLUE_MIXING),
        StepBoundary(BEATING_MIN_HITS, BeatingStage.GLUE_MIXING, BeatingStage.BEATING),
        StepBoundary(MOLDING_MIN_HITS, BeatingStage.BEATING, BeatingStage.MOLDING),
        StepBoundary(DRYING_MIN_HITS, BeatingStage.MOLDING, BeatingStage.DRYING)
    )

    /**
     * 阶段对应的锤数闭区间。
     * 烧烟仅 0 锤；和胶 1–19；捶打 20–79；入模 80–199；晾墨 200 起。
     * 适用条件：区间仅作注记展示，落阶仍以 [classify] 口径为准。
     */
    fun hitsRange(stage: BeatingStage): IntRange = when (stage) {
        BeatingStage.SOOT_BURNING -> 0 until GLUE_MIN_HITS
        BeatingStage.GLUE_MIXING -> GLUE_MIN_HITS until BEATING_MIN_HITS
        BeatingStage.BEATING -> BEATING_MIN_HITS until MOLDING_MIN_HITS
        BeatingStage.MOLDING -> MOLDING_MIN_HITS until DRYING_MIN_HITS
        BeatingStage.DRYING -> DRYING_MIN_HITS..Int.MAX_VALUE
    }

    /** 阶段中文名直取，避免上层自行拼枚举文案 */
    fun labelOf(stage: BeatingStage): String = stage.label

    /**
     * 记录当前阶段的下一阶；末阶返回自身。
     * 非法记录按烧烟的下一阶处理，调用方应先看判定结果。
     */
    fun nextStageAfter(record: BeatingRecord): BeatingStage {
        val result = classify(record)
        return if (result is StepResult.Ok) result.info.stage.next() else BeatingStage.GLUE_MIXING
    }

    /** 批次注记直取；空注记由模型回退为固定标记 */
    fun recordNote(record: BeatingRecord): String = record.noteOrFallback()

    /** 批次是否可参与统计：次数非负才入列，负值退回校核 */
    fun countable(record: BeatingRecord): Boolean = record.isNonNegative()

    /** 次数落阶后的中文标签：阶段名加次数；非法次数回传错误说明 */
    fun stageLabelOf(hits: Int): String {
        val result = classify(hits)
        if (result is StepResult.Fail) {
            return (result as StepResult.Fail).reason
        }
        val ok = result as StepResult.Ok
        return "${ok.info.label()}·${hits}锤"
    }

    companion object {
        /** 和胶档下限（锤）：达到此值进入和胶；0 锤仍属烧烟 */
        const val GLUE_MIN_HITS = 1

        /** 捶打档下限（锤）：恰为 20 归捶打高阶，见类注释归属理由 */
        const val BEATING_MIN_HITS = 20

        /** 入模档下限（锤）：恰为 80 归入模高阶，见类注释归属理由 */
        const val MOLDING_MIN_HITS = 80

        /** 晾墨档下限（锤）：恰为 200 归晾墨高阶，见类注释归属理由 */
        const val DRYING_MIN_HITS = 200
    }
}
