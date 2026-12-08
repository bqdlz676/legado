package io.legado.app.core.host.sigalign

/**
 * 折标对位包：折标位置与页高校核下切口距离与压字风险，纯 JVM 纯整数，本包独立声明，不引用其他 host 包。
 */

/**
 * 对位结果（全部整数，禁 null）。
 *
 * @property markPos 折标位置（自页顶起算的单位数）。
 * @property pageHeight 页高。
 * @property glyphHeight 字高。
 * @property distanceToCut 距下切口距离 = 页高 − 折标位。
 * @property glyphHalf 字高一半（整数整除）。
 * @property pressGlyph 距下切口小于字高一半即判压字。
 * @property suggestedPos 建议折标位（留半字高加安全边距），夹在 [0, 页高]。
 */
data class AlignResult(
    val markPos: Int,
    val pageHeight: Int,
    val glyphHeight: Int,
    val distanceToCut: Int,
    val glyphHalf: Int,
    val pressGlyph: Boolean,
    val suggestedPos: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [SigalignHost]。 */
sealed interface SigAlignEvent {

    /** 校核折标对位；负值落 Failed，页高为 0 落 Empty，字高为 0 落 Failed 防除零。 */
    data class Align(
        val markPos: Int,
        val pageHeight: Int,
        val glyphHeight: Int,
        val nowMs: Long,
    ) : SigAlignEvent

    /** 复位：清空对位结果（累计统计不清零）。 */
    data object Reset : SigAlignEvent
}

/** 收口标记：READY 未压字；PRESS 压字；HEIGHT_ZERO 页高为零；GLYPH_ZERO 字高为零；INVALID 入参非法。 */
enum class SigAlignMark {
    READY,
    PRESS,
    HEIGHT_ZERO,
    GLYPH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 对位正常；Degraded 压字风险；Empty 页高为零；Failed 入参非法或字高为零。 */
sealed interface SigAlignStage {

    data object Ready : SigAlignStage

    data object Degraded : SigAlignStage

    data object Empty : SigAlignStage

    data object Failed : SigAlignStage
}
