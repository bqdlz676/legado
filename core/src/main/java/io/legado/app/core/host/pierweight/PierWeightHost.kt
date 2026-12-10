package io.legado.app.core.host.pierweight

/**
 * 双权重排序宿主：纯函数、不抛异常。
 *
 * 排序口径：
 * 1. 批内归一化：跨径除以批内最大跨径，荷载除以批内最大荷载；
 *    最大值不大于 0 时该分量归一为 0，避免除零。
 * 2. 权重归一：wSpan 与 wLoad 先除以二者之和，保证分量纲一致；
 *    权重和非正时回退均衡方案。
 * 3. 总分 = 跨径分量 + 荷载分量；分量随方案保留在结果里供分解查看。
 */
object PierWeightHost {

    /**
     * 对一批桥段按指定方案排序并截取 TopK。
     *
     * @param items 待排序条目
     * @param scheme 双权重方案，内置三套可切
     * @param k 保留条数；k <= 0 不截断，k >= 条数返回全部
     */
    fun rank(
        items: List<PierWeightItem>,
        scheme: PierWeightScheme = PierWeightScheme.BALANCED,
        k: Int = items.size
    ): PierWeightResult {
        val validation = validate(items)
        if (validation != PierWeightResult.OK) {
            val message = when (validation) {
                PierWeightResult.ERR_EMPTY -> "输入列表为空"
                else -> "存在非法条目（非有限或负值）"
            }
            return invalidResult(validation, message, scheme.name, items.size)
        }

        val (wSpan, wLoad) = normalizeWeights(scheme)
        val maxSpan = items.map { it.spanM }.maxOrNull() ?: 0.0
        val maxLoad = items.map { it.loadTons }.maxOrNull() ?: 0.0

        val scored = items.map { item ->
            scoreOf(item, maxSpan, maxLoad, wSpan, wLoad)
        }

        // 降序排列；同分按编号升序，保证同批重复调用结果稳定可复现。
        val ordered = scored.sortedWith(
            compareByDescending<PierWeightScore> { it.score }.thenBy { it.id }
        )

        val keep = when {
            k <= 0 -> ordered.size
            k >= ordered.size -> ordered.size
            else -> k
        }
        val top = ordered.take(keep).mapIndexed { index, score ->
            score.copy(rank = index + 1)
        }

        return PierWeightResult(
            code = PierWeightResult.OK,
            message = "排序完成",
            schemeName = scheme.name,
            top = top,
            total = items.size
        )
    }

    /** 默认方案：均衡口径，无方案入参时的排序基准。 */
    fun defaultScheme(): PierWeightScheme = PierWeightScheme.BALANCED

    /** 内置方案名清单；方案选择框遍历此表渲染可选项。 */
    fun availableSchemeNames(): List<String> =
        PierWeightScheme.ALL.map { it.name }

    /** 内置方案套数；切换控件据此判断是否还有下一套权重。 */
    fun schemeCount(): Int = PierWeightScheme.ALL.size

    /** 按方案名取内置方案；查无此名回退均衡方案，保证切换入口永远有可用方案。 */
    fun schemeByName(name: String): PierWeightScheme =
        PierWeightScheme.ALL.firstOrNull { it.name == name } ?: PierWeightScheme.BALANCED

    /**
     * 条目校验：空表回 ERR_EMPTY，任一非法回 ERR_INVALID_ITEM，否则 OK。
     * 为什么整批拒绝坏条目而不是跳过：跳过会让归一化基准随剩余条目漂移，
     * 同一批数据两次排序可能得到不同名次，排序不可复现。
     */
    fun validate(items: List<PierWeightItem>): Int {
        if (items.isEmpty()) return PierWeightResult.ERR_EMPTY
        if (items.any { !it.isValid() }) return PierWeightResult.ERR_INVALID_ITEM
        return PierWeightResult.OK
    }

    /**
     * 单条打分：批内最大值做归一化基准，权重已归一到和为 1。
     * 抽出独立方法便于统计层复算贡献分解，也便于单测核对分量口径。
     */
    fun scoreOf(
        item: PierWeightItem,
        maxSpan: Double,
        maxLoad: Double,
        wSpan: Double,
        wLoad: Double
    ): PierWeightScore {
        val normSpan = if (maxSpan > 0.0) item.spanM / maxSpan else 0.0
        val normLoad = if (maxLoad > 0.0) item.loadTons / maxLoad else 0.0
        val spanPart = wSpan * normSpan
        val loadPart = wLoad * normLoad
        return PierWeightScore(
            id = item.id,
            rank = 0,
            score = spanPart + loadPart,
            spanPart = spanPart,
            loadPart = loadPart
        )
    }

    /** 贡献占比分解：返回跨径占比与荷载占比，二者互补。 */
    fun contributionShare(score: PierWeightScore): Pair<Double, Double> =
        score.spanShare() to score.loadShare()

    /** 方案适用说明；查无此名回退均衡方案说明。 */
    fun schemeDescription(name: String): String =
        PierWeightScheme.DESCRIPTIONS[schemeByName(name).name] ?: "默认综合排序"

    /** 取排序结果前列编号列表；失败结果返回空表。 */
    fun rankIds(result: PierWeightResult): List<String> =
        result.top.map { it.id }

    /** 人话摘要：编号、总分与主导分量，供排行榜副标题展示。 */
    fun describe(score: PierWeightScore): String {
        val side = if (score.spanShare() >= score.loadShare()) "跨径主导" else "荷载主导"
        return "#${score.rank} ${score.id}｜总分 ${"%.3f".format(score.score)}｜$side"
    }

    /** 权重归一：和为 1；和非正时回退 0.5/0.5，防止零权重把整批压成零分。 */
    private fun normalizeWeights(scheme: PierWeightScheme): Pair<Double, Double> {
        val sum = scheme.wSpan + scheme.wLoad
        if (sum <= 0.0) return 0.5 to 0.5
        return scheme.wSpan / sum to scheme.wLoad / sum
    }

    /** 非法回包工厂：TopK 为空，总数保留供上层统计坏批规模。 */
    private fun invalidResult(
        code: Int,
        message: String,
        schemeName: String,
        total: Int
    ): PierWeightResult = PierWeightResult(
        code = code,
        message = message,
        schemeName = schemeName,
        top = emptyList(),
        total = total
    )
}
