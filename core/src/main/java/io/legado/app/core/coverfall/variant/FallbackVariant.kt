package io.legado.app.core.coverfall.variant

import kotlin.math.abs

/**
 * 封面兜底「变体选择」纯规则内核（纯 JVM，零平台依赖，可单测）。
 *
 * 为什么归 core：兜底方案除底色 / 纹样 / 字位外，还需要一组变体参数（底色档下标、纹样档
 * 下标、字位对齐、纹样密度）按 bookId 确定性轮换。本件只回答「某 bookId 落哪一组变体
 * 参数、各变体桶在样本里分布均不均匀」，出数值不出位图；不读时钟 / 随机数 / 存储。
 *
 * 〔确定性口径·冻结〕
 * - 散列复用 `core.coverfall.CoverFallback` 同一套 FNV-1a 32 位规范常数与回绕口径；
 *   不用 `String.hashCode`、不引入 `kotlin.random`、不读系统钟。同一 bookId 两次选择
 *   逐字段相等。
 * - 变体桶 = 散列 mod 表长；表长即变体组数。散列位段与桶选择不依赖入参顺序。
 *
 * 〔均匀性口径·冻结〕[uniformityCheck] 按样本 bookId 落桶计数，给出每桶期望数、最大偏离、
 * 均衡比（最少桶 / 最多桶，1 = 完全均匀）与是否达均衡线；均匀性是统计自检，不回改散列。
 *
 * 〔边界口径·冻结〕变体表为空、表内预设非法、bookId 为空、样本为空、变体桶数非法各有
 * 封闭 [VariantResult] 分支；禁 `null` 兜底、禁抛异常。
 */
object FallbackVariant {

    /** 均衡比达标线：最少桶 / 最多桶 ≥ 0.8 判均匀；取值为兜底观感口径，接线层可调。 */
    const val BALANCE_FLOOR: Double = 0.8

    /** FNV-1a 32 位初始偏移基线（FNV 规范常数；改动即历史变体分组全部漂移，禁调）。 */
    private const val FNV_OFFSET_BASIS: Long = 2166136261L

    /** FNV-1a 32 位质数（FNV 规范常数；改动即分组口径漂移，禁调）。 */
    private const val FNV_PRIME: Long = 16777619L

    /** 32 位掩码：乘 / 异或按低 32 位回绕。 */
    private const val MASK32: Long = 0xFFFFFFFFL

    /**
     * 一组变体预设：下标指向兜底主件的档位，密度为纹样覆盖度。
     *
     * @param presetId 预设序号（回源核对用）
     * @param backgroundIndex 底色档下标（须 ≥ 0）
     * @param patternIndex 纹样档下标（须 ≥ 0）
     * @param glyphAlign 字位对齐下标（须 ≥ 0）
     * @param ornamentDensity 纹样密度，须在 [0,1]
     * @param label 预设人读名
     */
    data class VariantPreset(
        val presetId: Int,
        val backgroundIndex: Int,
        val patternIndex: Int,
        val glyphAlign: Int,
        val ornamentDensity: Double,
        val label: String,
    )

    /**
     * 一次变体选择结论。
     *
     * @param bookId 书籍唯一标识（回传留痕）
     * @param preset 命中的变体预设
     * @param bucketIndex 命中桶下标（0 起）
     * @param hashKey 裁决所用 FNV-1a 散列值（十六进制可回查）
     */
    data class VariantSelection(
        val bookId: String,
        val preset: VariantPreset,
        val bucketIndex: Int,
        val hashKey: Long,
    )

    /**
     * 均匀性自检报告。
     *
     * @param variantCount 变体桶数
     * @param sampleSize 样本 bookId 数
     * @param counts 每桶样本数（下标与桶号对齐）
     * @param expectedPerBucket 每桶期望数 = 样本数 / 桶数
     * @param maxDeviation 单桶相对期望数的最大绝对偏离
     * @param balanceRatio 均衡比 = 最少桶 / 最多桶；全空样本为 1
     * @param balanced 均衡比是否达 [BALANCE_FLOOR]
     */
    data class UniformityReport(
        val variantCount: Int,
        val sampleSize: Int,
        val counts: List<Int>,
        val expectedPerBucket: Double,
        val maxDeviation: Double,
        val balanceRatio: Double,
        val balanced: Boolean,
    )

    /**
     * 变体封闭结果：选择 / 报告与五类拒绝态，穷尽无遗漏。
     */
    sealed class VariantResult {

        /** 选择成立：bookId 落到确定变体预设。 */
        data class Selected(val selection: VariantSelection) : VariantResult()

        /** 均匀性自检成立：产出桶计数与均衡指标。 */
        data class Report(val report: UniformityReport) : VariantResult()

        /** 变体表为空：无预设可选；不猜默认表。 */
        data class EmptyTable(val reason: String) : VariantResult()

