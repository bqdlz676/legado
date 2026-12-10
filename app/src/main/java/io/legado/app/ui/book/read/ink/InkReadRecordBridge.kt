package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.ReadRecord
import io.legado.app.data.entities.ReadRecordWeek
import java.time.ZoneId

/**
 * 阅读计时 → ReadRecord 周锚点链路 纯桥接（patch218 承接 D20 计时残余）。
 *
 * 职责：把一段入账时长按既有自然周口径归到 [ReadRecord.weekStart]（`week_start` 列），
 * 并累加 [ReadRecord.readTime] / 刷新 [ReadRecord.lastRead]。
 *
 * 边界（归位口径）：
 *  - 本件不触 DAO / AppDb / Room，只产出更新后的记录快照；持久化仍走既有
 *    `ReadRecord.saveWithCover(book, elapsed)` 链路；
 *  - 周历 / 周内判定 / 分钟取整全部复用既有 [ReadRecordWeek] 纯函数，不另造周历算法；
 *  - 不新建时长镜像字段，不在本件做按 `week_start` 分组的本周聚合查询（留数据域后续批次）。
 */
object InkReadRecordBridge {

    /**
     * 锚点现行判定：`weekStart > 0` 且 `nowMs` 落在 `[weekStart, 下周一 00:00)` 半开周内。
     * 锚点为 0（未归周）判否；跨周判否。
     */
    fun anchorCurrent(
        record: ReadRecord,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (record.weekStart <= 0L) return false
        return ReadRecordWeek.inWeek(nowMs, record.weekStart, zone)
    }

    /** 取 `nowMs` 所在自然周周一 00:00 锚点（epoch 毫秒）。 */
    fun currentAnchor(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        ReadRecordWeek.weekStartMillis(nowMs, zone)

    /**
     * 仅回填周锚点：按 `nowMs` 所在自然周重算周一锚点；其余字段不动。
     * 复用既有 `ReadRecord.assignWeekStart` 同口径（周一至周日）。
     */
    fun assignAnchor(
        record: ReadRecord,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ReadRecord =
        record.copy(weekStart = currentAnchor(nowMs, zone))

    /**
     * 入账一段阅读时长：
     *  1. `elapsedMs` 夹非负，负时长按 0 入账；
     *  2. 记录锚点已在本周则保留原锚点；未归周 / 跨周则重算本周一锚点回填；
     *  3. `readTime += elapsed`，`lastRead = nowMs`；快照字段不动。
     *
     * @return 更新后的记录快照；不落库，持久化交既有保存链。
     */
    fun accrue(
        record: ReadRecord,
        elapsedMs: Long,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ReadRecord {
        val elapsed = elapsedMs.coerceAtLeast(0L)
        val anchor = if (anchorCurrent(record, nowMs, zone)) {
            record.weekStart
        } else {
            currentAnchor(nowMs, zone)
        }
        return record.copy(
            weekStart = anchor,
            readTime = record.readTime + elapsed,
            lastRead = nowMs,
        )
    }

    /** 一段时长折算落账分钟：按分钟向下取整，不足一分钟不计；负时长夹 0。 */
    fun minutesOf(elapsedMs: Long): Long = ReadRecordWeek.minutesFloored(elapsedMs)
}
