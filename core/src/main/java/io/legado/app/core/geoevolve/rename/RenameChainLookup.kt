package io.legado.app.core.geoevolve.rename

/**
 * 地名沿革映射门面：古名 → 链径排序后的今名候选；查不到保留古名并留痕。
 *
 * 为什么归 core：本件只做纯计算与回执归类，不读时钟、不读网络、不查库表；
 * 纯度闸：不 import android / androidx / java.io / java.time / coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 链册默认回退 [RenameTable.SAMPLE]；外部多源汇总链册可经 [links] 注入。
 * - 一名多地全量候选回交上层；查无时古名原样保留，trace 留痕。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟；预留位供后续回执加盖时间。
 */
object RenameChainLookup {

    /**
     * 查询主入口：古名原文 + 链环节快照 + 入参时间戳，出封闭结论。
     *
     * @param ancient 待查古地名；null 按空名兜底。
     * @param links 沿革链环节快照；缺省用内置样本表。
     * @param nowMs 调用方传入时间戳；本包不读系统钟，同输入两次结论逐位一致。
     */
    fun lookup(
        ancient: String?,
        links: List<RenameLink> = RenameTable.SAMPLE,
        nowMs: Long,
    ): RenameOutcome {
        // nowMs 预留位：纯计算件当前不产生带时间的回执；保留入参避免后续扩展改签名，
        // 且本件不因此偷偷调用系统钟。
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return RenameResolver.resolve(ancient, links)
    }
}
