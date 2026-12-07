package io.legado.app.core.host.silkform

/**
 * silkform 包：把经纬交织的采样（密度、张力）换算成织纹周期、各向异性与光泽度。
 * 本包只做纯函数计算，不触碰平台 API；越界输入一律用错误码表达，不抛异常。
 */

/** 采样输入：密度为每英寸根数，张力为经/纬各自的拉扯力；四项都应是非负有限实数。 */
data class SilkFormSample(
    val warpDensity: Double,
    val weftDensity: Double,
    val warpTension: Double,
    val weftTension: Double
)

/**
 * 织纹结果。
 * periodWarp / periodWeft：单位长度内一根纱占用的纹格周期，密度越高周期越小。
 * anisotropy：经纬周期比，归一到 ≥1，表示织纹偏向经向还是纬向。
 * gloss：光泽度，0..1，张力越均匀、密度越调和，反光越柔润。
 * errorCode：0 表示有效；其余取值见 [SilkFormHost] 的错误码常量。
 */
data class SilkFormResult(
    val periodWarp: Double,
    val periodWeft: Double,
    val anisotropy: Double,
    val gloss: Double,
    val errorCode: Int
)

/** 批量汇总结果：把多条样本的指标聚合成均值与极值，供底纹渲染层一次性取用。 */
data class SilkFormStats(
    val sampleCount: Int,
    val validCount: Int,
    val errorCount: Int,
    val meanPeriodWarp: Double,
    val meanPeriodWeft: Double,
    val meanAnisotropy: Double,
    val meanGloss: Double,
    val maxAnisotropy: Double,
    val minGloss: Double
)

/** 错误码常量集中在此，Host 与测试都按同一口径判定，避免魔法数字散落各处。 */
object SilkFormCode {
    const val OK = 0
    const val ERR_NAN = 1
    const val ERR_NEGATIVE = 2
    const val ERR_ZERO_DENSITY = 3
    const val ERR_OUT_OF_RANGE = 4
}

/** 织纹大类：由各向异性与光泽度推断，供底纹选纹样时粗分方向。 */
enum class SilkTexture(val label: String) {
    PLAIN("平纹"),
    TWILL("斜纹"),
    SATIN("缎纹")
}

/** 光泽档位：把连续光泽度切成三档，渲染层按档取不同的暖金辉光强度。 */
enum class SilkGlossBand(val label: String) {
    MATT("哑光"),
    SHEEN("柔光"),
    LUSTROUS("高亮")
}

/**
 * 批次画像：一批样本汇总后给出的整体取向，含纹理大类与光泽档位。
 * 供绢帛底纹在批量采样后一次性选择主纹样，避免逐条样本切换造成闪烁。
 */
data class SilkFormProfile(
    val sampleCount: Int,
    val meanAnisotropy: Double,
    val glossBand: SilkGlossBand,
    val texture: SilkTexture,
    val balanced: Boolean
)

/** 纹理判定阈值集中在此，调整纹样取向只改这里，不改分散在算法里的字面量。 */
object SilkTextureRule {
    const val ANISOTROPY_TWILL = 1.15
    const val ANISOTROPY_SATIN = 1.6
    const val GLOSS_MATT = 0.35
    const val GLOSS_LUSTROUS = 0.7
}
