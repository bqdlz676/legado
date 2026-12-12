package io.legado.app.ui.book.read.stats

import io.legado.app.data.appDb
import io.legado.app.data.entities.ReadDailyRecord
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import splitties.init.appCtx
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 历史回灌：把事件流 JSONL 已留痕段推算成逐日明细，补进 `read_daily_records`。
 *
 * 定位（不造历史数值）：
 * - 只从既有事件留痕段聚合，不读 `readRecord` 累计快照、不猜占位；事件流保留窗口外的远古
 *   记录不补（仍由回落聚合 / 累计快照口径承接）。
 *
 * 幂等口径：
 * - 每轮先按上一轮 sidecar 记录的复合键清掉旧回灌行，再以事件流全量重算、REPLACE 写入；
 *   原生（本版起实时收口写入）行不在 sidecar 键集内，回灌重算不触碰、不翻倍；
 * - 删除 + 写入包在 Room 事务 [io.legado.app.data.dao.ReadDailyRecordDao.replaceBackfill] 内；
 *   写到一半中断，下一轮再清旧键并 REPLACE 重算，残留行被覆盖，不产生双份。
 *
 * 边界口径：
 * - 事件流缺失 / 读盘失败：不写库、不抛穿，统计页仍走既有回落口径，下一轮再试；
 * - 时间戳非法（起止 ≤ 0 或止 ≤ 起）：跳过该段；字数 / 页数负值按 0 收；
 * - 跨零点段：整段按收口时刻（endedAt）归本地日，不跨日切段（与 Room 写入侧同口径）；
 * - sidecar 损坏 / 读空：按「无旧回灌行」处理，不阻断本轮回灌。
 */
object ReadStatsBackfill {

    /** sidecar 文件名：记录上一轮回灌写入的复合键 `dayKey|bookUrl`。 */
    private const val SIDECAR_NAME = "backfilled.json"

    private val root: File by lazy { File(appCtx.filesDir, "read_stats") }
    private val sidecar: File by lazy { File(root, SIDECAR_NAME) }

    /** 进程内只确保一次；避免统计页每次装配都重扫事件流。 */
    @Volatile
    private var ensured = false

    /** 统计页装配前调用；全流程 `runCatching` 收口，异常不抛穿页面。 */
    fun ensure() {
        if (ensured) return
        ensured = true
        runCatching { run() }
    }

    /** sidecar 记录的上一轮回灌复合键；供读侧区分「回灌」与「原生逐日记录」。 */
    fun backfilledKeys(): Set<String> = runCatching {
        if (!sidecar.exists()) return@runCatching emptySet()
        GSON.fromJsonArray<String>(sidecar.readText()).getOrNull().orEmpty().toSet()
    }.getOrElse { emptySet() }

    private fun run() {
        val outcome = ReadStatsStore.load()
        val events = when (outcome) {
            // 留痕不可读：不造数据，保留既有 Room 行，下一轮再试。
            is ReadStatsStore.LoadOutcome.Failed -> return
            is ReadStatsStore.LoadOutcome.Ok -> outcome.events
        }
        if (events.isEmpty()) {
            clearPrevious()
            return
        }

        // 聚合：复合键 → 累计字段；书名 / 作者取段内非空回填，与实时收口写入侧同口径。
        val aggregates = LinkedHashMap<String, ReadDailyRecord>()
        events.forEach { event ->
            val duration = event.endedAt - event.startedAt
            // 非法时间戳：起 / 止 ≤ 0 或止 ≤ 起的段跳过；零时长且零字数的空段不落行。
            if (event.startedAt <= 0L || event.endedAt <= 0L) return@forEach
            if (duration <= 0L && event.charsRead <= 0) return@forEach

            val dayKey = LocalDate
                .ofInstant(Instant.ofEpochMilli(event.endedAt), ZoneId.systemDefault())
                .toString()
            val identity = event.bookUrl.ifBlank { event.bookName.ifBlank { event.id } }
            val composite = "$dayKey|$identity"
            val chars = event.charsRead.coerceAtLeast(0)
            val pages = event.pageCount.coerceAtLeast(0)
            val durationSafe = duration.coerceAtLeast(0L)

            val existing = aggregates[composite]
            if (existing == null) {
                aggregates[composite] = ReadDailyRecord(
                    dayKey = dayKey,
                    bookUrl = identity,
                    bookName = event.bookName,
                    author = event.author,
                    readTime = durationSafe,
                    charsRead = chars,
                    pages = pages,
                    sessionCount = 1,
                    lastSessionEnd = event.endedAt,
                    updatedAt = event.endedAt,
                )
            } else {
                aggregates[composite] = existing.copy(
                    readTime = existing.readTime + durationSafe,
                    charsRead = existing.charsRead + chars,
                    pages = existing.pages + pages,
                    sessionCount = existing.sessionCount + 1,
                    lastSessionEnd = maxOf(existing.lastSessionEnd, event.endedAt),
                    bookName = existing.bookName.ifBlank { event.bookName },
                    author = existing.author.ifBlank { event.author },
                    updatedAt = maxOf(existing.updatedAt, event.endedAt),
                )
            }
        }

        val oldKeys = backfilledKeys().toList()
        val records = aggregates.values.toList()
        // 事务内先清旧回灌键再 REPLACE 写入；原生行不在旧键集内，不受影响。
        appDb.readDailyRecordDao.replaceBackfill(oldKeys, records)
        writeSidecar(aggregates.keys.toList())
    }

    /** 事件流已空：清掉上一轮回灌行与 sidecar；原生行保留。 */
    private fun clearPrevious() {
        val oldKeys = backfilledKeys().toList()
        if (oldKeys.isNotEmpty()) appDb.readDailyRecordDao.deleteKeys(oldKeys)
        runCatching { sidecar.delete() }
    }

    private fun writeSidecar(keys: List<String>) {
        root.mkdirs()
        sidecar.writeText(GSON.toJson(keys))
    }
}
