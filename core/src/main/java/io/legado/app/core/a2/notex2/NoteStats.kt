package io.legado.app.core.a2.notex2

/**
 * 笔记画像只读快照：笔记数、四型次数、四类边界计数。
 *
 * 为什么用不可变快照：计数在阅读链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param noteCount 已上报笔记条数（含不可落库的脏数据，便于看脏数据占比）
 * @param excerptCount 摘录条数
 * @param ideaCount 想法条数
 * @param annotationCount 批注条数
 * @param referenceCount 资料条数
 * @param emptyContentCount 无正文被拒次数
 * @param staleCount 锚点片段失效重截次数
 * @param clampedCount 锚点偏移越界被钳次数
 * @param invalidCount 型未知兜底与锚点不可用合计次数
 */
data class NoteStats(
    val noteCount: Long,
    val excerptCount: Long,
    val ideaCount: Long,
    val annotationCount: Long,
    val referenceCount: Long,
    val emptyContentCount: Long,
    val staleCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {

    companion object {
        /** 空基线：九项归零，避免下游对 null 快照拆字段。 */
        val Empty: NoteStats = NoteStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：笔记与锚点边界事件就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；型归并归 [NoteKind.parse]，锚点修正归 [Anchor]。
 */
class NoteStatsRecorder {

    private var noteCount = 0L
    private var excerptCount = 0L
    private var ideaCount = 0L
    private var annotationCount = 0L
    private var referenceCount = 0L
    private var emptyContentCount = 0L
    private var staleCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L

    /**
     * 上报一条笔记。
     *
     * 脏数据（无正文 / 型未知）同样计入 noteCount，但分别累加边界计数；
     * 不计入会让脏数据占比无从核对，落库与否归上层持久化层裁决。
     */
    fun record(note: Note) {
        noteCount++
        if (!note.invalid) {
            when (note.kind) {
                NoteKind.EXCERPT -> excerptCount++
                NoteKind.IDEA -> ideaCount++
                NoteKind.ANNOTATION -> annotationCount++
                NoteKind.REFERENCE -> referenceCount++
            }
        }
        if (note.emptyContent) emptyContentCount++
        if (note.invalid) invalidCount++
    }

    /** 上报一次锚点解析结果；stale / clamped / invalid 三类标记分别入账。 */
    fun recordAnchor(resolution: AnchorResolution) {
        if (resolution.stale) staleCount++
        if (resolution.clamped) clampedCount++
        if (resolution.invalid) invalidCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NoteStats = NoteStats(
        noteCount = noteCount,
        excerptCount = excerptCount,
        ideaCount = ideaCount,
        annotationCount = annotationCount,
        referenceCount = referenceCount,
        emptyContentCount = emptyContentCount,
        staleCount = staleCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
