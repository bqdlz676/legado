package io.legado.app.core.a2.offset2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 正常定位 / 正常换算。
 * - [ASSUMED] 兜底推定态：章节长度缺失时按相邻章节口径推定。
 * - [CLAMPED] 越界钳制态：偏移 / 章节号 / 百分比越界被夹回合法区间。
 * - [INVALID] 非法输入态：目录为空、章节长度为负、总字数非正；非法结果不出定位点。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 章节在全书中的半开区间：[startOffset, endOffset)，endOffset 不含。
 *
 * @param index 章节序号，0 基
 * @param startOffset 章首字符偏移（含）
 * @param endOffset 章尾字符偏移（不含）
 * @param length 本章字数
 */
data class ChapterSegment(
    val index: Int,
    val startOffset: Int,
    val endOffset: Int,
    val length: Int,
)

/**
 * 定位点只读快照：全书偏移 ↔ 章节 ↔ 百分比三向对齐后的定型结果。
 *
 * @param chapterIndex 章节序号，0 基
 * @param offsetInChapter 章内偏移
 * @param globalOffset 全书字符偏移
 * @param percent 全书进度百分比 0..100
 * @param mark 三态标记
 */
data class OffsetPoint(
    val chapterIndex: Int,
    val offsetInChapter: Int,
    val globalOffset: Int,
    val percent: Double,
    val mark: Mark2,
)

/** 定位回执：定型定位点；非法态 point 为 null。 */
data class LocateResult(
    val point: OffsetPoint?,
    val mark: Mark2,
)

/** 百分比 ↔ 偏移换算回执。 */
data class OffsetConvertResult(
    val offset: Int,
    val mark: Mark2,
)

/** 偏移 → 百分比换算回执。 */
data class PercentResult(
    val percent: Double,
    val mark: Mark2,
)
