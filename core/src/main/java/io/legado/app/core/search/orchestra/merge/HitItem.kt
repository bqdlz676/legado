package io.legado.app.core.search.orchestra.merge

/**
 * 一条跨源编排命中（纯数据载体，零平台依赖）。
 *
 * 〔字段口径〕
 * - [source]：召回来源标识（如章节内 / 全书 / 历史词）；本件只透传不解析其内部结构。
 * - [bookId]：归属书籍 id；与章节、偏移共同定位一处正文，是去重与按书聚合的键。
 * - [chapterIndex]：章节序号，0 起始。
 * - [offset]：章节内偏移（字符或行下标口径由上层给定，本件只作为定位键参与去重）。
 * - [snippet]：命中片段原文；去重保留某条时其片段原样带走。
 * - [rawScore]：该来源给出的原始得分，越大越靠前；不同源量纲可能不一致，归一交给 rank 层。
 * - [seenAtMs]：命中观测时刻（ms）；时间由调用方入参注入，本件不取系统钟，同分排序兜底用。
 *
 * 〔边界〕不可变；空片段是合法状态，由 view 层封闭处理，不在此塞占位串；不读 IO / 时钟 / 随机。
 */
data class HitItem(
    val source: String,
    val bookId: String,
    val chapterIndex: Int,
    val offset: Int,
    val snippet: String,
    val rawScore: Float,
    val seenAtMs: Long,
)
