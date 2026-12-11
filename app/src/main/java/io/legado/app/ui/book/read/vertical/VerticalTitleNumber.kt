package io.legado.app.ui.book.read.vertical

/**
 * 落文 · 竖排引擎 —— 标题序号前缀识别（纯 JVM，不引用 android.*）。
 *
 * 口径与旧排版层 `page/provider/ChapterTitleParser.split` 逐字对齐：
 * 序号形如「第一百二十章 标题名」「番外三 标题名」「第三卷第五回 …」，
 * 序号段与标题名之间的纵向额外间距（[VerticalLayoutSpec.titleNumberGapPx]）只插在序号段之后。
 *
 * 为什么竖排层另存一份正则：旧解析器是 provider 包 internal 对象，竖排核心层必须保持
 * 纯 JVM 可测；规则表达式单点镜像，后续调号规则两处一起改（迁移时回源旧正则）。
 */
internal object VerticalTitleNumber {

    private const val NUMBER = "[零〇一二三四五六七八九十百千万亿两0-9]+"

    private val prefix = Regex(
        "^((?:第${NUMBER}卷[\\s\\p{Zs}]*)?第${NUMBER}[章节回]|番外${NUMBER})" +
            "[\\s\\p{Zs}]+(.+)$"
    )

    /**
     * 返回标题序号前缀中的非空白字符个数；不匹配（或无标题名）返回 0，
     * 调用方据此判断是否在序号段后插入 [VerticalLayoutSpec.titleNumberGapPx]。
     */
    fun numberCharCount(title: String): Int {
        val match = prefix.matchEntire(title) ?: return 0
        return match.groupValues[1].count { !it.isWhitespace() }
    }
}
