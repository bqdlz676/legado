// 文件：BookstackweightHost.kt
// 职责：双权重排序执行层；归一化、加权、贡献分解、段内名次、同分次序与 TopK 截取。
package io.legado.app.core.host.bookstackweight

/**
 * 书院排序宿主。
 * 为什么归一化用组内最大值：席数与藏书量纲不同，先各自折算到 0 到 1 段，再加权才可比；
 * 适用条件：条目可为空，负值与超上限值在入口截零截断，全程不抛异常。
 */
class BookstackweightHost {

    /**
     * 主入口：按指定方案排序并截取 TopK。
     * 为什么先清洗再归一化：讹录值若进入最大值统计，会把其余条目段得分压成近零；
     * 因此每条先截到合法区间，再算组内最大。
     */
    fun rank(
        entries: List<BookstackweightEntry>,
        scheme: BookstackweightScheme,
        topK: Int
    ): BookstackweightResult {
        // 空列表回空结果对象：不报错、不抛异常，注记层据此显示空态
        if (entries.isEmpty()) {
            return BookstackweightResult.invalid(
                BookstackweightIssue.EMPTY_ENTRIES,
                "条目列表为空，回空排序结果"
            )
        }

        // TopK 口径：非正条数视为未给，回默认条数；不允许截取负数名次
        val safeK = if (topK < BookstackweightEntry.MIN_TOP_K) {
            BookstackweightEntry.DEFAULT_TOP_K
        } else {
            topK
        }

        // 权重口径自检：方案权重之和须为 1；不闭合时注记存疑，仍按给定权重算，不改写方案
        val schemeNote = if (scheme.weightsClosed()) {
            "权重口径闭合"
        } else {
            "权重之和不为一，总分口径存疑"
        }

        // 第一步：清洗条目。负值截零，超上限截断，标识与原名保留，并记录是否被截断
        val cleaned = entries.map { clean(it) }
        val clampedCount = cleaned.count { it.clamped }

        // 第二步：组内最大值。最大值为 0 说明整组该项皆空，段得分统一记 0，不做除零
        val maxSeats = cleaned.maxOf { it.entry.seats }
        val maxBooks = cleaned.maxOf { it.entry.books }

        // 第三步：逐条归一化、加权与贡献分解
        val scored = cleaned.map { packed ->
            val entry = packed.entry
            val seatScore = normalizeSegment(entry.seats, maxSeats)
            val bookScore = normalizeSegment(entry.books, maxBooks)

            // 加权贡献：段得分乘方案权重；两段权重之和为 1，总分落在 0 到 1
            val seatContrib = scheme.weightSeat * seatScore
            val bookContrib = scheme.weightBook * bookScore
            val total = seatContrib + bookContrib

            // 贡献占比：本条总贡献为 0 时两段占比均记 0，不做除零
            val seatShare = if (total > 0.0) seatContrib / total else 0.0
            val bookShare = if (total > 0.0) bookContrib / total else 0.0

            BookstackweightScore(
                rank = 0,
                id = entry.id,
                name = entry.name,
                seats = entry.seats,
                books = entry.books,
                seatScore = seatScore,
                bookScore = bookScore,
                seatContrib = seatContrib,
                bookContrib = bookContrib,
                seatShare = seatShare,
                bookShare = bookShare,
                total = total,
                seatRank = 0,
                bookRank = 0,
                grade = gradeOf(total),
                seatPercent = percentOf(seatShare),
                bookPercent = percentOf(bookShare),
                seatGap = 0.0,
                bookGap = 0.0,
                seatLeader = false,
                bookLeader = false,
                clamped = packed.clamped,
                entryLabel = classifyEntry(entry)
            )
        }

        // 第四步：段内名次与段首差距。座席段与藏书段各自按段得分降序定位；
        // 差距为本条段得分与段首之差，0 即段首，便于看出条目在单项上的落后幅度
        val seatOrder = scored.sortedByDescending { it.seatScore }
        val bookOrder = scored.sortedByDescending { it.bookScore }
        val seatRankMap = seatOrder.mapIndexed { index, score -> score.id to index + 1 }.toMap()
        val bookRankMap = bookOrder.mapIndexed { index, score -> score.id to index + 1 }.toMap()
        val topSeatScore = seatOrder.firstOrNull()?.seatScore ?: 0.0
        val topBookScore = bookOrder.firstOrNull()?.bookScore ?: 0.0
        val ranked = scored.map { score ->
            val seatRank = seatRankMap[score.id] ?: 0
            val bookRank = bookRankMap[score.id] ?: 0
            score.copy(
                seatRank = seatRank,
                bookRank = bookRank,
                seatGap = topSeatScore - score.seatScore,
                bookGap = topBookScore - score.bookScore,
                seatLeader = seatRank == 1,
                bookLeader = bookRank == 1
            )
        }

        // 第五步：总分排序。总分降序为先；同分按席数降序；再同按名称升序，保证次序稳定可复现
        val sorted = sortFinal(ranked)

        // 段首条目计数：拿下任一段第一的条目单列，供注记层标出单项强项
        val leaderCount = leadersOf(ranked).size

        // 第六步：截取 TopK 并重排名次；名次从 1 起编，截不足 K 条时按实有条数回
        val top = sorted.take(safeK).mapIndexed { index, score ->
            score.copy(rank = index + 1)
        }

        val note = "按${scheme.label}方案排序，${scheme.description}；$schemeNote"
        return BookstackweightResult.ok(
            schemeLabel = scheme.label,
            schemeDescription = scheme.description,
            weightSeat = scheme.weightSeat,
            weightBook = scheme.weightBook,
            topK = top.size,
            entryCount = entries.size,
            clampedCount = clampedCount,
            leaderCount = leaderCount,
            scores = top,
            note = note
        )
    }

