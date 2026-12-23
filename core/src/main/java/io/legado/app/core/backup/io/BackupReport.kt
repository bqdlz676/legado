package io.legado.app.core.backup.io

/**
 * 一轮备份 / 恢复的结果计数。
 *
 * @param written 成功写入（或恢复）条数。
 * @param failed 失败条数。
 * @param bytes 本轮涉及的字节量。
 * @param durationMs 本轮耗时（毫秒），由接线层计时后填入，本结构不读时钟。
 */
data class BackupReport(
    val written: Int,
    val failed: Int,
    val bytes: Long,
    val durationMs: Long,
)

/**
 * 生成单行中文摘要：不含换行，可直接塞进列表项或通知文案。
 *
 * 摘要只做展示，不参与任何判定；数值口径与报告字段一一对应，避免文案与计数脱节。
 */
fun summarize(r: BackupReport): String =
    "备份摘要：写入 ${r.written} 条，失败 ${r.failed} 条，共 ${r.bytes} 字节，耗时 ${r.durationMs} 毫秒"

/**
 * 合并两份报告：计数与字节量相加，耗时取较大值。
 *
 * 结合律：整数加法与取最大值运算都满足结合律，因此
 * `merge(merge(a, b), c)` 与 `merge(a, merge(b, c))` 结果逐字段相等；
 * 多轮报告可以任意两两归并，合并顺序不影响最终结果。
 */
fun merge(a: BackupReport, b: BackupReport): BackupReport =
    BackupReport(
        written = a.written + b.written,
        failed = a.failed + b.failed,
        bytes = a.bytes + b.bytes,
        durationMs = maxOf(a.durationMs, b.durationMs),
    )
