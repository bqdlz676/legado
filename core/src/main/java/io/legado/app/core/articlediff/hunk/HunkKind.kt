package io.legado.app.core.articlediff.hunk

/**
 * 差异区间类别。
 *
 * 为什么 MOVED 单列：同一段落在两侧都出现、只是位置挪动，属于「移动」，
 * 不能同时记成删除 + 新增（那会把一次挪动误报成两处差异）；移动识别口径见 [HunkMerger]。
 */
enum class HunkKind {
    /** 两侧逐字相等，无差异。 */
    MATCH,

    /** 右侧新增（左侧无对应段）。 */
    INSERT,

    /** 左侧删除（右侧无对应段）。 */
    DELETE,

    /** 两侧同位但文本不同，互相替换。 */
    REPLACE,

    /** 两侧都有同文本段落，位置发生挪动；不判删增。 */
    MOVED,
}
