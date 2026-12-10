package io.legado.app.core.host.pressgridweight

/**
 * 双权重排序纯计算模型：按压纸压强与工时双权重给镇纸排序，输出 TopK 与逐条贡献分解。
 *
 * 为什么归一化后再加权：压强与工时量纲不同，直接加权会被大数值一方主导；
 * 先各自归一到 0–1，再按方案权重合成，两套权重才可切换对比。
 * 适用条件：压强非负帕，工时非负小时；纯 JVM，无平台依赖，空列表不除零。
 */

/** 权重方案：BALANCED 均衡（压强 0.5 / 工时 0.5）；PRESS_FIRST 压纸优先（压强 0.7 / 工时 0.3）。 */
enum class WeightScheme(val pressureWeight: Double, val laborWeight: Double, val labelKey: String) {
    BALANCED(0.5, 0.5, "pressgrid.scheme.balanced"),
    PRESS_FIRST(0.7, 0.3, "pressgrid.scheme.press"),
}

/** 条目校验归因：VALID 可排序；NAN_VALUE 含非数值；NEGATIVE_VALUE 数值为负；BLANK_ID 编号为空。 */
enum class ItemValidity {
    VALID,
    NAN_VALUE,
    NEGATIVE_VALUE,
    BLANK_ID,
}

/** 镇纸待排条目：id 为登记编号；pressurePa 压纸压强；laborHours 打磨工时。 */
data class PressgridItem(
    val id: String,
    val pressurePa: Double,
    val laborHours: Double,
)

/**
 * 排序条目（不可变）。
 *
 * @property rank 名次 1 起；@property id 登记编号；@property score 合成总分；
 * @property pressureNorm 压强归一值；@property laborNorm 工时归一值（工时越短越高）；
 * @property pressurePart 压强加权项；@property laborPart 工时加权项；
 * @property pressureShare 压强段贡献占比；@property laborShare 工时段贡献占比。
 */
data class PressgridEntry(
    val rank: Int,
    val id: String,
    val score: Double,
    val pressureNorm: Double,
    val laborNorm: Double,
    val pressurePart: Double = 0.0,
    val laborPart: Double = 0.0,
    val pressureShare: Double = 0.0,
    val laborShare: Double = 0.0,
)

/**
 * 排序结论（不可变；列表字段均为确定空表，禁止 null 兜底）。
 *
 * @property scheme 命中的权重方案；@property totalItems 录入条目数；
 * @property validItems 可参与排序条数；@property invalidItems 剔除条数；
 * @property entries TopK 排序条目；@property avgScore 全量有效条目均分；
 * @property bestId 总分最高条目编号；@property shareSpread 压强段占比极差；
 * @property messageKey 提示文案键。
 */
data class PressgridResult(
    val scheme: WeightScheme = WeightScheme.BALANCED,
    val totalItems: Int = 0,
    val validItems: Int = 0,
    val invalidItems: Int = 0,
    val entries: List<PressgridEntry> = emptyList(),
    val avgScore: Double = 0.0,
    val bestId: String = "",
    val worstId: String = "",
    val shareSpread: Double = 0.0,
    val scoreSpread: Double = 0.0,
    val nanItemTotal: Int = 0,
    val negativeItemTotal: Int = 0,
    val blankIdTotal: Int = 0,
    val messageKey: String = "",
)

/** 纯计算模型：无状态、不读系统钟、不做 IO，便于逐条对照单测。 */
object PressgridWeightModel {

    /** 条目校验归因：先判编号再判非数与负值，区分坏数据类型，便于登记侧分别返工。 */
    fun validityOf(item: PressgridItem): ItemValidity = when {
        item.id.isBlank() -> ItemValidity.BLANK_ID
        // 有限性口径与 isValid 对齐：NaN 与 ±∞ 都归非数值，避免两条同族校验对无穷宽严不一。
        !item.pressurePa.isFinite() || !item.laborHours.isFinite() -> ItemValidity.NAN_VALUE
        item.pressurePa < 0.0 || item.laborHours < 0.0 -> ItemValidity.NEGATIVE_VALUE
        else -> ItemValidity.VALID
    }

