package io.legado.app.core.audio.ttsplan.prosody

/**
 * 缺段落参数继承规则（纯 JVM）。
 *
 * 为什么存在：韵律请求允许某段只给语速不给音高、或整段留空；缺项不能留 null 流到
 * 引擎——首段缺项回基线倍率，后续段缺项继承上一段已解析值，保证曲线连续可播。
 */
object ProsodyInheritance {

    /** 基线语速倍率：1.0 为原速；首段无前段可继承时兜底到此。 */
    const val BASELINE_SPEED: Float = 1.0f

    /** 基线音高倍率：1.0 为原调；首段无前段可继承时兜底到此。 */
    const val BASELINE_PITCH: Float = 1.0f

    /** 继承一条语速：有前段用前段值，无前段回基线。 */
    fun inheritSpeed(previous: Float?): Float = previous ?: BASELINE_SPEED

    /** 继承一条音高：有前段用前段值，无前段回基线。 */
    fun inheritPitch(previous: Float?): Float = previous ?: BASELINE_PITCH
}
