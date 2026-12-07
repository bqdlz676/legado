package io.legado.app.core.annotfold.foldmark

/**
 * 折叠标记落位：一条折叠批注在阅读页上的落点（不可变纯数据）。
 *
 * 为什么独立成件：落位只描述「哪一章哪一页哪个字位挂了哪条折叠」，不挂视图状态；
 * 徽标聚合只消费本件字段，纯 JVM 侧可单测。
 *
 * @param chapterIndex 章节序号（0 起始）；跨章标记绝不并入同一徽标
 * @param pageIndex 页序号（章内 0 起始）；同章不同页各出各的徽标
 * @param anchorOffset 页内落点字位（含）；标记吸附在该字位之前 / 之后由展示层决定
 * @param markId 标记身份 id；同一 id 重复落位只保留首现，其余剔重留痕
 * @param placedAtMs 落位时刻（毫秒，入参化；本层禁读系统钟，时刻由接线层灌入）
 */
data class FoldMark(
    val chapterIndex: Int,
    val pageIndex: Int,
    val anchorOffset: Int,
    val markId: String,
    val placedAtMs: Long,
)
