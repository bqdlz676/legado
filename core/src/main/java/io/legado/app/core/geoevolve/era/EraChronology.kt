package io.legado.app.core.geoevolve.era

/**
 * 朝代年号沿革门面：年号名消歧、年份归属、序列展开；查不到保留原样并留痕。
 *
 * 为什么归 core：本件只做纯计算与回执归类，不读时钟、不读网络、不查库表；
 * 纯度闸：不 import android / androidx / java.io / java.time / coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 表册默认回退 [EraTable.SAMPLE]；外部多源汇总表册可经 [records] 注入。
 * - 同元多条不擅自择一，出歧义态交上层语境裁决；查无原样留痕，不凭空补年号。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟；预留位供后续回执加盖时间。
 */
object EraChronology {

    /**
     * 按年号名查询主入口。
     *
     * @param name 待查年号名；null / 空白按空名兜底。
     * @param records 年号记录快照；缺省用内置样本表。
     * @param nowMs 调用方传入时间戳；本包不读系统钟，同输入两次结论逐位一致。
     */
    fun query(name: String?, records: List<EraReign> = EraTable.SAMPLE, nowMs: Long): EraQuery {
        // nowMs 预留位：纯计算件当前不产生带时间的回执；保留入参避免后续扩展改签名，
        // 且本件不因此偷偷调用系统钟。
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return EraResolver.resolveByName(name, records)
    }

    /**
     * 按公元年归属年号主入口。
     *
     * @param year 待归属公历年；公元前记负数。
     * @param records 年号记录快照；缺省用内置样本表。
     * @param nowMs 调用方传入时间戳；预留位，本件不读系统钟。
     */
    fun locate(year: Int, records: List<EraReign> = EraTable.SAMPLE, nowMs: Long): EraQuery {
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return EraResolver.locateYear(year, records)
    }

    /**
     * 年号序列展开主入口：按元年升序返回稳定序列。
     *
     * @param records 年号记录快照；缺省用内置样本表。
     * @param nowMs 调用方传入时间戳；预留位，本件不读系统钟。
     */
    fun ordered(records: List<EraReign> = EraTable.SAMPLE, nowMs: Long): List<EraReign> {
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return EraResolver.sequence(records)
    }
}
