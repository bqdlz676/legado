package io.legado.app.ui2.backuppage.state

/**
 * 备份运行进度模型：阶段名、百分比、预计剩余秒数。
 * 纯数值可单测；越界值一律夹到合法区间，不在视图层再判边界。
 *
 *  - [percent] 夹到 0..100；负进度与超 100 都不进渲染层；
 *  - [etaSeconds] 夹到不小于 0；预计时间未知时上层传 0，由视图层省略剩余秒数。
 */
data class BackupProgressModel(
    val step: String,
    val percent: Int,
    val etaSeconds: Int,
) {

    /** 夹取后的百分比，越界不抛异常。 */
    val clampedPercent: Int get() = percent.coerceIn(0, 100)

    /** 夹取后的剩余秒数，不为负。 */
    val clampedEta: Int get() = etaSeconds.coerceAtLeast(0)

    /** 返回夹取后的副本；原对象不变，便于快照与回溯。 */
    fun clamped(): BackupProgressModel = copy(
        percent = clampedPercent,
        etaSeconds = clampedEta,
    )
}