    /** 条目是否有效：编号为空、非数、负值、无穷大都剔除出排序，单独计数。 */
    fun isValid(item: PressgridItem): Boolean =
        item.id.isNotBlank() && item.pressurePa.isFinite() && item.laborHours.isFinite() &&
            item.pressurePa >= 0.0 && item.laborHours >= 0.0

    /** 压强归一：以本批最大压强为分母；最大压强不大于零时全体归一为零，避免除零。 */
    fun pressureNorm(pressurePa: Double, maxPressure: Double): Double =
        if (maxPressure > 0.0) pressurePa / maxPressure else 0.0

    /** 工时归一：工时越短得分越高，故取 1 减工时占比；最大工时不大于零时全体归一为零。 */
    fun laborNorm(laborHours: Double, maxHours: Double): Double =
        if (maxHours > 0.0) 1.0 - laborHours / maxHours else 0.0

    /** 压强加权项 = 压强权重 × 压强归一；加权项先落库，贡献占比再以此为分子。 */
    fun pressurePartOf(pressureNorm: Double, scheme: WeightScheme): Double =
        scheme.pressureWeight * pressureNorm

    /** 工时加权项 = 工时权重 × 工时归一；与压强加权项相加即合成总分。 */
    fun laborPartOf(laborNorm: Double, scheme: WeightScheme): Double =
        scheme.laborWeight * laborNorm

    /** 合成总分 = 压强加权项 + 工时加权项；权重在方案枚举内已配平。 */
    fun scoreOf(pressurePart: Double, laborPart: Double): Double = pressurePart + laborPart

    /**
     * 贡献分解：压强段占比 = 压强加权项 ÷ 总分；工时段占比同理。
     * 总分不大于零时两段都记零，避免零分条目出现除零占比；两段占比之和应回到 1。
     */
    fun sharesOf(score: Double, pressurePart: Double, laborPart: Double): Pair<Double, Double> {
        if (score <= 0.0) return 0.0 to 0.0
        return pressurePart / score to laborPart / score
    }

    /** 全量有效条目均分：条数为零时返回零，禁除零；均分口径用全量而非 TopK。 */
    fun averageScore(entries: List<PressgridEntry>): Double {
        if (entries.isEmpty()) return 0.0
        return entries.sumOf { it.score } / entries.size
    }

    /** 总分最高条目编号：空表返回空串；同分取排序靠前条目，与名次口径一致。 */
    fun bestIdOf(entries: List<PressgridEntry>): String =
        entries.firstOrNull()?.id ?: ""

    /** 压强段占比极差：最大压强占比减最小压强占比，用来观察一批条目是否同质；空表记零。 */
    fun shareSpreadOf(entries: List<PressgridEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val shares = entries.map { it.pressureShare }
        return (shares.maxOrNull() ?: 0.0) - (shares.minOrNull() ?: 0.0)
    }

