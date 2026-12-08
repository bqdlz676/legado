package io.legado.app.core.host.progressmerge.record

/**
 * 进度记录的逻辑时钟比较器（确定性全序；禁止随机数 / 哈希种子参与定序）。
 *
 * 定序口径：先比 [ProgressRecord.updatedAtMs]，时刻晚者为大；时刻相同再按
 * [ProgressRecord.deviceId] 字典序升序兜底。同一批候选在任意机器、任意运行次数下
 * 排序结果一致——并列时不依赖哈希种子或任何随机源，杜绝两次运行序不同。
 */
object RecordClock {

    /**
     * 比较结果：正 = a 晚于（或同时刻设备序大于）b；负反之；
     * 0 仅当时刻与设备标识全同。
     */
    fun compare(a: ProgressRecord, b: ProgressRecord): Int {
        val byTime = a.updatedAtMs.compareTo(b.updatedAtMs)
        if (byTime != 0) return byTime
        // 同时刻：设备标识字典序兜底，小者在前，保证全序可复现。
        return a.deviceId.compareTo(b.deviceId)
    }

    /** a 是否晚于 b（时钟序严格在后）。 */
    fun isAfter(a: ProgressRecord, b: ProgressRecord): Boolean = compare(a, b) > 0

    /** a 是否早于 b（时钟序严格在前）。 */
    fun isBefore(a: ProgressRecord, b: ProgressRecord): Boolean = compare(a, b) < 0

    /** 取时钟序更靠后的一条；并列按设备标识字典序小者定序；两条完全同键时返回 a。 */
    fun latestOf(a: ProgressRecord, b: ProgressRecord): ProgressRecord {
        val byTime = a.updatedAtMs.compareTo(b.updatedAtMs)
        if (byTime != 0) return if (byTime > 0) a else b
        return if (a.deviceId <= b.deviceId) a else b
    }
}
