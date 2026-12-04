package io.legado.app.core.a2.progress2

import kotlin.math.min

/**
 * 全书进度：按已读字数累计，不按章节数占比。
 *
 * 为什么不用章节数：不同章长短悬殊，翻完三个短章可能只读了全书一成，
 * 按章均摊会把进度虚抬；字数累计才贴合真实阅读量。本层只做比值与钳制，
 * 字数从哪里统计归上层排版引擎。
 *
 * @param value 0..100；非法总字数时恒 0
 * @param clamped 已读为负或超出总字数被钳到 0/100 时为 true
 * @param invalid 总字数 <=0 判 invalid：分母不存在，进度不参与对账
 */
data class Percent(
    val value: Double,
    val clamped: Boolean,
    val invalid: Boolean,
) {

    companion object {

        /** 非法基线：0%，供上层在目录字数未就绪时先占位，避免下游拆 null 快照。 */
        val Invalid: Percent = Percent(0.0, clamped = false, invalid = true)

        /**
         * 由累计字数算进度。
         *
         * @param completedChars 已读累计字数；负数按 0 钳，超出总字数按 100 钳
         * @param totalChars 全书总字数；<=0 判 invalid 返 [Invalid]
         */
        fun of(completedChars: Long, totalChars: Long): Percent {
            if (totalChars <= 0L) return Invalid

            var clamped = false
            var completed = completedChars
            if (completed < 0L) {
                completed = 0L
                clamped = true
            }

            var ratio = completed.toDouble() / totalChars.toDouble()
            if (ratio > 1.0) {
                ratio = 1.0
                clamped = true
            }
            if (ratio < 0.0) {
                ratio = 0.0
                clamped = true
            }

            return Percent(ratio * 100.0, clamped = clamped, invalid = false)
        }

        /** 100% 钳制上界；外露常量避免上层各写各的魔数。 */
        const val MAX_VALUE: Double = 100.0

        /** 按总字数取安全累计字数：已读超出总字数时截回总字数，供上层回写前对齐。 */
        fun cappedCompleted(completedChars: Long, totalChars: Long): Long {
            if (totalChars <= 0L) return 0L
            if (completedChars < 0L) return 0L
            return min(completedChars, totalChars)
        }
    }
}
