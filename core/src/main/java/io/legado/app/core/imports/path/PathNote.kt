package io.legado.app.core.imports.path

/**
 * 归一留痕枚举：每一步改写对应一条留痕，供上层审计「路径被改过哪里」。
 * 为什么用枚举而非字符串：可枚举、可单测断言、防拼写漂移；留痕只增不删。
 */
enum class PathNote {
    /** 反斜杠已转为正斜杠。 */
    BackslashConverted,

    /** 连续分隔符已折叠为单个。 */
    SeparatorCollapsed,

    /** 末尾多余分隔符已裁掉。 */
    TrailingSeparatorTrimmed,

    /** 当前目录段 `./` 已移除。 */
    DotSegmentRemoved,

    /** 段名非法字符已替换为下划线。 */
    IllegalCharReplaced,

    /** 扩展名已转小写。 */
    ExtLowercased,

    /** 总长超上限，已截断并保留扩展名。 */
    Truncated,
}
