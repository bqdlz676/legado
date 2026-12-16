package io.legado.app.core.text.layout.budget

/**
 * 单页耗时样本。
 *
 * 〔口径〕[millis] 为该页从排版到可绘制的墙钟毫秒数；[tier] 记录出样本时所处档位，
 * 供按档停留时长记账。样本只做记账与决策输入，不持有页内容引用。
 *
 * 〔钳制〕构造走 [of]：非有限值（NaN / 正负无穷）与负值一律钳到 0.0 并把 [clamped] 置真。
 * 为什么不抛：耗时采样来自不同接线路径，脏值（时钟回绕、未计量返回 NaN）不能让决策链路崩；
 * 钳 0 后按「未超预算」参与统计，同时 [clamped] 标记上交统计层留痕，不静默吞掉脏数据。
 */
data class LatencySample(
    val pageKey: String,
    val millis: Double,
    val tier: Tier,
    val clamped: Boolean,
) {

    companion object {

        /**
         * 构造样本并对耗时做钳制。
         *
         * @param pageKey 页标识，透传不改名（接线层已有页序口径）。
         * @param millis 原始耗时毫秒；非有限或负值钳 0.0。
         * @param tier 出样本时所处档位。
         */
        fun of(pageKey: String, millis: Double, tier: Tier): LatencySample {
            val finite = millis.isFinite()
            val clamped = !finite || millis < 0.0
            val safeMillis = if (clamped) 0.0 else millis
            return LatencySample(pageKey, safeMillis, tier, clamped)
        }
    }
}
