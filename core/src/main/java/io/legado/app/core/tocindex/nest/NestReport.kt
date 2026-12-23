package io.legado.app.core.tocindex.nest

/**
 * 回溯留痕条目：一次归属 / 修正处置的口径快照 + 原因。
 *
 * 为什么留痕：缺卷兜底、层级夹紧、空标题补位不静默发生；原值口径完整保留，上层可回显
 * 「这条章归到了哪、层级有没有被改」，符合不空白态、不丢身份的口径。
 *
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 * @param detail 补充细节（如原始层级、修正后层级），空串表示无补充
 */
data class NestTrace(
    val reason: String,
    val detail: String,
)

/**
 * 回溯结果统计（不可变纯数据）。
 *
 * @param missingVolumeCount 缺卷兜底条数：章出现时尚无当前卷，归入默认卷
 * @param levelCorrectedCount 层级越界夹紧条数：level 小于 0 或大于 1 被修正到合法层级
 * @param orphanChapterCount 缺卷默认卷内章数；与 [missingVolumeCount] 同源计数，供上层核对
 * @param volumeCount 输出卷分组数（含缺卷默认卷；无兜底章时默认卷不入列）
 * @param chapterCount 输出章总数
 * @param blankTitleCount 空标题补位条数
 * @param traces 全部处置留痕，按处置先后排列（确定性顺序，同输入两次调用逐字一致）
 * @param generatedAtMs 回溯时刻（毫秒，入参化；本层禁读系统钟）
 */
data class NestReport(
    val missingVolumeCount: Int,
    val levelCorrectedCount: Int,
    val orphanChapterCount: Int,
    val volumeCount: Int,
    val chapterCount: Int,
    val blankTitleCount: Int,
    val traces: List<NestTrace>,
    val generatedAtMs: Long,
)
