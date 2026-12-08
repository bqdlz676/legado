package io.legado.app.core.host.hollowcarvestep

/**
 * 掏膛分阶汇总注记（hollowcarvestep Stats）。
 *
 * Stats 把落阶结论转成进度、余量与工序提示，不改写模型；
 * 进度口径只在五阶内部归一，非法落阶进度记 0。
 */

/**
 * 分阶汇总结果。
 *
 * @param progress 工序进度 0..1：按阶号在五阶中的位置归一
 * @param nextLabel 下一阶工序名，收尾或非法时给确定文字
 * @param removalNeed 进入下一阶还需削去的壁厚（毫米）
 * @param bandText 当前阶壁厚区间的文字描述
 * @param craftNote 当前阶工艺要点
 */
data class HollowCarveStepStatsSummary(
    val progress: Double,
    val nextLabel: String,
    val removalNeed: Double,
    val removalPercent: Double,
    val nextTarget: Double,
    val needsRework: Boolean,
    val bandText: String,
    val craftNote: String
)

/** 分阶汇总入口。 */
class HollowCarveStepStats {

    /** 五阶总数；进度归一的分母，写死避免后续加阶时漏改。 */
    private val stageCount: Int = HollowCarveStage.values().size

    /** 工序总阶数注记：返回“共 N 阶”的确定文字，供排程对照。 */
    fun stageCountText(): String = "共 ${stageCount} 阶"

    /** 按阶号取工序名；查不到返回“未定阶”，保证注记不为空。 */
    fun labelByCode(code: Int): String {
        return HollowCarveStage.byCode(code).label
    }

    /**
     * 工序进度。
     *
     * 归一方式：(阶号 - 1) / (阶数 - 1)，选木为 0、打磨为 1。
     * 为什么用阶号而不是壁厚：同阶内壁厚差异属于余量调整，不改变工序阶段，
     * 进度按阶段计更贴合工序排程。非法落阶返回 0，不抛异常。
     */
    fun progress(model: HollowCarveStepModel): Double {
        if (!model.isResolved) {
            return 0.0
        }
        val raw = (model.stage.code - 1).toDouble() / (stageCount - 1).toDouble()
        return raw.coerceIn(0.0, 1.0)
    }

    /**
     * 当前阶壁厚区间文字。
     *
     * 上界为无穷大时只写下界；其余按“下界 – 上界 毫米”拼成确定字符串，
     * 便于注记直接引用，不在上层再做格式判断。
     */
    fun bandText(model: HollowCarveStepModel): String {
        if (!model.isResolved) {
            return "区间未定"
        }
        val low = model.stage.lowerInclusive
        val high = model.stage.upperExclusive
        return if (high.isInfinite()) {
            "≥ ${trim(low)} 毫米"
        } else {
            "${trim(low)} – ${trim(high)} 毫米"
        }
    }

    /**
     * 生成完整汇总注记。
     *
     * 组装顺序：进度 → 下一阶 → 余量 → 区间 → 工艺要点。
     * 余量取自 Host 的削去估算；非法模型下各字段仍给兜底值，保证返回非空对象。
     */
    fun summarize(model: HollowCarveStepModel, host: HollowCarveStepHost): HollowCarveStepStatsSummary {
        val progressValue = progress(model)
        val next = host.nextStageLabel(model)
        val removal = host.removalToNext(model)
        val percent = host.removalPercent(model)
        val target = host.nextStageTarget(model)
        val rework = host.needsRework(model)
        val band = bandText(model)
        val note = if (model.isResolved) model.stage.craftNote else "入参非法，暂不记工艺要点"
        return HollowCarveStepStatsSummary(
            progress = progressValue,
            nextLabel = next,
            removalNeed = removal,
            removalPercent = percent,
            nextTarget = target,
            needsRework = rework,
            bandText = band,
            craftNote = note
        )
    }

    /**
     * 四档边界对照表文字。
     *
     * 把四条壁厚边界拼成一行说明，便于注记核对落阶口径；
     * 边界值归属厚侧的规则在 Host 落阶方法注释里说明，这里只列数值。
     */
    fun boundaryTable(): String {
        return "壁厚边界：${HollowCarveBoundaries.BETWEEN_WOOD_AND_CUT} / " +
            "${HollowCarveBoundaries.BETWEEN_CUT_AND_HOLLOW} / " +
            "${HollowCarveBoundaries.BETWEEN_HOLLOW_AND_HOLE} / " +
            "${HollowCarveBoundaries.BETWEEN_HOLE_AND_POLISH} 毫米"
    }

    /**
     * 当前阶是否处于掏膛关键阶段。
     *
     * 关键阶段指掏膛与开音孔：壁厚在此区间决定发音，复核优先级高于选木与打磨。
     * 非法落阶返回 false，不把未定阶当成关键工序。
     */
    fun isCriticalStage(model: HollowCarveStepModel): Boolean {
        if (!model.isResolved) {
            return false
        }
        return model.stage == HollowCarveStage.HOLLOW ||
            model.stage == HollowCarveStage.SOUND_HOLE
    }

    /**
     * 进度文字：把 0..1 进度转成“已到某阶”的可读注记。
     *
     * 非法落阶返回“未定阶”；进度只作阶段位置说明，不替代工序状态码。
     */
    fun progressText(model: HollowCarveStepModel): String {
        if (!model.isResolved) {
            return "未定阶"
        }
        return "已到${model.stage.label}阶"
    }

    /** 去掉整数毫米的小数点尾巴，让区间文字更干净。 */
    private fun trim(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            value.toString()
        }
    }
}
