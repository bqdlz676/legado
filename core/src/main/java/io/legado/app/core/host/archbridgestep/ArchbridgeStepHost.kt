package io.legado.app.core.host.archbridgestep


/**
 * 跨度分阶宿主：纯函数、不抛异常。
 *
 * 五阶区间（左闭右开，单位米）：
 * 小跨 [0, 20)、中跨 [20, 50)、大跨 [50, 120)、巨跨 [120, 300)、特跨 [300, ∞)。
 * 边界值归入高阶，判定顺序从低到高依次比较，先命中即落阶。
 */
object ArchbridgeStepHost {

    /** 对单条跨径落阶；非法输入返回错误码与阶位 -1，不抛异常。 */
    fun classify(input: ArchbridgeStepInput): ArchbridgeStepResult {
        val span = input.spanM

        // 非有限先拦：NaN 走任何大小比较都为 false，不拦会误落特跨。
        if (!isFinite(span)) {
            return fail(ArchbridgeStepResult.ERR_NONFINITE, "跨径非有限", span)
        }
        if (span < 0.0) {
            return fail(ArchbridgeStepResult.ERR_NEGATIVE, "跨径不能为负", span)
        }

        val index = band(span)
        val bounds = boundsOf(index)
        return ArchbridgeStepResult(
            code = ArchbridgeStepResult.OK,
            message = "落阶成功",
            stepIndex = index,
            label = ArchbridgeStepResult.LABELS[index],
            lowerBound = bounds.first,
            upperBound = bounds.second,
            spanM = span
        )
    }

    /** 便捷重载：直接传标量跨径，免去组装 Input；落阶与错误口径与 Input 入口完全一致，避免两条链路分叉。 */
    fun classify(spanM: Double): ArchbridgeStepResult =
        classify(ArchbridgeStepInput(spanM))

    /** 批量落阶：逐条调用单条口径，非法条目留在结果里带错误码，不静默丢弃。 */
    fun classifyAll(spans: List<Double>): List<ArchbridgeStepResult> =
        spans.map { classify(it) }

    /** 取某一阶的完整刻度描述；阶位越界回退未知阶，避免索引异常。 */
    fun bandDescriptor(index: Int): ArchbridgeStepBand {
        if (index < 0 || index >= ArchbridgeStepResult.LABELS.size) {
            return ArchbridgeStepBand(-1, "未知", 0.0, 0.0, "阶位无法识别")
        }
        val bounds = boundsOf(index)
        return ArchbridgeStepBand(
            index = index,
            label = ArchbridgeStepResult.LABELS[index],
            lowerBound = bounds.first,
            upperBound = bounds.second,
            description = ArchbridgeStepResult.DESCRIPTIONS[index]
        )
    }

    /** 五阶刻度全集，分布图例与区间标尺一次性取齐。 */
    fun allBands(): List<ArchbridgeStepBand> =
        ArchbridgeStepResult.LABELS.indices.map { bandDescriptor(it) }

    /** 判断跨径是否落在指定阶内；失败记录与越界阶位一律判否。 */
    fun contains(index: Int, span: Double): Boolean {
        if (index < 0 || index >= ArchbridgeStepResult.LABELS.size) return false
        if (!isFinite(span) || span < 0.0) return false
        val bounds = boundsOf(index)
        return span >= bounds.first && span < bounds.second
    }

    /** 阶位区间中点；特跨无上界，取下界与三倍下界的折中值作展示中点。 */
    fun midpoint(index: Int): Double {
        val bounds = boundsOf(index)
        if (bounds.second.isInfinite()) return bounds.first * 3.0
        return (bounds.first + bounds.second) / 2.0
    }

    /**
     * 相邻阶位：返回前一阶与后一阶，端点阶对应侧为 null。
     * 为什么提供相邻关系：界面翻阶提示需要知道上下一档，避免调用方自己写边界判断。
     */
    fun adjacent(index: Int): Pair<Int?, Int?> {
        if (index < 0 || index >= ArchbridgeStepResult.LABELS.size) return null to null
        val prev = if (index == 0) null else index - 1
        val next = if (index == ArchbridgeStepResult.LABELS.size - 1) null else index + 1
        return prev to next
    }

    /** 阶位是否在 0 到阶位总数减一之间；越界索引不进入区间查询。 */
    fun isBandIndexValid(index: Int): Boolean =
        index >= 0 && index < ArchbridgeStepResult.LABELS.size

    /** 是否为首阶（小跨）；端点阶用于翻阶按钮置灰判断。 */
    fun isFirstBand(index: Int): Boolean = index == 0

    /** 是否为末阶（特跨）；端点阶用于翻阶按钮置灰判断。 */
    fun isLastBand(index: Int): Boolean =
        index == ArchbridgeStepResult.LABELS.size - 1

    /** 阶位总数：五阶刻度长度，供标尺循环边界使用。 */
    fun bandCount(): Int = ArchbridgeStepResult.LABELS.size

    /** 一次性取跨径标签：合法返回阶位标签，非法返回“未知”，便于列表直接渲染。 */
    fun labelOf(spanM: Double): String = classify(spanM).label

    /** 取某阶适用说明；阶位越界回退通用说明。 */
    fun describeBand(index: Int): String {
        if (index < 0 || index >= ArchbridgeStepResult.DESCRIPTIONS.size) return "阶位无法识别"
        return ArchbridgeStepResult.DESCRIPTIONS[index]
    }

    /** 人话摘要：标签加区间，供列表副标题直接展示。 */
    fun describe(result: ArchbridgeStepResult): String {
        if (!result.isOk()) return "未通过分阶校验：${result.message}"
        val upper = if (result.upperBound.isInfinite()) "∞" else result.upperBound.toString()
        return "${result.label}｜[${result.lowerBound}, $upper) 米"
    }

    /**
     * 落阶判定：依次与上界比较，先命中的低阶即为结果。
     * 等值归属写死在比较符号上：span < 上界才留在本阶，等于上界时下穿到下一阶。
     */
    private fun band(span: Double): Int = when {
        span < ArchbridgeStepResult.BOUND_MID -> 0
        span < ArchbridgeStepResult.BOUND_BIG -> 1
        span < ArchbridgeStepResult.BOUND_GIANT -> 2
        span < ArchbridgeStepResult.BOUND_SPECIAL -> 3
        else -> 4
    }

    /** 取每阶的区间端点；特跨上界用正无穷，表示无上界。 */
    private fun boundsOf(index: Int): Pair<Double, Double> = when (index) {
        0 -> 0.0 to ArchbridgeStepResult.BOUND_MID
        1 -> ArchbridgeStepResult.BOUND_MID to ArchbridgeStepResult.BOUND_BIG
        2 -> ArchbridgeStepResult.BOUND_BIG to ArchbridgeStepResult.BOUND_GIANT
        3 -> ArchbridgeStepResult.BOUND_GIANT to ArchbridgeStepResult.BOUND_SPECIAL
        else -> ArchbridgeStepResult.BOUND_SPECIAL to Double.POSITIVE_INFINITY
    }

    /** 失败回包：阶位 -1、标签未知、区间清零，原始跨径保留便于回溯。 */
    private fun fail(code: Int, message: String, span: Double): ArchbridgeStepResult =
        ArchbridgeStepResult(
            code = code,
            message = message,
            stepIndex = -1,
            label = "未知",
            lowerBound = 0.0,
            upperBound = 0.0,
            spanM = span
        )

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
