package io.legado.app.core.a11yspeak.focusorder

/**
 * 焦点角色：用于焦点链内分组与标签播报；纯枚举，不接平台无障碍 API。
 */
enum class FocusRole {
    /** 标题块。 */
    HEADING,

    /** 正文段。 */
    BODY,

    /** 夹批 / 注文。 */
    NOTE,

    /** 链接 / 跳转项。 */
    LINK,

    /** 页码 / 进度块。 */
    PAGE,
}

/**
 * 候选焦点项（不可变）。
 *
 * @param id 稳定标识；同 id 视为同一项，规划时只保留首条。
 * @param role 焦点角色。
 * @param column 栏序号（0 起，左 → 右）；跨栏排序的主档位之一。
 * @param row 行序号（0 起，上 → 下）；同栏内的次序档位。
 * @param readingSeq 显式阅读序序号（0 起）；<0 表示未给，退回栏 / 行几何序兜底。
 * @param focusable 是否可聚焦；不可聚焦项整项跳过，不报错、不补默认节点。
 * @param label 朗读标签，可空；规划层不臆造标签文案。
 */
data class FocusItem(
    val id: String,
    val role: FocusRole,
    val column: Int,
    val row: Int,
    val readingSeq: Int = -1,
    val focusable: Boolean = true,
    val label: String = "",
)
