package io.legado.app.core.host.wickweight

/**
 * 灯位双权重排序宿主：照度越高越优先，损耗越低越优先；两套权重可切。
 * 贡献分解：归一化照度贡献 + 归一化损耗收益（损耗取反向），综合分加权求和。
 * 适用条件：照度/损耗均为非负有限实数；非法输入返回错误码快照，不抛异常。
 */
class WickWeightHost {

    /** 主入口：灯位列表 + 方案 + TopK 条数 → 排序结果。 */
    fun rank(
        items: List<WickWeightInput>,
        scheme: WeightScheme,
        topK: Int
    ): WickWeightResult {
        val validation = validate(items)
        if (validation != 0) {
            val message = when (validation) {
                WickWeightResult.ERR_EMPTY -> "灯位列表为空"
                WickWeightResult.ERR_NAN -> "含非有限数值"
                else -> "照度/损耗不允许为负"
            }
            return WickWeightResult.invalid(scheme, validation, message)
        }

        val illumMin = items.minOf { it.illum }
        val illumMax = items.maxOf { it.illum }
        val lossMin = items.minOf { it.loss }
        val lossMax = items.maxOf { it.loss }

        val scored = items.map { item ->
            val illumPart = normalize(item.illum, illumMin, illumMax)
            val lossPart = 1.0 - normalize(item.loss, lossMin, lossMax)
            val score = scheme.illumWeight * illumPart + scheme.lossWeight * lossPart
            WickWeightItem(
                lampId = item.lampId,
                illum = item.illum,
                loss = item.loss,
                illumPart = illumPart,
                lossPart = lossPart,
                score = score,
                rank = 0
            )
        }

        // 综合分降序；并列时按灯位 id 字典序兜底，保证同分时顺序稳定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<WickWeightItem> { it.score }.thenBy { it.lampId }
        ).mapIndexed { index, item ->
            item.copy(rank = index + 1)
        }

        val k = clampTopK(topK, sorted.size)
        val top = sorted.take(k)
        return WickWeightResult(
            items = sorted,
            topK = top,
            scheme = scheme,
            errorCode = 0,
            errorMessage = ""
        )
    }

    /**
     * 入参校验：空表、非有限值、负值依次收口，返回首个错误码；全合法返回 0。
     * 为什么先整批校验再归一化：避免一条脏数据把 min/max 区间拉成 NaN 污染整批排序。
     */
    fun validate(items: List<WickWeightInput>): Int {
        if (items.isEmpty()) return WickWeightResult.ERR_EMPTY
        for (item in items) {
            if (!item.illum.isFinite() || !item.loss.isFinite()) {
                return WickWeightResult.ERR_NAN
            }
            if (item.illum < 0.0 || item.loss < 0.0) {
                return WickWeightResult.ERR_NEGATIVE
            }
        }
        return 0
    }

    /** 两套方案导出：供上层切换控件与测试核对权重口径。 */
    fun schemes(): List<WeightScheme> = WeightScheme.entries.toList()

    /**
     * 贡献分解复算：返回 (照度贡献, 损耗收益)，与条目内存储一致。
     * 适用条件：已排序结果需要向 UI 展示每项分数来源时调用，不改原条目。
     */
    fun breakdown(item: WickWeightItem): Pair<Double, Double> =
        item.illumPart to item.lossPart

    /** 两条目按综合分比较：分数高者在前；并列按灯位 id 升序，与主排序口径一致。 */
    fun compareByScore(a: WickWeightItem, b: WickWeightItem): Int =
        compareByDescending<WickWeightItem> { it.score }
            .thenBy { it.lampId }
            .compare(a, b)

    /** 榜首条目；结果为空或非法返回 null，由调用方决定空态展示。 */
    fun best(result: WickWeightResult): WickWeightItem? = result.firstOrNull

    /** 对既有结果重新切片 TopK：k 越界按钳制口径收口，不重算分数。 */
    fun rerankTopK(result: WickWeightResult, topK: Int): List<WickWeightItem> {
        if (!result.isValid) return emptyList()
        return result.items.take(clampTopK(topK, result.items.size))
    }

    /** 归一化到 0..1；全同值时区间为零，统一给 1.0，避免并列条目被除零打 NaN。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        val span = max - min
        if (span <= 0.0) return 1.0
        return ((value - min) / span).coerceIn(0.0, 1.0)
    }

    /** TopK 条数钳制：非正取 0，超列表长取全长，保证切片永不越界。 */
    private fun clampTopK(topK: Int, size: Int): Int = when {
        topK <= 0 -> 0
        topK >= size -> size
        else -> topK
    }

    /** 默认方案：照度优先，入口未指定口径时的确定回落。 */
    fun defaultScheme(): WeightScheme = WeightScheme.ILLUM_FIRST

    /** 错误码转文案：与主入口消息口径一致，供失败态展示复用。 */
    fun validateMessage(code: Int): String = when (code) {
        WickWeightResult.ERR_EMPTY -> "灯位列表为空"
        WickWeightResult.ERR_NAN -> "含非有限数值"
        WickWeightResult.ERR_NEGATIVE -> "照度/损耗不允许为负"
        else -> ""
    }

    /** 贡献分解表：逐条导出 (灯位, 照度贡献, 损耗收益)，供明细层展示。 */
    fun breakdownTable(result: WickWeightResult): List<Triple<String, Double, Double>> =
        result.items.map { Triple(it.lampId, it.illumPart, it.lossPart) }

    /** 按灯位 id 查名次；查不到返回 -1，不抛异常。 */
    fun rankOf(result: WickWeightResult, lampId: String): Int =
        result.items.firstOrNull { it.lampId == lampId }?.rank ?: -1

    /** 标签找方案：委托枚举伴生对象，上层不必直接引用枚举。 */
    fun schemeByLabel(label: String): WeightScheme = WeightScheme.fromLabel(label)

    /** 列表是否可排序：validate 返回 0 即可排序，供入口预检，不触发归一化。 */
    fun sortable(items: List<WickWeightInput>): Boolean = validate(items) == 0

    /** 榜首灯位 id；空结果返回空串，不返 null 便于文案拼接。 */
    fun firstLampId(result: WickWeightResult): String = result.firstOrNull?.lampId ?: ""

    /** 方案权重对照：返回 (照度权重, 损耗权重)，供权重说明展示，不改枚举值。 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> =
        scheme.illumWeight to scheme.lossWeight

    /** 方案标签清单：与 schemes() 对应，供控件选项文案直接取用。 */
    fun schemeLabels(): List<String> = schemes().map { it.label }

    /** 结果是否有榜首：合法且 TopK 非空，供首选位显隐判断。 */
    fun hasTop(result: WickWeightResult): Boolean =
        result.isValid && result.topK.isNotEmpty()

    /** 按方案标签字典序排序方案清单：供控件稳定展示顺序，不改枚举定义。 */
    fun orderedSchemes(): List<WeightScheme> = schemes().sortedBy { it.label }

    /** 单条输入预检：委托条目自身判读，供表单逐字段提示复用。 */
    fun inputValid(item: WickWeightInput): Boolean = item.isValidInput

    /** 两条目照度贡献差：供明细层标注谁更吃照度权重，不改原条目。 */
    fun illumPartGap(a: WickWeightItem, b: WickWeightItem): Double = a.illumPart - b.illumPart
}
