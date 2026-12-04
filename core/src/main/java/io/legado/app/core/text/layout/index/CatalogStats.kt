package io.legado.app.core.text.layout.index

/**
 * 登记表统计只读快照。
 *
 * @property kernelCount 留存内核数（不含重复投递件）。
 * @property duplicatedCount 重复登记发生次数。
 * @property invalidCount 非法条目数（用途空白）。
 * @property issueCount 自检问题数（来自 [CheckResult]）。
 * @property topDegraded 降级标记最多的内核；并列时取包名字典序最前；全空表或无任何
 *   降级标记时为 null。
 */
data class CatalogStats(
    val kernelCount: Int,
    val duplicatedCount: Int,
    val invalidCount: Int,
    val issueCount: Int,
    val topDegraded: KernelMeta?,
) {

    companion object {
        /**
         * 统计汇总：与登记表、自检结果同源读数，不在统计层另立口径。
         */

        fun summarize(catalog: KernelCatalog, result: CheckResult): CatalogStats {
            val metas = catalog.all()
            val top = metas
                .filter { it.degrades.isNotEmpty() }
                .sortedWith(compareByDescending<KernelMeta> { it.degrades.size }.thenBy { it.pkg })
                .firstOrNull()

            return CatalogStats(
                kernelCount = metas.size,
                duplicatedCount = catalog.duplicatedCount,
                invalidCount = metas.count { it.invalid },
                issueCount = result.issues.size,
                topDegraded = top,
            )
        }
    }
}

