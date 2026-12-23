package io.legado.app.core.tagboard.column

/**
 * 看板分栏包输入模型：一条待上栏的条目（纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载原始字段；标签归一、分组、栏内排序、占位补栏、栏数上限
 * 都在 [BoardColumner] 内完成，本类不做任何加工。
 *
 * @param originalIndex 在原始序列中的下标；排序并列兜底与留痕回源都凭它定位
 * @param tag 栏目标签；`null` 或纯半角 / 全角空白在分栏时剔入留痕、不占位
 * @param atMs 条目时刻毫秒戳；由上游入参带入，本包不读系统钟、不生成时刻，
 *             保证同输入两次分栏结论一致
 */
data class BoardItem(
    val originalIndex: Int,
    val tag: String?,
    val atMs: Long,
)
