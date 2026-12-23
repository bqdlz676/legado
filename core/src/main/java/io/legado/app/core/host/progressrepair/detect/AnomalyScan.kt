package io.legado.app.core.host.progressrepair.detect

/**
 * 同一本书的一次进度快照（纯 JVM 纯数据；本包独立声明字段，
 * 不引用 progressguard / progressmerge 既有件，避免跨层耦合）。
 *
 * @property bookId 书籍唯一标识；trim 后为空由扫描器判非法。
 * @property chapter 章序（0 起全量下标）。
 * @property charOffset 章内字符下标（半开位置）。
 * @property updatedAtMs 记录时刻（毫秒，调用方注入；本层不读系统钟）。
 * @property totalChapters 已知总章数；-1 表示未知，未知时不做章数上界与缩水比对。
 */
data class ProgressSnapshot(
    val bookId: String,
    val chapter: Int,
    val charOffset: Int,
    val updatedAtMs: Long,
    val totalChapters: Int,
) {
    /** 归一化书 id；比对统一走 trim，避免首尾空白造成伪不同书。 */
    val normalizedBookId: String get() = bookId.trim()

    /** 位置是否与另一快照同章同下标（时刻 / 总章数不参与位置比对）。 */
    fun samePositionAs(other: ProgressSnapshot): Boolean =
        chapter == other.chapter && charOffset == other.charOffset
}

/**
 * 一条异常命中；四类异常各自带上可回源的证据字段，未用到的证据位放兜底值 -1。
 *
 * @property kind 异常类别。
 * @property bookId 归一化后的书 id。
 * @property oldChapter 比对旧件章序；不适用时为 -1。
 * @property newChapter 比对新件章序；不适用时为 -1。
 * @property oldOffset 比对旧件下标；不适用时为 -1。
 * @property newOffset 比对新件下标；不适用时为 -1。
 * @property oldTotalChapters 旧件登记总章数；未知 / 不适用为 -1。
 * @property newTotalChapters 新件登记总章数；未知 / 不适用为 -1。
 * @property elapsedMs 两快照时刻间隔（毫秒）；不适用时为 -1。
 * @property detail 人读证据描述，留痕与报告层直接引用，禁空串。
 */
data class AnomalyHit(
    val kind: AnomalyKind,
    val bookId: String,
    val oldChapter: Int,
    val newChapter: Int,
    val oldOffset: Int,
    val newOffset: Int,
    val oldTotalChapters: Int,
    val newTotalChapters: Int,
    val elapsedMs: Long,
    val detail: String,
)

/** 扫描结果：命中清单 + 扫描留痕；对外只读快照。 */
data class ScanResult(
    val hits: List<AnomalyHit>,
    val trace: AnomalyTrace,
)

/**
 * 异常扫描器：对同一本书的两条进度快照做比对，输出异常清单。
 * 纯计算、无 IO / 无随机 / 无系统钟；nowMs 由调用方入参。
 */
object AnomalyScan {
    // 时刻超前容差 5 分钟，与守卫层口径一致；超出即视为时间戳错位，跳过不判异常。
    private const val FUTURE_TOLERANCE_MS = 5L * 60L * 1000L

