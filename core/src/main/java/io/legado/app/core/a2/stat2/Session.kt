package io.legado.app.core.a2.stat2

/**
 * 阅读会话：起止时刻（epoch 毫秒）与净时长。
 *
 * 为什么显式记起止而不是只记时长：中断、挂起、跨零点都要靠两端时刻还原，
 * 时长只是派生量；只存时长会丢掉跨天切分与对账能力。
 *
 * @param startMillis 会话开始时刻 epoch 毫秒
 * @param endMillis 会话结束时刻 epoch 毫秒；早于开始判 invalid
 */
data class Session(
    val startMillis: Long,
    val endMillis: Long,
) {

    /** 非法：结束早于开始。时钟回拨或脏数据走这条，净时长记 0，不返负数污染累计。 */
    val invalid: Boolean get() = endMillis < startMillis

    /** 净时长毫秒；invalid 时为 0。 */
    val durationMillis: Long get() = if (invalid) 0L else endMillis - startMillis

    /**
     * 是否跨零点：起止落在不同自然日。
     *
     * 为什么按 UTC 日界切：内核不持有时区设定，按本地日界会把时区假设渗进来；
     * 时区归上层展示层换算，这里只按固定 24 小时日界判定是否跨天。
     */
    val split: Boolean
        get() = !invalid && epochDay(startMillis) != epochDay(endMillis)

    /** 派生一份只读报告：时长与两项标记一次取齐，避免上层重复判 invalid/split。 */
    fun report(): SessionReport = SessionReport(
        durationMillis = durationMillis,
        invalid = invalid,
        split = split,
    )

    companion object {
        /** 一日毫秒数；外露常量避免各层各写魔数。 */
        const val DAY_MILLIS: Long = 24L * 60 * 60 * 1000

        /** epoch 日序号；负数时刻按向下取整分日，截断除法会把前夜错划到前一天。 */
        fun epochDay(millis: Long): Long = floorDiv(millis, DAY_MILLIS)

        private fun floorDiv(a: Long, b: Long): Long {
            val q = a / b
            val r = a % b
            return if (r != 0L && a < 0L) q - 1 else q
        }
    }
}

/**
 * 会话画像只读快照：净时长 + invalid/split 标记。
 * 不可变一帧：标记在会话落定后不再变，对账基于同一帧数字。
 */
data class SessionReport(
    val durationMillis: Long,
    val invalid: Boolean,
    val split: Boolean,
)
