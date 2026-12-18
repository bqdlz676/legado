package io.legado.app.ui.map.chapter

/**
 * 章节剧本包唯一标识。
 *
 * 为什么包一层值类：id 是纯字符串键，在挂载表、查询、回滚留痕里都用它；
 * 包一层避免把裸 String 与书名、资产路径在编译期混为一谈。
 */
@JvmInline
value class ChapterPackId(val value: String) {

    /** 归一化键：去空白、转小写；查询与去重都按归一化口径，避免大小写漂移出两条活动记录。 */
    fun normalized(): String = value.trim().lowercase()

    override fun toString(): String = normalized()
}

/**
 * 章节剧本包类别。
 *
 * [CLASSIC] 名著剧本（红楼、三国等）；[HISTORY] 历史剧本（战役、人物行迹等）；
 * [BUILTIN] 内置兜底包，随 App 出厂，是坏包回滚的目标版本。
 */
enum class ChapterPackKind(val wire: String) {

    CLASSIC("classic"),
    HISTORY("history"),
    BUILTIN("builtin");

    companion object {

        /** 按线序标签解析；认不出返回 null，由调用侧按默认名著收口，不猜成内置。 */
        fun fromWire(raw: String?): ChapterPackKind? {
            val text = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.wire == text }
        }
    }
}
