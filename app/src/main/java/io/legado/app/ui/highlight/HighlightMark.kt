package io.legado.app.ui.highlight

/**
 * 高亮五档标记（契约 P-18：古籍与现代文共用同一套五档，古籍不另立档位）。
 *
 * 为什么存在：阅读页用户选区后落下的标记分五档轻重；渲染层只读本枚举的
 * 显示名 / 语义 / 色 token 名，不接触裸色值，色号由设计 token 单一来源供给。
 *
 * 互斥口径：同一正文区间在同一时刻只挂一个标记，五档两两互斥；区间重叠时
 * 由 [priority] 定夺，高优先级档压过低优先级档，同档不互压。
 */
enum class HighlightMark(
    /** 面板 / 菜单上给用户看的档位名，纯展示用，不参与比较。 */
    val displayName: String,
    /** 这一档用来记什么，供读屏释义与规则筛选分组。 */
    val semantic: String,
    /** 颜色只引设计 token 名（docs/契约-设计token.json 冻结表），禁在此写裸色值。 */
    val colorToken: String,
    /** 重叠裁决优先级，数值大者压过小者；新增档位时须同步排好本序位。 */
    val priority: Int,
) {
    /** 重点：最需回看的核心句，朱砂强调色。 */
    KEY_POINT("重点", "核心句 / 必回看内容", "text-accent", 5),

    /** 金标：暖金收藏档，次于重点、高于次要。 */
    GOLD_MARK("金标", "值得收藏的片段", "brand-gold", 4),

    /** 次要：茶褐随手轻记档，高于归类标签。 */
    SECONDARY("次要", "随手轻记", "text-secondary", 3),

    /** 古铜标签：归类性标签档。 */
    COPPER_TAG("古铜标签", "归类性标签", "brand-copper", 2),

    /** 淡记：灰褐弱提醒 / 占位档，优先级最低。 */
    LIGHT_NOTE("淡记", "弱提醒 / 占位", "text-tertiary", 1);

    /** 五档两两互斥：一个区间不允许同时挂两个标记。 */
    val mutuallyExclusive: Boolean = true

    /** 本档是否在优先级上压过 [other]；同档或更低返回 false。 */
    fun dominates(other: HighlightMark): Boolean = priority > other.priority

    companion object {
        /** 档位总数；裁决器与单测对账用，新增档位时同步本常量。 */
        const val MARK_COUNT = 5

        /** 按色 token 名反查档位；token 名不在冻结表内时返回 null，不做默认兜底。 */
        fun fromColorToken(token: String): HighlightMark? =
            entries.firstOrNull { it.colorToken == token }
    }
}