        /** 表内预设非法：下标为负或密度越界；不就近夹取。 */
        data class InvalidPreset(val reason: String) : VariantResult()

        /** bookId 为空：散列缺键；不猜默认 id。 */
        data class EmptyBookId(val reason: String) : VariantResult()

        /** 样本为空：无 bookId 可落桶。 */
        data class EmptyInput(val reason: String) : VariantResult()

        /** 变体桶数非法：≤ 0；不猜默认桶数。 */
        data class InvalidVariantCount(val reason: String) : VariantResult()
    }

    /**
     * 按 bookId 选择一组变体预设。
     *
     * 校验顺序固定：表空闸 → 预设合法性闸 → bookId 闸 → 散列取桶。纯函数，同输入两次
     * 逐项相等；不就地修改入参。
     *
     * @param bookId 书籍唯一标识；去空白后为空落 [VariantResult.EmptyBookId]
     * @param table 变体预设表；空表落 [VariantResult.EmptyTable]
     */
    fun select(bookId: String, table: List<VariantPreset>): VariantResult {
        if (table.isEmpty()) {
            return VariantResult.EmptyTable("变体表为空：无预设可选；须传入至少一组变体参数")
        }
        val badPreset = table.firstOrNull {
            it.backgroundIndex < 0 || it.patternIndex < 0 || it.glyphAlign < 0 ||
                !it.ornamentDensity.isFinite() ||
                it.ornamentDensity < 0.0 || it.ornamentDensity > 1.0
        }
        if (badPreset != null) {
            return VariantResult.InvalidPreset(
                "预设「${badPreset.label}」非法：bg=${badPreset.backgroundIndex}, " +
                    "pattern=${badPreset.patternIndex}, align=${badPreset.glyphAlign}, " +
                    "density=${badPreset.ornamentDensity}" +
                    "（下标须 ≥ 0，密度须在 [0,1]）；不就近夹取",
            )
        }
        val id = bookId.trim()
        if (id.isEmpty()) {
            return VariantResult.EmptyBookId("bookId 去空白后为空：无散列键；须上层回传非空 id")
        }

        val hashKey = stableHash(id)
        val bucketIndex = (hashKey mod table.size).toInt()
        return VariantResult.Selected(
            VariantSelection(
                bookId = id,
                preset = table[bucketIndex],
                bucketIndex = bucketIndex,
                hashKey = hashKey,
            ),
        )
    }

    /**
     * 对一批 bookId 做变体分布均匀性自检。
     *
     * 校验顺序固定：桶数闸 → 空样本闸 → 落桶计数 → 指标汇总。空白 bookId 按空串散列落桶，
     * 确定性不变；纯统计，不回改散列与选择结果。
     *
     * @param bookIds 样本 bookId 序列
     * @param variantCount 变体桶数，须 > 0
     */
    fun uniformityCheck(bookIds: List<String>, variantCount: Int): VariantResult {
        if (variantCount <= 0) {
            return VariantResult.InvalidVariantCount(
                "变体桶数为非正值：$variantCount（须 > 0）；不猜默认桶数",
            )
        }
        if (bookIds.isEmpty()) {
            return VariantResult.EmptyInput("样本 bookId 集为空，无对象可落桶")
        }

        val counts = IntArray(variantCount)
        for (id in bookIds) {
            val hashKey = stableHash(id.trim())
            val bucket = (hashKey mod variantCount).toInt()
            counts[bucket] += 1
        }

        val sampleSize = bookIds.size
        val expected = sampleSize.toDouble() / variantCount
        val countList = counts.toList()
        val maxDeviation = countList.maxOf { abs(it - expected) }
        val nonEmpty = countList.filter { it > 0 }
        val balanceRatio = when {
            nonEmpty.isEmpty() -> 1.0
            else -> nonEmpty.minOf { it }.toDouble() / countList.maxOf { it }
        }

        return VariantResult.Report(
            UniformityReport(
                variantCount = variantCount,
                sampleSize = sampleSize,
                counts = countList,
                expectedPerBucket = expected,
                maxDeviation = maxDeviation,
                balanceRatio = balanceRatio,
                balanced = balanceRatio >= BALANCE_FLOOR,
            ),
        )
    }

    /** 非负取模：散列为 32 位回绕值，mod 前先夹到非负，避免负数模出负下标。 */
    private infix fun Long.mod(n: Int): Int = ((this and MASK32) % n).toInt()

    /**
     * FNV-1a 32 位稳定散列：按 UTF-16 码元逐个异或再乘质数，低 32 位回绕。
     * 与 `CoverFallback` 同规范常数；不用 `String.hashCode`，不引入随机源。
     */
    private fun stableHash(text: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (unit in text) {
            hash = hash xor unit.code.toLong()
            hash = (hash * FNV_PRIME) and MASK32
        }
        return hash
    }

}
