package io.legado.app.core.host.blowpipestep

/**
 * 吹制分阶判定宿主。
 * 主线：温度进 → 有限性与区间校验 → 五阶落阶 + 退火四档切片 → 不可变快照出。
 * 纯函数迁移器：同一温度重复调用结果一致，不持有跨调用可变外部状态。
 */
class BlowpipestepHost {

    private val stats = BlowpipestepStats()

    /** 只读累计计数快照；外部拿到的是不可变统计对象，拿不到宿主内部可变引用，计数不可反向改动。 */
    val snapshot: BlowpipestepStats
        get() = stats

    /**
     * 温度落阶主入口。
     * 校验顺序：NaN → 无穷 → 低于绝对零度 → 高于可行上限；
     * 每一步只报最先命中的错误码。
     */
    fun evaluate(input: StepInput): StepResult {
        stats.recordEvent()
        val temp = input.tempC

        if (temp.isNaN()) {
            return fail(StepCode.ERR_NAN, "温度为 NaN", true)
        }
        if (!temp.isFinite()) {
            return fail(StepCode.ERR_INF, "温度为无穷大", true)
        }
        if (temp < StepBounds.TEMP_MIN) {
            return fail(StepCode.ERR_TOO_LOW, "温度低于绝对零度", false)
        }
        if (temp > StepBounds.TEMP_MAX) {
            return fail(StepCode.ERR_TOO_HIGH, "温度高于可行上限", false)
        }

        val stagePair = determineStage(temp)
        val band = determineAnnealBand(temp)
        stats.recordValid(stagePair.first, band, stagePair.second)
        return StepResult(
            StepCode.OK.code,
            "落阶完成",
            stagePair.first.index,
            stagePair.first.label,
            band.index,
            band.label,
            stagePair.second,
            true
        )
    }

    /**
     * 五阶落阶：左闭右开，边界值归入高阶。
     * 归属理由：炉温是门槛式条件——达到门槛即视为具备该阶作业温度，
     * 临界温度不留在低阶待温；因此区间下界含、上界不含，恰在边界按高阶计。
     */
    private fun determineStage(temp: Double): Pair<StepStage, Boolean> {
        val boundaryHit = temp == StepBounds.B_BATCH_MELT ||
            temp == StepBounds.B_MELT_GATHER ||
            temp == StepBounds.B_GATHER_BLOW ||
            temp == StepBounds.B_BLOW_ANNEAL
        val stage = when {
            temp < StepBounds.B_BATCH_MELT -> StepStage.BATCH
            temp < StepBounds.B_MELT_GATHER -> StepStage.MELT
            temp < StepBounds.B_GATHER_BLOW -> StepStage.GATHER
            temp < StepBounds.B_BLOW_ANNEAL -> StepStage.BLOW
            else -> StepStage.ANNEAL
        }
        return stage to boundaryHit
    }

    /**
     * 退火四档切片：与主阶判定相互独立，只按退火炉当前温度分段。
     * 同样左闭右开：恰在保温/缓冷Ⅰ、缓冷Ⅰ/缓冷Ⅱ、缓冷Ⅱ/出炉边界，
     * 归入温度更高的一档，理由同主阶门槛口径。
     */
    private fun determineAnnealBand(temp: Double): AnnealBand {
        return when {
            temp >= StepBounds.B_SOAK_COOL1 -> AnnealBand.SOAK
            temp >= StepBounds.B_COOL1_COOL2 -> AnnealBand.SLOW_COOL_1
            temp >= StepBounds.B_COOL2_READY -> AnnealBand.SLOW_COOL_2
            else -> AnnealBand.READY
        }
    }

    /**
     * 批量口径：逐条独立落阶，单条失败不拖累其余条目。
     * 适用条件：退火炉温巡检一次录入多点温度；结果顺序与入参一一对应。
     */
    fun batchEvaluate(inputs: List<StepInput>): List<StepResult> {
        return inputs.map { evaluate(it) }
    }

    /** 结果一句话摘要；拒入条目只回错误说明，不拼接兜底阶位，避免看板把错误料误挂到工序上。 */
    fun describe(result: StepResult): String {
        if (!result.valid) {
            return "拒入：${result.message}"
        }
        return "主阶 ${result.stageName}，退火档 ${result.annealBandName}" +
            if (result.boundaryHit) "（恰在边界，归高阶）" else ""
    }

    /** 主阶工艺要点；拒入结果回落“未定”提示，不查索引越界。 */
    fun advisory(result: StepResult): String {
        stats.recordAdvisory()
        if (!result.valid) return StepBounds.FALLBACK_NAME
        val stage = StepStage.values().getOrElse(result.stageIndex) { StepStage.BATCH }
        return StageAdvisory.of(stage)
    }

    /** 退火档作业提示；与主阶提示相互独立，可单独取出。 */
    fun bandAdvisory(result: StepResult): String {
        stats.recordBandAdvisory()
        if (!result.valid) return StepBounds.FALLBACK_NAME
        val band = AnnealBand.values().getOrElse(result.annealBandIndex) { AnnealBand.READY }
        return BandAdvisory.of(band)
    }

    /**
     * 统计序列内相邻两次落阶的跳转次数。
     * 适用条件：巡检温度按时间顺序排列；乱序序列只反映相邻差，不代表工艺往返。
     */
    fun countTransitions(results: List<StepResult>): Int {
        var moves = 0
        for (i in 1 until results.size) {
            if (results[i].stageIndex != results[i - 1].stageIndex) {
                moves += 1
                stats.recordTransition()
            }
        }
        return moves
    }

    /**
     * 取序列中出现次数最多的主阶；同票按阶位序号低者优先，保证结果确定。
     * 空序列回落首阶 BATCH，并由调用方先判空序列，避免把兜底误读为主导阶。
     */
    fun dominantStage(results: List<StepResult>): StepStage {
        if (results.isEmpty()) return StepStage.BATCH
        val counts = IntArray(StepStage.values().size)
        for (r in results) {
            val idx = r.stageIndex.coerceIn(0, counts.size - 1)
            counts[idx] += 1
        }
        var best = 0
        for (i in counts.indices) {
            if (counts[i] > counts[best]) best = i
        }
        return StepStage.values()[best]
    }

    /**
     * 取序列中出现次数最多的退火档；同票按档位序号低者优先。
     * 空序列回落 READY 档，调用方应先判空，口径与 dominantStage 对齐。
     */
    fun dominantBand(results: List<StepResult>): AnnealBand {
        if (results.isEmpty()) return AnnealBand.READY
        val counts = IntArray(AnnealBand.values().size)
        for (r in results) {
            val idx = r.annealBandIndex.coerceIn(0, counts.size - 1)
            counts[idx] += 1
        }
        var best = 0
        for (i in counts.indices) {
            if (counts[i] > counts[best]) best = i
        }
        return AnnealBand.values()[best]
    }

    /** 统一拒入出口：错误码与兜底字段在此装配，保证失败路径类型非空。 */
    private fun fail(code: StepCode, message: String, nonFinite: Boolean): StepResult {
        stats.recordRejected(nonFinite)
        return StepResult(
            code.code,
            message,
            StepBounds.FALLBACK_STAGE_INDEX,
            StepBounds.FALLBACK_NAME,
            StepBounds.FALLBACK_BAND_INDEX,
            StepBounds.FALLBACK_NAME,
            false,
            false
        )
    }
}
