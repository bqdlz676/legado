package io.legado.app.core.host.lidcrackblank

/**
 * 印泥盒六种兜底注记——累计层。
 * 职责：统计六类兜底各命中几次、累计兜底条数，供看哪一类异常最常出现。
 * 为什么按类别码开定长数组：兜底类别固定六种，下标即类别码，对账时不用再映射名字。
 */

/**
 * 兜底统计摘要。
 * counts 下标 1–6 对应六类兜底；index 0 保留不用。
 */
data class LidCrackBlankStatsModel(
    val total: Int,
    val counts: List<Int>,
    val dominantKind: Int,
)

/** 兜底累计器：逐条入账，快照只读。 */
class LidCrackBlankStats {

    private var total: Int = 0
    private val counts: IntArray = IntArray(BLANK_TOO_TINY + 1)

    /** 入账一条兜底对象；类别码越界防御性忽略，不写数组。 */
    fun record(model: LidCrackBlankModel) {
        total += 1
        if (model.kind in BLANK_EMPTY_BODY..BLANK_TOO_TINY) {
            counts[model.kind] += 1
        }
    }

    /**
     * 取当前摘要，并找出命中最多的兜底类别。
     * 平局取类别码较小者：与分阶积压口径一致，避免同批数据结论随顺序漂移。
     */
    fun snapshot(): LidCrackBlankStatsModel {
        var dominant = 0
        var dominantCount = 0
        for (kind in BLANK_EMPTY_BODY..BLANK_TOO_TINY) {
            if (counts[kind] > dominantCount) {
                dominantCount = counts[kind]
                dominant = kind
            }
        }
        return LidCrackBlankStatsModel(
            total = total,
            counts = counts.toList(),
            dominantKind = dominant,
        )
    }

    /** 指定类别的命中次数，类别码越界返回 0。 */
    fun countOf(kind: Int): Int {
        return if (kind in BLANK_EMPTY_BODY..BLANK_TOO_TINY) counts[kind] else 0
    }

    /**
     * 指定类别占累计兜底的比例（0–1）。
     * 分母为累计总条数；无入账记 0，避免除零。
     */
    fun ratioOf(kind: Int): Double {
        if (total == 0) return 0.0
        return countOf(kind).toDouble() / total
    }

    /** 各类别占比序列，下标 1–6 与类别码对齐，供台账一次性铺比例条。 */
    fun ratios(): List<Double> {
        if (total == 0) return List(FALLBACK_KIND_COUNT + 1) { 0.0 }
        return counts.map { it.toDouble() / total }
    }

    /** 有命中记录的类别码列表，按类别码升序；空账返回空表。 */
    fun nonEmptyKinds(): List<Int> {
        return FALLBACK_KINDS.filter { counts[it] > 0 }
    }

    /** 命中最多类别的说明文案；空账返回空串。 */
    fun dominantDescription(): String {
        val dominant = snapshot().dominantKind
        return if (dominant == 0) "" else FALLBACK_DESCRIPTIONS[dominant] ?: ""
    }

    /** 台账是否为空，供上游决定是否铺兜底提示条。 */
    fun isEmpty(): Boolean = total == 0

    /** 占比序列之和，恒应等于 1（空账为 0）；留作对账自检口径。 */
    fun ratiosSum(): Double = ratios().sum()

    /** 从未命中的类别码列表，按类别码升序，供台账补空白档提示。 */
    fun zeroKinds(): List<Int> {
        return FALLBACK_KINDS.filter { counts[it] == 0 }
    }

    /** 指定类别命中占比的简写，供单档卡片直接取数。 */
    fun ratioOfKind(kind: Int): Double = ratioOf(kind)

    /** 有命中记录的类别与条数配对表，按类别码升序，供台账逐条铺账。 */
    fun hitLedger(): List<Pair<Int, Int>> = nonEmptyKinds().map { it to countOf(it) }

    /** 有命中记录的类别与占比配对表，供比例条卡片一次取全。 */
    fun ratioLedger(): List<Pair<Int, Double>> = nonEmptyKinds().map { it to ratioOf(it) }

    /** 累计兜底总条数只读别名，供外层不取快照直接取总数。 */
    fun totalHits(): Int = total

    /** 兜底类别数与台账条数是否一致：所有类别都有命中时返回 true。 */
    fun allKindsHit(): Boolean = zeroKinds().isEmpty()

    /** 有命中记录的类别个数，供台账抬头显示覆盖度。 */
    fun hitKindsCount(): Int = nonEmptyKinds().size

    /** 从未命中的类别个数，与 hitKindsCount 互补。 */
    fun zeroKindCount(): Int = zeroKinds().size

    /** 清空累计：换一批数据前调用，防止两批兜底记录串账。 */
    fun reset() {
        total = 0
        counts.fill(0)
    }
}
