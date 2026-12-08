package io.legado.app.core.host.lockblank

/**
 * 空态判别结果。
 *
 * copyKey：当前态对应的文案键，供外层查表取字；
 * suggestion：随文案键一并给出的落版建议；
 * outer / inner / ringWidth：回传本次判别所用的三项尺寸原值。
 */
data class LockblankStats(
    val copyKey: String,
    val suggestion: String,
    val outer: Int,
    val inner: Int,
    val ringWidth: Int
)
