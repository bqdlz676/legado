package io.legado.app.core.heatcal.level

/**
 * 五档配色：暖金 / 绢帛色系，NONE 最浅、MAX 最深；全部不透明纯色。
 * 不依赖 Android 资源，色值以 ARGB 整数直接给出，便于纯 JVM 预览与导出。
 */
object LevelPalette {

    /**
     * 按档位取 ARGB 不透明色；alpha 固定 0xFF，杜绝半透明叠色导致的发灰。
     */
    fun colorOf(level: HeatLevel): Int = when (level) {
        HeatLevel.NONE -> 0xFFF3EAD9.toInt() // 绢帛米白：无记录日的最浅底色
        HeatLevel.LOW -> 0xFFE7C887.toInt()  // 浅暖金：低强度
        HeatLevel.MID -> 0xFFD29E4A.toInt()  // 暖金：中强度
        HeatLevel.HIGH -> 0xFF9E6626.toInt()  // 深赭金：高强度
        HeatLevel.MAX -> 0xFF573711.toInt()   // 深褐金：最高强度
    }
}
