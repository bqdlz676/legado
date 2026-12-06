package io.legado.app.core.geo.place.ancient

/**
 * 古地名今地映射门面：古名 → 置信度排序的今名候选；查不到保留原样并留痕。
 *
 * 为什么归 core：本件只做纯计算与回执归类，不读时钟、不读网络、不查库表；
 * 纯度闸：不 import android / androidx / java.io / java.time / coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 表册默认回退 [AncientTable.SAMPLE]；外部多源汇总表册可经 [records] 注入。
 * - 命中时回执带全量排序候选与首条最可信今地；查无时古名原样保留，trace 留痕。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟；预留位供后续回执加盖时间。
 */
object AncientNameLookup {

    /**
     * 查询主入口：古名原文 + 记录快照 + 入参时间戳，出封闭结论。
     *
     * @param ancientName 待查古地名；null 按空名兜底。
     * @param records 古名映射记录快照；缺省用内置样本表。
     * @param nowMs 调用方传入时间戳；本包不读系统钟，同输入两次结论逐位一致。
     */
    fun lookup(
        ancientName: String?,
        records: List<AncientRecord> = AncientTable.SAMPLE,
        nowMs: Long,
    ): AncientResult {
        // nowMs 预留位：纯计算件当前不产生带时间的回执；保留入参避免后续扩展改签名，
        // 且本件不因此偷偷调用系统钟。
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return AncientResolver.resolve(ancientName, records)
    }
}