    /** 总分极差：最高总分减最低总分，用来观察一批条目拉开差距的幅度；空表记零。 */
    fun scoreSpreadOf(entries: List<PressgridEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val scores = entries.map { it.score }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 末位条目编号：有序表末位即总分最低；空表返回空串，与 bestIdOf 口径对称。 */
    fun worstIdOf(entries: List<PressgridEntry>): String =
        entries.lastOrNull()?.id ?: ""

    /** 名次编号序列：只取编号按名次排列，供上层做名单注记，不夹带分数。 */
    fun rankIds(entries: List<PressgridEntry>): List<String> =
        entries.map { it.id }

    /** 最高总分：空表返回零，供与均分对照判断头部是否拉得开。 */
    fun maxScore(entries: List<PressgridEntry>): Double =
        entries.maxOfOrNull { it.score } ?: 0.0

    /** 最低总分：空表返回零，口径与 maxScore 对称。 */
    fun minScore(entries: List<PressgridEntry>): Double =
        entries.minOfOrNull { it.score } ?: 0.0

    /** TopK 是否取满：展示条数等于请求 K 且有效条目不少于 K；K 非正时视为未取满。 */
    fun isTopKFull(entries: List<PressgridEntry>, k: Int): Boolean =
        k > 0 && entries.size == k

    /** 按名次取条目：名次从 1 起；取不到返回 null 由调用方判空，本函数不造默认条目。 */
    fun entryAt(entries: List<PressgridEntry>, rank: Int): PressgridEntry? =
        entries.firstOrNull { it.rank == rank }

    /** 方案文案键：直接回传枚举内配平的键，避免上层再做方案分支查表。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.labelKey

    /** 按名次取总分：取不到名次返回零，供与 TopK 分数对照，不抛异常。 */
    fun scoreAt(entries: List<PressgridEntry>, rank: Int): Double =
        entryAt(entries, rank)?.score ?: 0.0

    /** TopK 截取：K 小于等于零视为不取；K 大于有效条数则取全部，不补空名次。 */
    fun topK(entries: List<PressgridEntry>, k: Int): List<PressgridEntry> {
        if (k <= 0) return emptyList()
        return entries.take(k)
    }

    /** 主排序：剔非法 → 归一 → 合成 → 降序稳定排序 → 编号 → 汇总均分与极差 → 截取 TopK。 */
    fun rank(items: List<PressgridItem>, scheme: WeightScheme, k: Int): PressgridResult {
        val valid = items.filter(::isValid)
        val invalid = items.size - valid.size
        val nanCount = items.count { validityOf(it) == ItemValidity.NAN_VALUE }
        val negativeCount = items.count { validityOf(it) == ItemValidity.NEGATIVE_VALUE }
        val blankIdCount = items.count { validityOf(it) == ItemValidity.BLANK_ID }
        if (valid.isEmpty()) {
            return PressgridResult(
                scheme = scheme,
                totalItems = items.size,
                validItems = 0,
                invalidItems = invalid,
                entries = emptyList(),
                nanItemTotal = nanCount,
                negativeItemTotal = negativeCount,
                blankIdTotal = blankIdCount,
                messageKey = "pressgrid.rank.empty",
            )
        }
        val maxPressure = valid.maxOf { it.pressurePa }
        val maxHours = valid.maxOf { it.laborHours }
        val ordered = valid.map { item ->
            val pNorm = pressureNorm(item.pressurePa, maxPressure)
            val lNorm = laborNorm(item.laborHours, maxHours)
            val pPart = pressurePartOf(pNorm, scheme)
            val lPart = laborPartOf(lNorm, scheme)
            val score = scoreOf(pPart, lPart)
            val (pShare, lShare) = sharesOf(score, pPart, lPart)
            PressgridEntry(
                rank = 0,
                id = item.id,
                score = score,
                pressureNorm = pNorm,
                laborNorm = lNorm,
                pressurePart = pPart,
                laborPart = lPart,
                pressureShare = pShare,
                laborShare = lShare,
            )
        }.sortedByDescending { it.score }
        val numbered = ordered.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        return PressgridResult(
            scheme = scheme,
            totalItems = items.size,
            validItems = valid.size,
            invalidItems = invalid,
            entries = topK(numbered, k),
            avgScore = averageScore(numbered),
            bestId = bestIdOf(numbered),
            worstId = worstIdOf(numbered),
            shareSpread = shareSpreadOf(numbered),
            scoreSpread = scoreSpreadOf(numbered),
            nanItemTotal = nanCount,
            negativeItemTotal = negativeCount,
            blankIdTotal = blankIdCount,
            messageKey = "pressgrid.rank.ready",
        )
    }
}
