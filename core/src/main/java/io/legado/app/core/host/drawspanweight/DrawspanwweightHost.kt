package io.legado.app.core.host.drawspanweight

/**
 * 排序输入条目：编号、张力效率、弦耗、张弦力、弓面跨距。
 * 编号用于榜单追溯；力与跨距只作工艺注记带出，不进本次双权重得分。
 */
data class WeightItem(
    val id: String,
    val tension: Double,
    val wear: Double,
    val drawForce: Double,
    val span: Double
)

/**
 * 双权重排序入口：按张力效率与省弦量加权算总分，输出 TopK 与逐条贡献分解。
 * 设计取向：纯函数、不抛异常、非法条目得分落零；同一入参与方案重复排序结果一致（幂等）。
 */
class DrawspanweightHost {

    // 取方案权重：均衡档两半，射远优先档 0.7/0.3；未知方案回落均衡，避免权重悬空。
    fun weightsOf(scheme: String): Pair<Double, Double> {
        return when (scheme) {
            SCHEME_RANGE_FIRST -> Pair(RANGE_TENSION, RANGE_WEAR)
            else -> Pair(BALANCED_TENSION, BALANCED_WEAR)
        }
    }

    // 方案定名：供榜单表头展示；未知方案按均衡标注。
    fun schemeName(scheme: String): String {
        return when (scheme) {
            SCHEME_BALANCED -> "均衡"
            SCHEME_RANGE_FIRST -> "射远优先"
            else -> "均衡"
        }
    }

    // 综合得分：张力段加权加省弦段加权；非法指标由调用方先拦，此处只做加权求和。
    fun scoreOf(tension: Double, wear: Double, scheme: String): Double {
        val (wt, ww) = weightsOf(scheme)
        return wt * tension + ww * (WEAR_MAX - wear)
    }

    // 双指标校验：先张力后弦耗，取首个非零错误码；不抛异常。
    fun validate(tension: Double, wear: Double): Int {
        val tensionCheck = tensionCode(tension)
        if (tensionCheck != WEIGHT_OK) return tensionCheck
        return wearCode(wear)
    }

    // 单条目落模型：校验通过才算分并拆两段占比；非法条目得分与占比落零，保留原始指标。
    fun entry(item: WeightItem, scheme: String, rank: Int): DrawspanweightModel {
        val check = validate(item.tension, item.wear)
        if (check != WEIGHT_OK) {
            return DrawspanweightModel(
                id = item.id,
                tension = item.tension,
                wear = item.wear,
                drawForce = item.drawForce,
                span = item.span,
                score = 0.0,
                tensionShare = 0.0,
                wearShare = 0.0,
                scheme = scheme,
                rank = 0,
                code = check,
                message = weightMessageOf(check)
            )
        }

        val (wt, ww) = weightsOf(scheme)
        val rawT = wt * item.tension
        val rawW = ww * (WEAR_MAX - item.wear)
        val score = rawT + rawW

        // 占比分解：各段原值除以总分；总分为零（理论上指标全零）时两段占比回落零，守住除零。
        val tensionShare = if (score > 0.0) rawT / score else 0.0
        val wearShare = if (score > 0.0) rawW / score else 0.0

        return DrawspanweightModel(
            id = item.id,
            tension = item.tension,
            wear = item.wear,
            drawForce = item.drawForce,
            span = item.span,
            score = score,
            tensionShare = tensionShare,
            wearShare = wearShare,
            scheme = scheme,
            rank = rank,
            code = WEIGHT_OK,
            message = weightMessageOf(WEIGHT_OK)
        )
    }

    // 排序主入口：先逐条落模型，有效条目按得分降序、同分按编号升序定先后，再赋名次取 TopK。
    // 同分按编号升序：保证同一批条目重复排序名次稳定，不依赖集合遍历的偶然顺序。
    fun rank(items: List<WeightItem>, scheme: String, topK: Int): List<DrawspanweightModel> {
        val entries = ArrayList<DrawspanweightModel>()
        for (item in items) {
            entries.add(entry(item, scheme, 0))
        }
        val valid = validOnly(entries).sortedWith(
            compareByDescending<DrawspanweightModel> { it.score }
                .thenBy { it.id }
        )

        val limited = if (topK <= 0 || topK >= valid.size) valid else valid.subList(0, topK)
        val out = ArrayList<DrawspanweightModel>()
        for ((index, model) in limited.withIndex()) {
            out.add(model.copy(rank = index + 1))
        }
        // 非法条目不进榜单，附在末尾保留原名次零号，便于台账复核。
        for (model in entries) {
            if (!model.isValid()) {
                out.add(model)
            }
        }
        return out
    }

    // TopK 直取：只从有效条目里截前 k 名，与 rank 的榜单口径一致；k 非法时回退全量有效条目。
    fun topK(items: List<WeightItem>, scheme: String, k: Int): List<DrawspanweightModel> {
        return rank(items, scheme, k).filter { it.isValid() }
    }

    // 批量挑有效条目：榜单与统计只取可排序条目，非法条目留在原批备查。
    fun validOnly(items: List<DrawspanweightModel>): List<DrawspanweightModel> {
        val out = ArrayList<DrawspanweightModel>()
        for (item in items) {
            if (item.isValid()) {
                out.add(item)
            }
        }
        return out
    }

    // 指标量程自检：张力与弦耗同时落在 0–1 且为有限数，供外部预检复用。
    fun inRange(tension: Double, wear: Double): Boolean {
        return usableNumber(tension) && usableNumber(wear) &&
            tension >= TENSION_MIN && tension <= TENSION_MAX &&
            wear >= WEAR_MIN && wear <= WEAR_MAX
    }
}
