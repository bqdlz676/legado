package io.legado.app.core.thememaplite.token

/**
 * 语义色令牌枚举：界面角色 → 色槽的唯一键，纯 JVM 不绑定平台 Color。
 *
 * 为什么用枚举而不是自由字符串：调用方写死角色键，拼写错误在编译期暴露；
 * 自由字符串槽位缺字时只能靠运行时猜，本层禁止猜。
 *
 * [parent] 为缺色回退父级：本槽在色表缺色时沿父链向上找首个有值祖先；
 * 根级令牌父级为 null，链到此为止。父子关系集中在枚举体内，新增槽位必须显式挂父级。
 */
enum class SemanticToken(val parent: SemanticToken?) {

    /** 页面底：根级，无父级，是底色链最兜底祖先。 */
    BACKGROUND(null),

    /** 浮纸面：缺色回 BACKGROUND。 */
    SURFACE(BACKGROUND),

    /** 高阶浮面：缺色回 SURFACE，再缺回 BACKGROUND。 */
    SURFACE_HIGHER(SURFACE),

    /** 主文：根级墨色链，与底色链互不混用。 */
    TEXT_PRIMARY(null),

    /** 次文：缺色回主文，按主文墨色落次文。 */
    TEXT_SECONDARY(TEXT_PRIMARY),

    /** 描线：缺色回主文，按主文墨色落线。 */
    STROKE(TEXT_PRIMARY),

    /** 强调：根级彩阶。 */
    ACCENT(null),

    /** 链接：缺色回强调彩阶。 */
    LINK(ACCENT),

    /** 警示：根级赭橙。 */
    WARN(null),
    ;

    /** 回退链：自身 → 父级 → 根，就近在前；查表按此序找首个有值槽。 */
    fun fallbackChain(): List<SemanticToken> {
        val chain = ArrayList<SemanticToken>(4)
        var cursor: SemanticToken? = this
        while (cursor != null) {
            chain += cursor
            cursor = cursor.parent
        }
        return chain
    }

    companion object {
        /** 全部令牌次序稳定快照；供遍历建表与测试回源。 */
        val ALL: List<SemanticToken> = values().toList()

        /**
         * 键名解析：接受枚举原名与中文别名，忽略大小写与首尾空白；
         * 空串 / 不匹配返回 null，由上层走默认兜底，本件不猜近邻角色。
         */
        fun fromKey(raw: String?): SemanticToken? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            return when (text.uppercase()) {
                "BACKGROUND", "底", "背景" -> BACKGROUND
                "SURFACE", "面" -> SURFACE
                "SURFACE_HIGHER", "高面" -> SURFACE_HIGHER
                "TEXT_PRIMARY", "主文" -> TEXT_PRIMARY
                "TEXT_SECONDARY", "次文" -> TEXT_SECONDARY
                "STROKE", "描线" -> STROKE
                "ACCENT", "强调" -> ACCENT
                "LINK", "链接" -> LINK
                "WARN", "警示" -> WARN
                else -> null
            }
        }
    }
}
