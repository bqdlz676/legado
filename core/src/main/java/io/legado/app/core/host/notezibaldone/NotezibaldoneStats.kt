package io.legado.app.core.host.notezibaldone

/**
 * 归档计数只读快照：事件、成功归档、平手兜底、零命中兜底、非法输入。
 * 统计与判定分离：只累计上报，不参与归档迁移。
 */
data class NotezibaldoneStats(
    val events: Long,
    val classified: Long,
    val tieResolved: Long,
    val zeroHit: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：五项归零，monoid 单位元。 */
        val Empty: NotezibaldoneStats = NotezibaldoneStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "classified" to classified.toInt(),
        "tieResolved" to tieResolved.toInt(),
        "zeroHit" to zeroHit.toInt(),
        "invalid" to invalid.toInt(),
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class NotezibaldoneStatsRecorder {

    private var events = 0L
    private var classified = 0L
    private var tieResolved = 0L
    private var zeroHit = 0L
    private var invalid = 0L

    fun recordEvent() {
        events++
    }

    fun recordClassified() {
        classified++
    }

    fun recordTie() {
        tieResolved++
    }

    fun recordZeroHit() {
        zeroHit++
    }

    fun recordInvalid() {
        invalid++
    }

    fun snapshot(): NotezibaldoneStats = NotezibaldoneStats(
        events,
        classified,
        tieResolved,
        zeroHit,
        invalid,
    )
}