    /**
     * 条目清洗结果载体。
     * 为什么把截断标记随条目一起带出：结果层需知道某条是否经过兜底，便于回查讹录。
     */
    private data class CleanPack(val entry: BookstackweightEntry, val clamped: Boolean)

    /**
     * 条目清洗。
     * 为什么用 coerceIn 截断：负值视为讹录归 0，超上限视为册席混填归上限；
     * 不剔除条目，保证原始条目数在结果中可追溯。
     */
    private fun clean(entry: BookstackweightEntry): CleanPack {
        val seats = entry.seats.coerceIn(0, BookstackweightEntry.MAX_COUNT)
        val books = entry.books.coerceIn(0, BookstackweightEntry.MAX_COUNT)
        val clamped = seats != entry.seats || books != entry.books
        return CleanPack(entry.copy(seats = seats, books = books), clamped)
    }

    /**
     * 总分次序比较。
     * 为什么抽成独立函数：排序键层级固定（总分、席数、名称），独立出来便于复核同分规则；
     * 适用条件：名称升序为末位兜底，避免两条完全同分时次序随输入顺序漂移。
     */
    private fun sortFinal(scores: List<BookstackweightScore>): List<BookstackweightScore> =
        scores.sortedWith(
            compareByDescending<BookstackweightScore> { it.total }
                .thenByDescending { it.seats }
                .thenBy { it.name }
        )

    /**
     * 段得分归一化。
     * 为什么最大值为 0 时回 0：整组该项皆空，段得分无参照，不做除零；
     * 适用条件：入参已在清洗步截到非负区间。
     */
    private fun normalizeSegment(value: Int, max: Int): Double =
        if (max > 0) value.toDouble() / max else 0.0

    /**
     * 条目口径标签。
     * 为什么分四档：席藏俱无的条目在排序中两段皆零，注记层需与有规模条目区分；
     * 适用条件：标签只看清洗后的非负计数，不看原始讹录值。
     */
    private fun classifyEntry(entry: BookstackweightEntry): String = when {
        entry.isEmptyEntry() -> "席藏俱无"
        entry.hasSeats() && entry.hasBooks() -> "席藏俱备"
        entry.hasSeats() -> "有席无藏"
        else -> "有藏无席"
    }

    // 段首条目筛选：拿下任一段第一的条目归入此列，供 leaderCount 与注记层复用
    private fun leadersOf(scores: List<BookstackweightScore>): List<BookstackweightScore> =
        scores.filter { it.seatLeader || it.bookLeader }

    /**
     * 占比换算百分数。
     * 为什么单列换算：占比口径在结果层统一用 0 到 100，避免各处重复乘满值常数。
     */
    private fun percentOf(share: Double): Double = share * BookstackweightEntry.PERCENT_FULL

    /**
     * 总分等级。
     * 为什么分优中弱三档：高档席藏俱足可列重点，中档维持关注，低档分量偏薄需补录；
     * 阈值取加权总分口径，随方案权重联动而不随原始计数波动。
     */
    private fun gradeOf(total: Double): String = when {
        total >= BookstackweightEntry.GRADE_HIGH -> "优"
        total >= BookstackweightEntry.GRADE_MID -> "中"
        else -> "弱"
    }
}
