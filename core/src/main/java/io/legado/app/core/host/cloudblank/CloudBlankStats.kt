package io.legado.app.core.host.cloudblank

/**
 * 空态归类结果。
 *
 * copyKey：空态或就绪对应的文案键，供外层做 i18n 落键；
 * suggestion：随文案键给出的处置建议；
 * headCount / radius / boardWidth：回带原始输入，便于追溯归类依据。
 */
data class CloudBlankStats(
    val copyKey: String,
    val suggestion: String,
    val headCount: Int,
    val radius: Int,
    val boardWidth: Int
)
