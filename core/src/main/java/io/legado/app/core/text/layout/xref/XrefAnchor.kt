package io.legado.app.core.text.layout.xref

/**
 * 锚健康度：[INVALID] 坐标越界无法落章；[WEAK] 坐标合法但缺稳定键，重排后只能按章回落；
 * [OK] 坐标与稳定键齐备，可回源到字偏移。
 */
enum class AnchorStatus { OK, INVALID, WEAK }

/**
 * 引文锚：正文引到别章别卷的落点坐标，加重排后重建偏移用的稳定键与引文片段。
 *
 * 〔回源口径〕跳转至少记到章 + 字偏移；返回原文时按同一坐标回跳。stableKey 是重排、
 * 改字号、分页变化后仍能重新定位字偏移的依据；excerpt 供歧义消歧与窗口内比对。
 *
 * @property chapterIndex 章序号（0 起）；<0 判 [invalid]。
 * @property charOffset 章内字偏移（0 起）；<0 判 [invalid]。
 * @property stableKey 章内片段的稳定指纹（去白/归一后的短键）；空串判 [weak]。
 * @property excerpt 锚点前后引文片段，供重建与多处命中消歧。
 */
data class XrefAnchor(
    val chapterIndex: Int,
    val charOffset: Int,
    val stableKey: String,
    val excerpt: String = "",
) {

    /** 坐标无效：章序或字偏移为负，落点无法成立，解析层不据此出目标。 */
    val invalid: Boolean get() = chapterIndex < 0 || charOffset < 0

    /** 弱锚：坐标合法但稳定键为空；重排后只能落到章，不能重建字偏移。 */
    val weak: Boolean get() = !invalid && stableKey.isEmpty()

    /** 健康度判定：invalid 优先于 weak，坐标坏了不再看稳定键。 */
    val status: AnchorStatus
        get() = when {
            invalid -> AnchorStatus.INVALID
            weak -> AnchorStatus.WEAK
            else -> AnchorStatus.OK
        }
}
