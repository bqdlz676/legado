package io.legado.app.core.host.readprogress

import io.legado.app.core.host.readprogress.ProgressEvent
import io.legado.app.core.host.readprogress.ProgressMark
import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ProgressState
import io.legado.app.core.host.readprogress.ReadProgressStats
import io.legado.app.core.host.readprogress.VolumePlan
import kotlin.math.max

/**
 * 进度与剩余计算状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 进度 / 剩余页折算、卷缺页占位与越界钳制收口在本类，接线侧只能发事件不能就地改进度；
 * 适用条件：纯 JVM 调度层，不持有 UI / 平台类型，不读系统时钟，浮点比较一律走容差）。
 *
 * 迁移要点（对应派单 §3 判据）：
 * - percent = 已读页数 / 总页数，恒 ∈ [0,1]；总页数为 0 记 0f 并进 Empty，不产生 NaN；
 * - remainingPages = 总页数 - 已读页数，不得为负，越界钳 0 并记 CLAMPED；
 * - 分卷进度按卷页数加权；卷页数缺失的卷记 -1f 占位并计 missingVolume，卷不丢；
 * - Update 章下标超总章数钳到末章并记 CLAMPED；
 * - 浮点比较一律走容差，本层不做 == 比 Float。
 */
class ReadProgressHost {

    /** 当前进度快照（不可变，外部只读）。 */
    var state: ProgressState = ProgressState(0f, 0, emptyList())
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ProgressStage = ProgressStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ProgressMark = ProgressMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadProgressStats = ReadProgressStats.Empty
        private set

    /** 分卷计划元数据：missing 表示卷章数或卷页数缺失。 */
    private data class Meta(val chapters: Int, val pages: Int, val missing: Boolean)

    private var metas: List<Meta> = emptyList()
    private var currentChapter: Int = 0
    private var currentPage: Int = 0
    private var hasPlan: Boolean = false
    private var missingInPlan: Int = 0

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ProgressEvent): ProgressState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ProgressEvent.SetPlan -> onSetPlan(event.volumes)
            is ProgressEvent.Update -> onUpdate(event.chapterIndex, event.pageInChapter)
            is ProgressEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onSetPlan(volumes: List<VolumePlan>): ProgressState {
        metas = volumes.map {
            Meta(
                chapters = it.chapterCount.coerceAtLeast(0),
                pages = it.pagesPerChapter.coerceAtLeast(0),
                missing = it.chapterCount <= 0 || it.pagesPerChapter <= 0,
            )
        }
        hasPlan = volumes.isNotEmpty()
        currentChapter = 0
        currentPage = 0
        missingInPlan = metas.count { it.missing }
        recompute()
        lastMark = ProgressMark.PLAIN
        stats = stats.copy(
            successCount = stats.successCount + 1,
            missingVolumeCount = missingInPlan,
        )
        return state
    }

    private fun onUpdate(chapterIndex: Int, pageInChapter: Int): ProgressState {
        if (!hasPlan) {
            lastMark = ProgressMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        var clamped = false
        val totalChapters = metas.sumOf { it.chapters }
        var chapter = chapterIndex
        if (totalChapters > 0 && (chapter < 0 || chapter >= totalChapters)) {
            chapter = chapter.coerceIn(0, totalChapters - 1)
            clamped = true
        }
        val located = locate(chapter)
        if (located == null) {
            lastMark = ProgressMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        val (volIndex, localChapter) = located
        val meta = metas[volIndex]
        var page = pageInChapter
        if (!meta.missing && meta.pages > 0) {
            if (page < 0 || page >= meta.pages) {
                page = page.coerceIn(0, meta.pages - 1)
                clamped = true
            }
        }
        currentChapter = chapter
        currentPage = page
        recompute()
        lastMark = when {
            clamped -> ProgressMark.CLAMPED
            meta.missing -> ProgressMark.MISSING_VOLUME
            else -> ProgressMark.PLAIN
        }
        if (clamped) stats = stats.copy(clampedCount = stats.clampedCount + 1)
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onDataMissing(reason: String): ProgressState {
        this.reason = reason
        stage = if (hasPlan) ProgressStage.Failed else ProgressStage.Empty
        lastMark = ProgressMark.PLAIN
        return state
    }

    /** 定位章下标所属卷与卷内章下标；越界返回 null。 */
    private fun locate(chapter: Int): Pair<Int, Int>? {
        var acc = 0
        metas.forEachIndexed { index, meta ->
            if (chapter < acc + meta.chapters) return index to chapter - acc
            acc += meta.chapters
        }
        return null
    }

    /** 按当前计划与位置重算进度快照；纯函数式归约，不读系统时钟。 */
    private fun recompute() {
        if (!hasPlan) {
            state = ProgressState(0f, 0, emptyList())
            stage = ProgressStage.Empty
            return
        }
        val totalPages = metas.sumOf { if (it.missing) 0 else it.chapters * it.pages }
        val located = locate(currentChapter)
        val currentVol = located?.first ?: -1

        var readPages = 0
        val perVolume = metas.mapIndexed { index, meta ->
            when {
                meta.missing -> -1f
                index < currentVol -> {
                    readPages += meta.chapters * meta.pages
                    1f
                }
                index == currentVol && located != null -> {
                    val localChapter = located.second
                    val volRead = localChapter * meta.pages + currentPage
                    readPages += volRead
                    (volRead.toFloat() / meta.pages).coerceIn(0f, 1f)
                }
                else -> 0f
            }
        }

        val percent = if (totalPages == 0) {
            0f
        } else {
            (readPages.toFloat() / totalPages).coerceIn(0f, 1f)
        }
        val rawRemaining = totalPages - readPages
        val remaining = max(0, rawRemaining)
        if (rawRemaining < 0) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        state = ProgressState(percent = percent, remainingPages = remaining, perVolume = perVolume)

        val anyMissing = metas.any { it.missing }
        stage = when {
            totalPages == 0 -> ProgressStage.Empty
            anyMissing -> ProgressStage.Degraded
            else -> ProgressStage.Ready
        }
    }

    companion object {
        /** 浮点断言容差：测试与后续接线统一口径。 */
        const val EPSILON: Float = 1e-4f

        /** 占位值：缺页数卷在 perVolume 中的语义空位。 */
        const val MISSING_SLOT: Float = -1f
    }
}
