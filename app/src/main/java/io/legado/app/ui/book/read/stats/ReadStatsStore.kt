package io.legado.app.ui.book.read.stats

import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 阅读留痕事件流落盘口：append-only JSONL，每行一条 [ReadStatsEvent]。
 *
 * 选型理由（表 vs 文件）：
 * - 事件流只增不改，统计页打开时一次性全量扫入内存聚合，无需关系查询 / 联表；
 * - 新开 Room 表必须同步 `AppDatabase` 实体注册、版本号与迁移 SQL，本轮不能本地编译
 *   验证 schema，且并发分支正在改 DAO；文件口不动数据库结构，迁移面为零；
 * - 事件量上限由保留窗口 + 条数闸口收口（见下），单文件体积可控。
 *
 * 刷盘口径：
 * - 采集侧不在每次翻页写盘；会话收口（切章 / 离屏）或长会话心跳段满，才把已成段事件批量追加；
 * - 追加单次 `FileOutputStream(true)` 整块写完，不逐行开关句柄；
 * - 剪枝：条数超 [PRUNE_THRESHOLD] 时回写剔除早于 [RETENTION_MS] 的旧段；保留窗口外的远古留痕不进统计。
 * - 读侧分态：文件缺失 = 无记录（[LoadOutcome.Ok] 空表）；读盘异常 / 整文件解码为空 =
 *   [LoadOutcome.Failed]，原因上屏，不与「无记录」混态，不填假数据。
 */
object ReadStatsStore {

    /** 保留窗口：180 天；超窗段在刷盘剪枝时剔除。 */
    private const val RETENTION_MS: Long = 180L * 24 * 60 * 60 * 1000

    /** 触发整文件回写剪枝的条数闸口；低于它只追加不重写。 */
    private const val PRUNE_THRESHOLD: Int = 2000

    private val root: File by lazy { File(appCtx.filesDir, "read_stats") }
    private val file: File by lazy { File(root, "events.jsonl") }

    /**
     * 读盘封闭两态：成功带出解码事件表（可为空）；失败带中文原因。
     * - [Ok.events] 为空且文件存在：有文件但无有效留痕；文件本身缺失也落此态空表。
     * - [Failed.reason]：读盘 IO 异常，或文件非空但整批解码落空（疑似损坏）；不抛穿透到页面。
     */
    sealed interface LoadOutcome {
        data class Ok(val events: List<ReadStatsEvent>) : LoadOutcome
        data class Failed(val reason: String) : LoadOutcome
    }

    /** 批量追加已成段事件；空列表不落盘。写入口径串行化，防并发追加交错行。 */
    @Synchronized
    fun append(events: List<ReadStatsEvent>) {
        if (events.isEmpty()) return
        runCatching {
            root.mkdirs()
            FileOutputStream(file, true).bufferedWriter().use { writer ->
                events.forEach { writer.append(it.toJson()).append('\n') }
            }
            pruneIfNeeded()
        }
    }

    /**
     * 全量读入留痕；分态返回：
     * - 文件缺失 → [LoadOutcome.Ok] 空表（尚无任何记录）；
     * - 读盘异常 → [LoadOutcome.Failed]，原因记异常类型；
     * - 文件非空但解码后 0 条 → [LoadOutcome.Failed]（疑似损坏，不把坏库当空库）；
     * - 正常解码 → [LoadOutcome.Ok]，脏行跳过不打断整批。
     */
    @Synchronized
    fun load(): LoadOutcome {
        if (!file.exists()) return LoadOutcome.Ok(emptyList())
        val raw = runCatching { file.readLines() }.getOrElse {
            return LoadOutcome.Failed("留痕文件不可读：${it.javaClass.simpleName}")
        }
        val decoded = raw.mapNotNull { ReadStatsEvent.fromJson(it) }
        if (raw.any { it.isNotBlank() } && decoded.isEmpty()) {
            return LoadOutcome.Failed("留痕记录解码为空，文件可能已损坏")
        }
        return LoadOutcome.Ok(decoded)
    }

    /**
     * 剪枝：条数超闸口时只保留窗口内段，整文件一次回写。
     * 回写先内存全量解码再落新内容；读取落空（文件损坏 / 异常）时不动原文件，避免把坏库写成空库。
     */
    private fun pruneIfNeeded() {
        val all = when (val outcome = load()) {
            is LoadOutcome.Ok -> outcome.events
            is LoadOutcome.Failed -> return
        }
        if (all.size <= PRUNE_THRESHOLD) return
        val cutoff = System.currentTimeMillis() - RETENTION_MS
        val kept = all.filter { it.endedAt >= cutoff }
        FileOutputStream(file, false).bufferedWriter().use { writer ->
            kept.forEach { writer.append(it.toJson()).append('\n') }
        }
    }

    /** 段标识生成：UUID 去横线，缩短落库串长；采集侧不自己拼时间戳哈希。 */
    internal fun newSessionId(): String = UUID.randomUUID().toString().replace("-", "")
}
