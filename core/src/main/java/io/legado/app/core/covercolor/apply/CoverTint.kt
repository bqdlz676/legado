package io.legado.app.core.covercolor.apply

import io.legado.app.core.covercolor.pick.ColorMood

/**
 * 封面配色落地结果：主色、点缀色、情绪档位与可见占比。
 * 适用条件：纯 JVM 数据载体；颜色均为不透明 ARGB 整数，opaqueRatio 范围 0f..1f。
 */
data class CoverTint(
    val seedColor: Int,
    val accentColor: Int,
    val mood: ColorMood,
    val opaqueRatio: Float
)
