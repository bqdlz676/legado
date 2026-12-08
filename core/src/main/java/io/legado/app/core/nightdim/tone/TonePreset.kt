package io.legado.app.core.nightdim.tone

/**
 * 四档阅读氛围预设；每档对应一条固定曲线，便于一键切换。
 */
enum class TonePreset {
    /** 纸面：明亮中性，日间默认。 */
    PAPER,

    /** 墨色：低亮高对比，夜间清醒阅读。 */
    INK,

    /** 深夜：压暗偏暖，睡前阅读。 */
    NIGHT,

    /** 白昼：最高亮度，强光环境。 */
    DAY
}

/**
 * 预设转曲线；数值全部落在 0..100，转换不依赖任何系统主题。
 * 注：与上面的 enum class TonePreset 分名，避免二者撞同一个 JVM 类名。
 */
object TonePresetMap {

    /**
     * @param p 目标预设；新增档位只需在下面的 when 里补一行映射。
     */
    fun toCurve(p: TonePreset): ToneCurve = when (p) {
        TonePreset.PAPER -> ToneCurve(82, 40, 60)
        TonePreset.INK -> ToneCurve(45, 30, 78)
        TonePreset.NIGHT -> ToneCurve(20, 70, 55)
        TonePreset.DAY -> ToneCurve(100, 25, 68)
    }
}