    /**
     * 比对一对快照。跳过情形（缺件 / 空白书号 / 非同书 / 时刻超前）全部记入
     * [AnomalyTrace.skippedReasons]，不抛异常；正常比对输出各类命中。
     */
    fun scan(
        previous: ProgressSnapshot?,
        current: ProgressSnapshot?,
        threshold: AnomalyThreshold,
        nowMs: Long,
    ): ScanResult {
        if (previous == null) {
            return ScanResult(emptyList(), AnomalyTrace.skipped("缺旧快照"))
        }
        if (current == null) {
            return ScanResult(emptyList(), AnomalyTrace.skipped("缺新快照"))
        }
        if (previous.normalizedBookId.isEmpty() || current.normalizedBookId.isEmpty()) {
            return ScanResult(emptyList(), AnomalyTrace.skipped("书标识空白"))
        }
        if (previous.normalizedBookId != current.normalizedBookId) {
            return ScanResult(
                emptyList(),
                AnomalyTrace.skipped("两快照非同书: ${previous.normalizedBookId} / ${current.normalizedBookId}"),
            )
        }
        if (current.updatedAtMs > nowMs + FUTURE_TOLERANCE_MS) {
            return ScanResult(emptyList(), AnomalyTrace.skipped("新快照时刻超前 nowMs"))
        }
        if (previous.updatedAtMs > nowMs + FUTURE_TOLERANCE_MS) {
            return ScanResult(emptyList(), AnomalyTrace.skipped("旧快照时刻超前 nowMs"))
        }

        val book = current.normalizedBookId
        val hits = mutableListOf<AnomalyHit>()

        // 1. 章序倒退：章序回退，或同章下标退步达到滞后阈值（含等号）。
        val chapterDrop = previous.chapter - current.chapter
        val offsetDrop = previous.charOffset - current.charOffset
        when {
            chapterDrop > 0 -> hits += AnomalyHit(
                kind = AnomalyKind.CHAPTER_BACKWARD,
                bookId = book,
                oldChapter = previous.chapter,
                newChapter = current.chapter,
                oldOffset = previous.charOffset,
                newOffset = current.charOffset,
                oldTotalChapters = previous.totalChapters,
                newTotalChapters = current.totalChapters,
                elapsedMs = -1L,
                detail = "章序由 ${previous.chapter} 退至 ${current.chapter}（回退 $chapterDrop 章）",
            )
            chapterDrop == 0 && offsetDrop >= threshold.regressOffsetLag -> hits += AnomalyHit(
                kind = AnomalyKind.CHAPTER_BACKWARD,
                bookId = book,
                oldChapter = previous.chapter,
                newChapter = current.chapter,
                oldOffset = previous.charOffset,
                newOffset = current.charOffset,
                oldTotalChapters = previous.totalChapters,
                newTotalChapters = current.totalChapters,
                elapsedMs = -1L,
                detail = "同章下标由 ${previous.charOffset} 退至 ${current.charOffset}（退步 $offsetDrop 字）",
            )
        }

        // 2. 下标越界：对新快照自检；下界（负章 / 负下标）始终校验，上界需总章数已知。
        val oobReasons = mutableListOf<String>()
        if (current.chapter < 0) oobReasons += "章序为负 ${current.chapter}"
        if (current.charOffset < 0) oobReasons += "下标为负 ${current.charOffset}"
        if (current.totalChapters >= 0 && current.chapter >= current.totalChapters) {
            oobReasons += "章序 ${current.chapter} 超总章数 ${current.totalChapters}"
        }
        if (oobReasons.isNotEmpty()) {
            hits += AnomalyHit(
                kind = AnomalyKind.INDEX_OUT_OF_RANGE,
                bookId = book,
                oldChapter = previous.chapter,
                newChapter = current.chapter,
                oldOffset = previous.charOffset,
                newOffset = current.charOffset,
                oldTotalChapters = previous.totalChapters,
                newTotalChapters = current.totalChapters,
                elapsedMs = -1L,
                detail = oobReasons.joinToString("；"),
            )
        }

        // 3. 进度停滞：间隔 ≥ 停滞窗口（含等号）且位置不变；时刻倒挂不判停滞。
        val elapsed = current.updatedAtMs - previous.updatedAtMs
        if (elapsed >= 0L && elapsed >= threshold.stallWindowMs && previous.samePositionAs(current)) {
            hits += AnomalyHit(
                kind = AnomalyKind.STALLED,
                bookId = book,
                oldChapter = previous.chapter,
                newChapter = current.chapter,
                oldOffset = previous.charOffset,
                newOffset = current.charOffset,
                oldTotalChapters = previous.totalChapters,
                newTotalChapters = current.totalChapters,
                elapsedMs = elapsed,
                detail = "间隔 ${elapsed}ms 仍停在第 ${current.chapter} 章下标 ${current.charOffset}",
            )
        }

        // 4. 章数缩水：两侧总章数均已知，且新件少于旧件。
        if (previous.totalChapters >= 0 && current.totalChapters >= 0 &&
            current.totalChapters < previous.totalChapters
        ) {
            hits += AnomalyHit(
                kind = AnomalyKind.CHAPTER_SHRINK,
                bookId = book,
                oldChapter = previous.chapter,
                newChapter = current.chapter,
                oldOffset = previous.charOffset,
                newOffset = current.charOffset,
                oldTotalChapters = previous.totalChapters,
                newTotalChapters = current.totalChapters,
                elapsedMs = -1L,
                detail = "总章数由 ${previous.totalChapters} 缩至 ${current.totalChapters}",
            )
        }

        return ScanResult(hits, AnomalyTrace(checkedCount = 1, hitCount = hits.size, skippedReasons = emptyList()))
    }
}
