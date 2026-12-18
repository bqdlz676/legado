package io.legado.app.core.datamigrate.model

/**
 * 单条源数据条目（不可变纯数据；编排层只读，不就地改字段）。
 *
 * @param path 条目回源路径，同一份源数据内唯一；迁移 / 校验 / 回滚都按它对齐。
 * @param sizeBytes 条目字节量；负数不是合法体积，由上游保证，本机只做保底归零。
 * @param crc32 条目内容 32 位校验值；`-1` 表示当时未取到字节、未校验。
 */
data class SourceEntry(
    val path: String,
    val sizeBytes: Long,
    val crc32: Long,
)

/**
 * 源数据快照：迁移启动前对源数据取指纹，失败 / 回滚后据此核对源数据是否被改动。
 *
 * 为什么需要它：DL-MIGRATE-01 断言「迁移失败源数据完整」。内核不碰 IO，源数据是否完好
 * 由上层在失败后重新读一遍条目交给 [verify] 比对；指纹按路径排序后逐段拼接，
 * 同一份源数据在任何 JVM 实现上结果逐位一致，可跨版本回源核对。
 *
 * 口径冻结：指纹只认 `path:size:crc32` 三元组；条目顺序不参与比对（先排序再拼），
 * 改动拼接格式即历史快照全部不可校验，禁调。
 */
class SourceSnapshot(captured: List<SourceEntry>) {

    private val captured: List<SourceEntry> = captured.sortedBy { it.path }
    private val fingerprint: String = fingerprintOf(captured)

    /** 比对重读到的当前源数据是否与启动前快照一致；一致才说明源数据完整未被破坏。 */
    fun verify(current: List<SourceEntry>): Boolean =
        fingerprintOf(current.sortedBy { it.path }) == fingerprint

    /** 快照条目总字节量；空清单返回 0。 */
    val totalBytes: Long
        get() = captured.sumOf { it.sizeBytes.coerceAtLeast(0) }

    private fun fingerprintOf(list: List<SourceEntry>): String =
        list.joinToString("|") { "${it.path}:${it.sizeBytes}:${it.crc32}" }
}
