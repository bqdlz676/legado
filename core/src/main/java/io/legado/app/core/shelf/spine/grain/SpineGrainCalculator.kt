package io.legado.app.core.shelf.spine.grain

import kotlin.math.max
import kotlin.math.min

/**
 * 纹理颗粒门面 · 书龄 + 分类 → 纹理强度 0..1（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出强度数值与分类基准表；颗粒绘制、墨爆粒子归接线层另单。
 *
 * 口径顺序：时间戳负值闸 → 书龄折算（越界负龄钳 0）→ 年龄分量 → 分类归并与确定性哈希
 * （同类去重）→ 加权合成 → 越界钳制。强度恒在 [0,1] 闭区间；不读系统钟、不引随机源。
 */
object SpineGrainCalculator {

    /**
     * 算单本书纹理强度。
     * @param book 输入快照（时间戳由上层注入）。
     * @return 两态互斥结果：算成 / 数据不足。
     */
    fun compute(book: SpineGrainBook): SpineGrainResult {
        // 负值闸：入库时间戳为负说明时间口径错乱；不按 0 时间静默兜底。
        if (book.addedTimeMs < 0L) {
            return SpineGrainResult.InsufficientData(
                "入库时间戳 ${book.addedTimeMs}ms（负），时间口径非法；须上层回传非负时间戳",
            )
        }
        // 负值闸：当前时间戳为负同理；nowMs 由注入方负责，本件不自行取钟。
        if (book.nowMs < 0L) {
            return SpineGrainResult.InsufficientData(
                "当前时间戳 ${book.nowMs}ms（负），时间口径非法；须上层注入非负 nowMs",
            )
        }

        // 书龄：nowMs - addedTimeMs；入库晚于当前时间属越界，钳为 0 而不是抛空或留负龄。
        val rawAge = book.nowMs - book.addedTimeMs
        val ageMs = max(0L, rawAge)

        // 年龄分量：书龄 / 满档书龄线性折算，再钳 0..1；超龄旧书分量饱和为 1。
        val ageRatio = ageMs.toFloat() / SpineGrainConstants.REF_AGE_MS.toFloat()
        val ageComponent = min(1f, max(0f, ageRatio))

        // 分类归并：空白折叠为默认分类；同类去重按归并后的键，不保留大小写 / 空白差异。
        val category = book.category.trim().ifBlank { SpineGrainConstants.DEFAULT_CATEGORY }
        val categoryComponent = categoryUnit(category)

        // 加权合成：年龄权重 + 分类权重；双权重和为 1，合成值再钳一道防浮点越界。
        val weighted = SpineGrainConstants.AGE_WEIGHT * ageComponent +
            SpineGrainConstants.CATEGORY_WEIGHT * categoryComponent
        val intensity = min(1f, max(0f, weighted))

        return SpineGrainResult.Computed(
            SpineGrainValue(
                id = book.id,
                category = category,
                ageMs = ageMs,
                ageComponent = ageComponent,
                categoryComponent = categoryComponent,
                intensity = intensity,
                deduplicated = true,
            ),
        )
    }

    /**
     * 批量算强度并出分类基准表；输入列表本身不被改写（纯函数）。
     * @return 报告：逐本结果 + 分类键 → 分类分量（同类同值，去重后基准）。
     */
    fun computeAll(books: List<SpineGrainBook>): SpineGrainReport {
        val entries = books.mapNotNull { book ->
            when (val result = compute(book)) {
                is SpineGrainResult.Computed -> result.value
                // 非法书不进报告条目；分类基准表也不含其键，避免半成品强度混入。
                is SpineGrainResult.InsufficientData -> null
            }
        }
        val profile = LinkedHashMap<String, Float>()
        entries.forEach { entry ->
            // 同分类键只记一次分量；后到同类书不覆盖首值，保证基准表确定可复现。
            profile.putIfAbsent(entry.category, entry.categoryComponent)
        }
        return SpineGrainReport(entries = entries, categoryProfile = profile)
    }

    /**
     * 分类分量：分类键确定性整型散列映射到 [0,1)。
     * 为什么不用随机 / 时间戳：同类书必须共用同一纹理基准，散列只依赖键本身，
     * 同键两次推演逐位一致；纯整型位运算，不碰随机源。
     */
    private fun categoryUnit(key: String): Float {
        var hash = 0L
        for (c in key) {
            hash = hash * SpineGrainConstants.CATEGORY_HASH_MULTIPLIER + c.code.toLong()
        }
        // 右移一位消去符号位，再按无符号长整型满档归一到 [0,1)。
        val unsigned = hash ushr 1
        return (unsigned.toDouble() / Long.MAX_VALUE.toDouble()).toFloat()
    }
}
