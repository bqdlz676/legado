package io.legado.app.core.host.sourcehealth

import kotlin.math.max
import kotlin.math.min

/**
 * 书源健康度打分宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 打分口径：
 * - 成功率基数 = 成功 /（成功 + 失败）× 100；零记录记中性 50。
 * - 新鲜度扣减：有失败时，距最近失败越近扣得越多，10 小时以上扣减归零；
 *   失败时刻晚于 nowMs 按当前时刻钳制。
 * - 分数钳到 0..100，按阈值映射五级；名次按分数降序，等值按标识码点升序。
 * - Failed 为终端语义：除 DataMissing / Reset 外事件驳回不动。
 */
class SourcehealthHost {

    private val recorder = SourcehealthStatsRecorder()

    private var records: List<HealthRecord> = emptyList()
    private var state: HealthHostState = HealthHostState.Empty(emptyList(), 0)
    private var mark: HealthMark = HealthMark.OK

    /** 投递一个健康度事件，返回迁移回执。 */
    fun accept(event: HealthEvent): HealthResult {
        recorder.recordEvent()
        return when (event) {
            is HealthEvent.DataReady -> onReady(event.records, event.nowMs)
            is HealthEvent.Refresh -> onReady(event.records, event.nowMs)
            is HealthEvent.DataMissing -> onDataMissing(event.reason)
            is HealthEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SourcehealthStats = recorder.snapshot()

    private fun onReady(records: List<HealthRecord>, nowMs: Long): HealthResult {
        // Failed 为终端语义：Ready / Refresh 类事件先过守卫，被驳回不动状态。
        failedGuard()?.let { return it }
        this.records = records
        rebuild(nowMs)
        return result()
    }

    private fun onDataMissing(reason: String): HealthResult {
        state = HealthHostState.Failed(reason)
        mark = HealthMark.INVALID
        return HealthResult(state, mark, reason)
    }

    private fun onReset(): HealthResult {
        records = emptyList()
        state = HealthHostState.Empty(emptyList(), 0)
        mark = HealthMark.OK
        return HealthResult(state, mark, null)
    }

    private fun failedGuard(): HealthResult? {
        if (state !is HealthHostState.Failed) return null
        recorder.recordRejected()
        recorder.recordInvalid()
        return HealthResult(state, HealthMark.INVALID, "数据缺失态，事件被驳回")
    }

    private fun result(): HealthResult = HealthResult(state, mark, null)

    private fun rebuild(nowMs: Long) {
        var invalid = 0
        var broken = 0
        val scored = ArrayList<Scored>()
        for (record in records) {
            if (record.id.isEmpty() || record.success < 0 || record.failure < 0) {
                invalid++
                recorder.recordInvalid()
                continue
            }
            val total = record.success + record.failure
            val share = if (total > 0) record.success * 100 / total else 50
            val penalty = penalty(record, nowMs)
            val score = (share - penalty).coerceIn(0, 100)
            val grade = gradeOf(score)
            if (grade == HealthGrade.Broken) {
                broken++
                recorder.recordBroken()
            }
            scored.add(Scored(record.id, score, grade, share, penalty))
        }
        scored.sortWith(comparator())
        val ordered = scored.mapIndexed { index, item ->
            RankedHealth(index + 1, item.id, item.score, item.grade, item.share, item.penalty)
        }
        val next: HealthHostState = when {
            ordered.isEmpty() -> HealthHostState.Empty(ordered, invalid)
            invalid > 0 -> {
                recorder.recordDegraded()
                HealthHostState.Degraded(ordered, invalid)
            }
            else -> HealthHostState.Ready(ordered, invalid)
        }
        state = next
        mark = HealthMark.OK
    }

    private fun penalty(record: HealthRecord, nowMs: Long): Int {
        if (record.failure == 0) return 0
        val ageMs = max(0L, nowMs - record.lastFailAt)
        val ageHours = ageMs / 3_600_000L
        val raw = (ageHours * 3L).toInt()
        return max(0, 30 - raw)
    }

    private fun gradeOf(score: Int): HealthGrade = when {
        score >= 85 -> HealthGrade.Excellent
        score >= 70 -> HealthGrade.Good
        score >= 50 -> HealthGrade.Fair
        score >= 30 -> HealthGrade.Poor
        else -> HealthGrade.Broken
    }

    private fun comparator(): Comparator<Scored> = Comparator { a, b ->
        val byScore = b.score.compareTo(a.score)
        if (byScore != 0) return@Comparator byScore
        compareCodePoints(a.id, b.id)
    }

    private fun compareCodePoints(x: String, y: String): Int {
        val xp = codePoints(x)
        val yp = codePoints(y)
        val common = min(xp.size, yp.size)
        for (i in 0 until common) {
            if (xp[i] != yp[i]) return xp[i] - yp[i]
        }
        return xp.size - yp.size
    }

    private fun codePoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(cp)
            i += if (Character.isSupplementaryCodePoint(cp)) 2 else 1
        }
        return out
    }

    private data class Scored(
        val id: String,
        val score: Int,
        val grade: HealthGrade,
        val share: Int,
        val penalty: Int,
    )
}

/**
 * 健康度回执。
 *
 * @property state 迁移后的显式四态
 * @property mark 判定标记
 * @property reason 拦截原因；正常通过为 null
 */
data class HealthResult(
    val state: HealthHostState,
    val mark: HealthMark,
    val reason: String?,
)
