package io.legado.app.core.tocindex.nest

/**
 * 卷-章两级回溯输入条目（不可变纯数据快照；调用方构造后传入，本件不就地改任何字段）。
 *
 * 为什么独立成件：目录原始条目来自书源解析 / 本地缓存，层级与标题可能残缺；本模型只承载
 * 回溯前的原始快照，规则修正归属归 [NestResolver]，不在模型层猜默认卷、不改 level。
 *
 * @param entryId 确定性条目 id：归属回填与点击回传按 id 引用；同一份目录内必须唯一、不得为空白
 * @param title 标题原文；trim 后为空视为缺标题残行，回溯时按占位标题补位，不丢行
 * @param level 原始层级；0 = 卷，1 = 章；其余取值属越界，由修正规则夹紧并留痕
 * @param rawOffset 原始顺序下标（0 起始）：回源到原始目录条目用，回溯重排后不漂移
 */
data class NestEntry(
    val entryId: String,
    val title: String,
    val level: Int,
    val rawOffset: Int,
)

/**
 * 回溯后的章归属条目（不可变纯数据）。
 *
 * @param entryId 对应 [NestEntry.entryId]，点击回传用
 * @param title 展示标题；原始标题空白时为占位标题
 * @param level 修正后层级；两级口径下章恒为 [NestPolicy.LEVEL_CHAPTER]
 * @param volumeId 归属卷 id；缺卷默认章挂默认卷，id 见 [NestPolicy.DEFAULT_VOLUME_ID]
 * @param volumeTitle 归属卷标题；缺卷默认时取策略默认卷标题
 * @param ordinalInVolume 卷内章序（1 起始）；同一卷内按原顺序编号
 * @param orphan 是否缺卷默认兜底：true 表示该章出现时尚无当前卷，归默认卷
 * @param rawOffset 回源用原始顺序下标，与 [NestEntry.rawOffset] 一致
 */
data class NestChapter(
    val entryId: String,
    val title: String,
    val level: Int,
    val volumeId: String,
    val volumeTitle: String,
    val ordinalInVolume: Int,
    val orphan: Boolean,
    val rawOffset: Int,
)

/**
 * 回溯后的卷分组（不可变纯数据）。
 *
 * @param volumeId 卷 id；输入卷条目 id 原样保留，默认卷使用固定兜底 id
 * @param title 卷展示标题；空白时为占位标题
 * @param ordinal 卷序（1 起始）；按原顺序编号，默认卷排在真实卷之后
 * @param chapters 卷内章列表，顺序即原目录顺序
 * @param rawOffset 卷条目原始顺序下标；默认卷无对应原始条目，记 -1
 */
data class NestVolume(
    val volumeId: String,
    val title: String,
    val ordinal: Int,
    val chapters: List<NestChapter>,
    val rawOffset: Int,
)
