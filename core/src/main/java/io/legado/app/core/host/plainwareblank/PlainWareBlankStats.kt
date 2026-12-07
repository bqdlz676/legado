package io.legado.app.core.host.plainwareblank

/**
 * 兜底分支批量统计（blank 包统计层）。
 * 按分支标签计数，看兜底覆盖面；有效率单独列出，不与坏分支混算均值。
 */

/**
 * @param total 输入条数。
 * @param validCount 有效器物条数。
 * @param fallbackCount 落入任一坏分支的条数。
 * @param caseCounts 分支标签到条数的计数。
 * @param distinctTags 出现过的标签，保持稳定顺序。
 */
data class PlainWareBlankStats(
    val total: Int,
    val validCount: Int,
    val fallbackCount: Int,
    val caseCounts: Map<String, Int>,
    val distinctTags: List<String>,
) {

    companion object {
        /** 空表兜底：全零空表，不返 null。 */
        val EMPTY = PlainWareBlankStats(
            total = 0,
            validCount = 0,
            fallbackCount = 0,
            caseCounts = emptyMap(),
            distinctTags = emptyList(),
        )
    }
}

/** 统计兜底结果列表；空表返回 EMPTY。 */
fun summarizeBlank(models: List<PlainWareBlankModel>): PlainWareBlankStats {
    if (models.isEmpty()) {
        return PlainWareBlankStats.EMPTY
    }
    val counts = models.groupingBy { it.caseTag }.eachCount()
    val valid = models.count { it.isValid }
    val tags = models.map { it.caseTag }.distinct()
    return PlainWareBlankStats(
        total = models.size,
        validCount = valid,
        fallbackCount = models.size - valid,
        caseCounts = counts,
        distinctTags = tags,
    )
}

/** 取指定分支标签的全部样本；无则空表，便于复核六种输入各自落点。 */
fun byCase(models: List<PlainWareBlankModel>, tag: String): List<PlainWareBlankModel> {
    return models.filter { it.caseTag == tag }
}

/** 有效率：0..1；空表记 0，避免除零。 */
fun validRate(models: List<PlainWareBlankModel>): Double {
    if (models.isEmpty()) {
        return 0.0
    }
    return models.count { it.isValid }.toDouble() / models.size
}

/** 出现过的兜底标签（去重、保持首见顺序）；有效标签不计入。 */
fun fallbackTags(models: List<PlainWareBlankModel>): List<String> {
    return models.filter { !it.isValid }.map { it.caseTag }.distinct()
}

/** 指定标签的样本条数；标签不存在记 0，便于逐条核对六种输入落点。 */
fun countByTag(models: List<PlainWareBlankModel>, tag: String): Int {
    return models.count { it.caseTag == tag }
}

/** 兜底样本平均器高；坏分支已回退兜底常量，这里只做汇总展示。空表记 0。 */
fun averageFallbackHeight(models: List<PlainWareBlankModel>): Double {
    val fallback = models.filter { !it.isValid }
    if (fallback.isEmpty()) {
        return 0.0
    }
    return fallback.map { it.heightMm }.average()
}

/** 第一条坏分支样本；全有效或空表返回 null，调用方自行判空。 */
fun firstFallback(models: List<PlainWareBlankModel>): PlainWareBlankModel? {
    return models.firstOrNull { !it.isValid }
}

/** 兜底分支覆盖率：出现过的坏分支标签数 / 六种兜底分支总数。 */
fun fallbackCoverage(models: List<PlainWareBlankModel>): Double {
    val tags = fallbackTags(models).toSet()
    if (tags.isEmpty()) {
        return 0.0
    }
    return tags.size.toDouble() / 6.0
}

/** 有效样本子表；后续合格率、均值只从这里取。 */
fun validModels(models: List<PlainWareBlankModel>): List<PlainWareBlankModel> {
    return models.filter { it.isValid }
}

/** 坏分支样本子表；排查兜底落点时直接取用。 */
fun fallbackModels(models: List<PlainWareBlankModel>): List<PlainWareBlankModel> {
    return models.filter { !it.isValid }
}

/** 出现过的全部标签集合（含有效）；报表分层时用集合判重。 */
fun tagSet(models: List<PlainWareBlankModel>): Set<String> {
    return models.map { it.caseTag }.toSet()
}

/** 是否存在任一坏分支样本；全有效时返回 false，便于快速放行。 */
fun hasAnyFallback(models: List<PlainWareBlankModel>): Boolean {
    return models.any { !it.isValid }
}

/** 分支标签到人话说明的对照清单；出报表时标签与文案一起带出。 */
fun describeBreakdown(models: List<PlainWareBlankModel>): Map<String, String> {
    return models.map { it.caseTag }.distinct().associateWith { describeCase(it) }
}

/** 兜底样本最小器高；无兜底样本记 0。 */
fun minFallbackHeight(models: List<PlainWareBlankModel>): Double {
    val fallback = fallbackModels(models)
    if (fallback.isEmpty()) {
        return 0.0
    }
    return fallback.minOf { it.heightMm }
}

/** 兜底样本最大器高；无兜底样本记 0。 */
fun maxFallbackHeight(models: List<PlainWareBlankModel>): Double {
    val fallback = fallbackModels(models)
    if (fallback.isEmpty()) {
        return 0.0
    }
    return fallback.maxOf { it.heightMm }
}

/** 指定分支样本数是否为零；报表快速判断某输入类型是否出现过。 */
fun hasTag(models: List<PlainWareBlankModel>, tag: String): Boolean {
    return models.any { it.caseTag == tag }
}
