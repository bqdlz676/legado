package io.legado.app.core.host.warfireblank

/**
 * 兜底结果批量统计。
 * 适用条件：输入为 resolve 产出的确定结果；空批返回零值汇总，不抛异常。
 * 职责：处置率、状态码分布、处置口径留痕，Host 只做单点归一化。
 */
object WarfireBlankStats {

    /** 汇总整批：handled 占比即处置率；byCode 按状态码计数。 */
    fun summarize(results: List<BlankResult>): BlankSummary {
        val handled = results.count { it.handled }
        val byCode = countByCode(results)
        return BlankSummary(
            total = results.size,
            handledCount = handled,
            recoveryRate = if (results.isEmpty()) 0.0 else handled.toDouble() / results.size,
            byCode = byCode,
            notes = results.map { it.note }
        )
    }

    /** 状态码分布：键为状态码，值为出现次数。 */
    fun countByCode(results: List<BlankResult>): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (r in results) {
            bucket[r.statusCode] = (bucket[r.statusCode] ?: 0) + 1
        }
        return bucket
    }

    /** 指定状态码出现条数；未出现返回 0。 */
    fun countCode(results: List<BlankResult>, code: Int): Int {
        return results.count { it.statusCode == code }
    }

    /** 处置率：handled 条数 / 总条数；空批返回 0.0。 */
    fun recoveryRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.handled }.toDouble() / results.size
    }

    /** 不安全条目条数：空墩台、录错、丢读数、超量程等需人工复核的情形。 */
    fun unsafeCount(results: List<BlankResult>): Int {
        return results.count { !it.safe }
    }

    /** 六种边界情形是否全部出现：用于验收批单覆盖度。 */
    fun coversAllKinds(results: List<BlankResult>): Boolean {
        val codes = results.map { it.statusCode }.toSet()
        return codes.contains(BlankCode.EMPTY) &&
            codes.contains(BlankCode.ZERO_FUEL) &&
            codes.contains(BlankCode.NEG_HEIGHT) &&
            codes.contains(BlankCode.ALL_NAN) &&
            codes.contains(BlankCode.HUGE) &&
            codes.contains(BlankCode.TINY)
    }

    /** 处置口径留痕清单：按顺序保留 note，供回放每条输入被如何兜底。 */
    fun notes(results: List<BlankResult>): List<String> {
        return results.map { it.note }
    }

    /** 数值全部有限的条目数：逐条过 Host.check，NaN/无穷不计入。 */
    fun finiteCount(results: List<BlankResult>): Int {
        return results.count { WarfireBlankHost.check(it).allFinite }
    }

    /** 可直接上屏的条目数：健全且安全的兜底结果。 */
    fun displayableCount(results: List<BlankResult>): Int {
        return results.count { WarfireBlankHost.check(it).displayable }
    }

    /** 安全条目数：与不安全条目互为补数。 */
    fun safeCount(results: List<BlankResult>): Int {
        return results.count { it.safe }
    }

    /** 不安全条目占比；空批返回 0.0。 */
    fun unsafeRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return unsafeCount(results).toDouble() / results.size
    }

    /** 六种情形覆盖表：键为状态码，值为是否出现；验收按此表核对覆盖度。 */
    fun coverageMap(results: List<BlankResult>): Map<Int, Boolean> {
        val codes = results.map { it.statusCode }.toSet()
        return linkedMapOf(
            BlankCode.EMPTY to codes.contains(BlankCode.EMPTY),
            BlankCode.ZERO_FUEL to codes.contains(BlankCode.ZERO_FUEL),
            BlankCode.NEG_HEIGHT to codes.contains(BlankCode.NEG_HEIGHT),
            BlankCode.ALL_NAN to codes.contains(BlankCode.ALL_NAN),
            BlankCode.HUGE to codes.contains(BlankCode.HUGE),
            BlankCode.TINY to codes.contains(BlankCode.TINY)
        )
    }
}
