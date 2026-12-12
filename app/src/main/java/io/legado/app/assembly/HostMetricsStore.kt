package io.legado.app.assembly

import java.io.File

/**
 * host 执行指标存储：把总线跑出来的真实数字落盘，重启后还能读回。
 *
 * 为什么必须落盘：器谱页三数（目录/已执行/失败）如果只存在内存里，
 * 每次进页面都归零，等于没测过。落盘之后这三个数才是「这台机器上真的跑过多少」。
 *
 * 设计约束：
 * - 纯 JVM：不引 Android、不引 org.json（单元测试里 org.json 是空桩，一调就抛）。
 * - 自写极简 JSON：schema 固定，读的时候只认自家字段，任何解析失败一律回落空表。
 * - 原子写：先写 .tmp 再 rename，避免进程被杀时留下半个文件。
 */
class HostMetricsStore(private val file: File) {

    /** 一次完整快照。 */
    data class Snapshot(
        val version: Int = VERSION,
        val total: Int = 0,
        val executed: Int = 0,
        val ok: Int = 0,
        val failed: Int = 0,
        val totalMs: Long = 0L,
        val domains: Map<String, Int> = emptyMap(),
        val failures: List<FailureRecord> = emptyList()
    )

    data class FailureRecord(
        val pkg: String,
        val stage: String,
        val reason: String
    )

    /**
     * 用一次批量执行的结果覆盖快照。
     *
     * 为什么是覆盖而不是累加：预热是「本机跑一遍」的事实，重复累加会把数字吹成假的。
     */
    fun saveFrom(report: HostBus.ExecReport, domains: Map<String, Int> = emptyMap()) {
        val snapshot = Snapshot(
            total = report.total,
            executed = report.executed,
            ok = report.ok,
            failed = report.failed,
            totalMs = report.totalMs,
            domains = domains,
            failures = report.failures.take(MAX_FAILURES).map {
                FailureRecord(it.pkg, it.stage ?: "", it.reason ?: "")
            }
        )
        write(snapshot)
    }

    /** 读快照；文件不存在、内容损坏、版本不认识，一律回落空表且不抛。 */
    fun load(): Snapshot {
        if (!file.exists() || file.length() == 0L) return Snapshot()
        val text = try {
            file.readText()
        } catch (t: Throwable) {
            return Snapshot()
        }
        return parse(text) ?: Snapshot()
    }

    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }

    private fun write(snapshot: Snapshot) {
        val text = render(snapshot)
        val parent = file.parentFile
        if (parent != null && !parent.exists()) runCatching { parent.mkdirs() }
        val tmp = File(file.absolutePath + ".tmp")
        try {
            tmp.writeText(text)
            // rename 在多数文件系统上是原子的；失败退化成直接覆盖，不抛。
            if (!tmp.renameTo(file)) {
                file.writeText(text)
                tmp.delete()
            }
        } catch (t: Throwable) {
            // 写盘失败只影响「下次进来数字还在不在」，绝不让它冒到调用方。
            runCatching { tmp.delete() }
        }
    }

    private fun render(s: Snapshot): String {
        val sb = StringBuilder(256)
        sb.append('{')
        sb.append("\"version\":").append(s.version).append(',')
        sb.append("\"total\":").append(s.total).append(',')
        sb.append("\"executed\":").append(s.executed).append(',')
        sb.append("\"ok\":").append(s.ok).append(',')
        sb.append("\"failed\":").append(s.failed).append(',')
        sb.append("\"totalMs\":").append(s.totalMs).append(',')
        sb.append("\"domains\":{")
        sb.append(
            s.domains.entries.joinToString(",") { (k, v) ->
                "\"${escape(k)}\":$v"
            }
        )
        sb.append("},\"failures\":[")
        sb.append(
            s.failures.joinToString(",") { f ->
                "{\"pkg\":\"${escape(f.pkg)}\",\"stage\":\"${escape(f.stage)}\",\"reason\":\"${escape(f.reason)}\"}"
            }
        )
        sb.append("]}")
        return sb.toString()
    }

    /** 解析自家 schema；任何必填字段缺失或非法都返回 null（调用方回落空表）。 */
    private fun parse(text: String): Snapshot? {
        val version = intOf(text, "version") ?: return null
        if (version != VERSION) return null
        val total = intOf(text, "total") ?: return null
        val executed = intOf(text, "executed") ?: return null
        val ok = intOf(text, "ok") ?: return null
        val failed = intOf(text, "failed") ?: return null
        val totalMs = longOf(text, "totalMs") ?: 0L
        val domains = DOMAIN_PAIR.findAll(domainBlock(text)).associate { m ->
            m.groupValues[1] to (m.groupValues[2].toIntOrNull() ?: 0)
        }
        val failures = FAILURE_OBJ.findAll(failureBlock(text)).mapNotNull { m ->
            val pkg = m.groupValues[1]
            if (pkg.isEmpty()) null
            else FailureRecord(pkg, m.groupValues[2], m.groupValues[3])
        }.toList()
        return Snapshot(version, total, executed, ok, failed, totalMs, domains, failures)
    }

    private fun domainBlock(text: String): String {
        val key = text.indexOf("\"domains\"")
        if (key < 0) return ""
        val open = text.indexOf('{', key)
        val close = text.indexOf('}', open + 1)
        return if (open >= 0 && close > open) text.substring(open + 1, close) else ""
    }

    private fun failureBlock(text: String): String {
        val key = text.indexOf("\"failures\"")
        if (key < 0) return ""
        val open = text.indexOf('[', key)
        val close = text.lastIndexOf(']')
        return if (open >= 0 && close > open) text.substring(open + 1, close) else ""
    }

    private fun intOf(text: String, key: String): Int? =
        Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull()

    private fun longOf(text: String, key: String): Long? =
        Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull()

    private fun escape(s: String): String = s
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", " ")
        .replace("\r", " ")

    companion object {
        /** schema 版本：字段增删时加一，旧快照自动作废回落空表。 */
        const val VERSION = 1

        /** 失败明细最多留 200 条，避免文件被 2236 条失败撑大。 */
        const val MAX_FAILURES = 200

        private val DOMAIN_PAIR = Regex("\"([^\"]+)\"\\s*:\\s*(\\d+)")
        private val FAILURE_OBJ = Regex(
            "\\{\"pkg\":\"([^\"]*)\",\"stage\":\"([^\"]*)\",\"reason\":\"([^\"]*)\"}"
        )

        /** Android 侧统一入口：指标文件固定落在 filesDir 下。 */
        fun fileFor(filesDir: File): File = File(filesDir, "host-metrics.json")
    }
}
