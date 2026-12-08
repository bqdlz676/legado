package io.legado.app.core.host.bodycrackblank


/**
 * 六种兜底主机。
 *
 * 判定优先级为什么这样排：先拦全 NaN（非有限数参与比较会污染后续所有分支），
 * 再认全零空坯，接着按口沿为零、器高为负、超上限、低于下限依次落分支，
 * 最后才判正常。每条分支都产出确定对象，不抛异常、不留 null。
 */
class BodyCrackBlankHost {

    /**
     * 对一组瓮器量纲做兜底判定。
     *
     * @param belly 腹径，@param mouth 口沿径，@param height 器高。
     * @return 兜底结果；无论入参多异常，返回对象字段齐全、数值已清洗。
     */
    fun evaluate(belly: Double, mouth: Double, height: Double): BodyCrackBlankModel {
        if (!belly.isFinite() || !mouth.isFinite() || !height.isFinite()) {
            return BodyCrackBlankModel.zero(BlankReason.ALL_NAN)
        }
        if (belly == 0.0 && mouth == 0.0 && height == 0.0) {
            return BodyCrackBlankModel.zero(BlankReason.EMPTY_BLANK)
        }
        if (mouth == 0.0) {
            return build(BlankReason.ZERO_MOUTH, belly, mouth, height)
        }
        if (height < 0.0) {
            return build(BlankReason.NEG_HEIGHT, belly, mouth, height)
        }
        if (overMax(belly, mouth, height)) {
            return build(BlankReason.OVER_MAX, belly, mouth, height)
        }
        if (underMin(belly, mouth, height)) {
            return build(BlankReason.UNDER_MIN, belly, mouth, height)
        }
        return build(BlankReason.NORMAL, belly, mouth, height)
    }

    /**
     * 判断注记是否可送入后续形制推算。
     * 阻断级（负器高、全 NaN）一律不可用；警告与提示级可降级参与。
     */
    fun isUsable(model: BodyCrackBlankModel): Boolean {
        return !BlankSeverityMap.isBlocking(model.reasonCode)
    }

    /** 从一批注记中筛出可使用条目，阻断件剔除，避免污染下游统计。 */
    fun filterUsable(items: List<BodyCrackBlankModel>): List<BodyCrackBlankModel> {
        return items.filter { isUsable(it) }
    }

    /** 统计一批注记中的阻断件数；阻断件不得进入后续形制推算。 */
    fun blockingCount(items: List<BodyCrackBlankModel>): Int {
        return items.count { BlankSeverityMap.isBlocking(it.reasonCode) }
    }

    /** 生成兜底条目的人话摘要，标注原因与清洗后安全量纲，供质检日志使用。 */
    fun summaryLine(model: BodyCrackBlankModel): String {
        return "${model.reasonLabel}：原始 腹${model.rawBelly} 口${model.rawMouth} 高${model.rawHeight} " +
            "安全 腹${model.safeBelly} 口${model.safeMouth} 高${model.safeHeight}"
    }

    /** 空瓮坯兜底：三项全零；工厂固定典型异常样例，供测试与接线侧直接取数，不必重复拼量纲。 */
    fun emptyBlank(): BodyCrackBlankModel = evaluate(0.0, 0.0, 0.0)

    /** 零口沿径兜底：腹径器高尚可，口沿为零；同上，工厂口径固定一处。 */
    fun zeroMouth(): BodyCrackBlankModel = evaluate(300.0, 0.0, 400.0)

    /** 负器高兜底：器高为负；工厂口径固定一处。 */
    fun negHeight(): BodyCrackBlankModel = evaluate(300.0, 120.0, -50.0)

    /** 参数全 NaN 兜底：三项均为非数值；工厂口径固定一处。 */
    fun allNan(): BodyCrackBlankModel = evaluate(Double.NaN, Double.NaN, Double.NaN)

    /** 极巨兜底：腹径远超上限；工厂口径固定一处。 */
    fun overMax(): BodyCrackBlankModel = evaluate(9999.0, 200.0, 400.0)

    /** 极微兜底：三项为正但都低于下限；工厂口径固定一处。 */
    fun underMin(): BodyCrackBlankModel = evaluate(10.0, 5.0, 10.0)

    /** 任一项超过上限即判极巨。 */
    private fun overMax(belly: Double, mouth: Double, height: Double): Boolean {
        return belly > BlankBounds.BELLY_MAX ||
            mouth > BlankBounds.MOUTH_MAX ||
            height > BlankBounds.HEIGHT_MAX
    }

    /** 任一项低于下限即判极微；恰等于下限属合法，不落入本档。 */
    private fun underMin(belly: Double, mouth: Double, height: Double): Boolean {
        return belly < BlankBounds.BELLY_MIN ||
            mouth < BlankBounds.MOUTH_MIN ||
            height < BlankBounds.HEIGHT_MIN
    }

    /**
     * 组装结果：原始值保留（NaN 已在入口拦截），安全值按区间夹紧、负值归零。
     * 夹紧保证下游拿到的 safe 值永远落在可展示区间内，不把异常量纲传下去。
     */
    private fun build(
        reason: Int,
        belly: Double,
        mouth: Double,
        height: Double
    ): BodyCrackBlankModel {
        return BodyCrackBlankModel(
            rawBelly = belly,
            rawMouth = mouth,
            rawHeight = height,
            safeBelly = sanitize(belly, BlankBounds.BELLY_MIN, BlankBounds.BELLY_MAX),
            safeMouth = sanitize(mouth, BlankBounds.MOUTH_MIN, BlankBounds.MOUTH_MAX),
            safeHeight = sanitize(height, BlankBounds.HEIGHT_MIN, BlankBounds.HEIGHT_MAX),
            reasonCode = reason,
            reasonLabel = BlankReason.labelOf(reason)
        )
    }

    /** 单值清洗：非正归零，其余按 [min, max] 夹紧。 */
    private fun sanitize(value: Double, min: Double, max: Double): Double {
        if (value <= 0.0) return 0.0
        return value.coerceIn(min, max)
    }
}
