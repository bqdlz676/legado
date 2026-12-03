package io.legado.app.core.lexicon.ref

/**
 * 已入账 / 未解对账：把条目索引的入账条数与 `_unresolved/` 台账的未解条数按域并排，
 * 供数据体检页看两域长尾余量。台账是只读汇总产物，本层只计数、不回写、不猜状态。
 *
 * 台账口径：`#` 注释行跳过；表头行（首列 `id`）跳过；其余非空数据行计一条未解。
 * reader 返 null 表示台账缺件 / 不可读：该域 `ledgerPresent = false`、未解记 0，
 * 不抛异常穿透（对齐缺数据兜底纪律）；条目侧入账数仍照索引实况给。
 */
object RefCoverage {

    /** 单域对账报告。 */
    data class Report(
        val domain: RefDomain,
        /** 条目索引已入账条数。 */
        val entered: Int,
        /** 台账登记未解条数；台账缺件记 0。 */
        val unresolved: Int,
        /** 台账是否在场；false 时 unresolved 为兜底 0，不可当作「零未解」。 */
        val ledgerPresent: Boolean,
    ) {
        /** 入账与未解合计，供总量对账。 */
        val total: Int get() = entered + unresolved
    }

    /** 典章台账 relPath。 */
    const val DIANZHANG_LEDGER_PATH = "_unresolved/dianzhang.tsv"

    /** 类书台账 relPath。 */
    const val LEISHU_LEDGER_PATH = "_unresolved/leishu.tsv"

    /**
     * 对账入口：[index] 供入账数，[reader] 按 relPath 给台账行序列；返两域报告，按域固定次序。
     */
    fun evaluate(
        index: RefIndex,
        reader: (String) -> Sequence<String>?,
    ): Map<RefDomain, Report> {
        // reader 取序列异常视同台账缺件，不抛穿透；与条目索引降级口径一致。
        val dzRows = runCatching { reader(DIANZHANG_LEDGER_PATH) }.getOrNull()
        val lsRows = runCatching { reader(LEISHU_LEDGER_PATH) }.getOrNull()
        val dz = evaluateOne(RefDomain.DIANZHANG, index.entryCount(RefDomain.DIANZHANG), dzRows)
        val ls = evaluateOne(RefDomain.LEISHU, index.entryCount(RefDomain.LEISHU), lsRows)
        return linkedMapOf(RefDomain.DIANZHANG to dz, RefDomain.LEISHU to ls)
    }

    /** 单域对账：台账 null 为缺件；空序列为在场空表。 */
    private fun evaluateOne(
        domain: RefDomain,
        entered: Int,
        rows: Sequence<String>?,
    ): Report {
        if (rows == null) {
            return Report(domain = domain, entered = entered, unresolved = 0, ledgerPresent = false)
        }
        var unresolved = 0
        rows.forEach { raw ->
            val line = raw.trimEnd('\r')
            if (line.isBlank()) return@forEach
            if (line.startsWith("#")) return@forEach
            val fields = line.split('\t')
            if (fields.firstOrNull() == "id") return@forEach
            if (fields.firstOrNull().isNullOrBlank()) return@forEach
            unresolved++
        }
        return Report(domain = domain, entered = entered, unresolved = unresolved, ledgerPresent = true)
    }
}
