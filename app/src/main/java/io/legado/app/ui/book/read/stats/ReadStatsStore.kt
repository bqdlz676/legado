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
 * - 读侧逐行解码，脏行跳过；文件缺失 / 损坏回落空列表，不出空白态由上层兜底。
 */
object ReadStatsStore {

    /** 保留窗口：180 天；超窗段在刷盘剪枝时剔除。 */
    private const val RETENTION_MS: Long = 180L * 24 * 60 * 60 * 1000

    /** 触发整文件回写剪枝的条数闸口；低于它只追加不重写。 */
    private const val PRUNE_THRESHOLD: Int = 2000

    private val root: File by lazy { File(appCtx.filesDir, "read_stats") }
    private val file: File by lazy { File(root, "events.jsonl") }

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

    /** 全量读入留痕；文件缺失 / 解码失败回落空列表，脏行跳过不打断整批。 */
    @Synchronized
    fun load(): List<ReadStatsEvent> {
        if (!file.exists()) return emptyList()
        return runCatching {
            file.useLines { lines -> lines.mapNotNull { ReadStatsEvent.fromJson(it) } }
        }.getOrDefault(emptyList())
    }

    /**
     * 剪枝：条数超闸口时只保留窗口内段，整文件一次回写。
     * 回写先内存全量解码再落新内容；解码落空（文件损坏）时不动原文件，避免把坏库写成空库。
     */
    private fun pruneIfNeeded() {
        val all = load()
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
