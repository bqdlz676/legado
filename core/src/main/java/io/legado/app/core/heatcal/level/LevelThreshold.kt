package io.legado.app.core.heatcal.level

/**
 * 分级门槛：low/mid/high/max 分别为进入 LOW/MID/HIGH/MAX 的最低阅读次数。
 * 约定应升序；乱序时由 LevelClassifier 用前值兜底，本数据类只承载数值。
 */
data class LevelThreshold(
    val low: Int,
    val mid: Int,
    val high: Int,
    val max: Int
)
