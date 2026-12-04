package io.legado.app.core.text.layout.furniture

/**
 * 家具统计快照：书眉数、页码数、tightFit 次数、shrunk 次数、镜像次数。
 *
 * 〔口径〕统计只做不可变累加快照，不回写布局 / 落位 / 镜像结果；每次记录由上层把
 * 旧快照与新事件喂入，返回新快照。次数按事件计，不按页计。
 */
data class FurnitureStats(
    val headerCount: Int,
    val footerCount: Int,
    val pageNumberCount: Int,
    val tightFitCount: Int,
    val shrunkCount: Int,
    val mirrorCount: Int,
) {

    companion object {

        /** 空快照：各次数记 0。 */
        fun empty(): FurnitureStats =
            FurnitureStats(
                headerCount = 0,
                footerCount = 0,
                pageNumberCount = 0,
                tightFitCount = 0,
                shrunkCount = 0,
                mirrorCount = 0,
            )

        /**
         * 记一版页面家具总成：非空书眉 / 页脚各计一次；书眉线 tightFit 计一次。
         * 页码个数不在此计，归 [recordNumber] 按落位结果记。
         */
        fun recordSet(set: FurnitureSet, acc: FurnitureStats): FurnitureStats {
            val header = if (set.header != null && !set.header.isEmpty) 1 else 0
            val footer = if (set.footer != null && !set.footer.isEmpty) 1 else 0
            val tight = if (set.line?.tightFit == true) 1 else 0
            return acc.copy(
                headerCount = acc.headerCount + header,
                footerCount = acc.footerCount + footer,
                tightFitCount = acc.tightFitCount + tight,
            )
        }

        /** 记一次页码落位：页码数 +1；被缩字号再计 shrunk 一次。 */
        fun recordNumber(number: PageNumber, acc: FurnitureStats): FurnitureStats =
            acc.copy(
                pageNumberCount = acc.pageNumberCount + 1,
                shrunkCount = acc.shrunkCount + if (number.shrunk) 1 else 0,
            )

        /** 记一次对开镜像。 */
        fun recordMirror(acc: FurnitureStats): FurnitureStats =
            acc.copy(mirrorCount = acc.mirrorCount + 1)
    }
}
