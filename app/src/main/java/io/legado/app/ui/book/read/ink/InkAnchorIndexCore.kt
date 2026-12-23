package io.legado.app.ui.book.read.ink

/**
 * 章内锚点定位纯 JVM 件（对账 B3 章内锚点；旧面口径 L-1）。
 *
 * 断点回源（2026-12-10，基线 `origin/bc-1210`，摸底证据）：
 *  - 旧面单击链接：`ContentTextView.kt:538-545`，命中 `TextHtmlColumn` 且 `linkUrl != null`
 *    一律拉起 `OpenUrlConfirmActivity`；章内锚点在旧面没有独立定位分支；
 *  - 分类器 `InkLinkRouter.kt:53-54`（`#` 前缀 → `Anchor`）、`:60-63`（无 scheme 裸片段 → `Anchor`），
 *    但端口 `InkLinkOpenRoute.kt:118` 的 `anchorCharPos(ref)` 在装配层恒返回 null
 *    （`patch2xx-脚注/.../InkReaderBook.kt:171`），点 `#anchor` 只出「未找到」提示；
 *  - 本仓没有锚点注册表；章源 HTML 在 `ReadBook.contentLoadFinish`
 *    （`ReadBook.kt:1563`）经 `ContentProcessor.getContent` 拆段 / 缩进 / 简繁 / 替换规则后，
 *    只保留排版页文本（`TextChapter.pages`），原始 HTML 不上 [TextChapter]。
 *
 * 职责边界：
 *  - 本件只做「片段引用 → 章内字符位」的纯函数裁决；不持 View / Context / ReadBook / 引擎，
 *    不做网络 / IO，普通 JVM 单测可构造；
 *  - 跳转能力复用既有 `InkReadController.openChapter(chapterIndex, chapterPos)` 通道，
 *    本件不造跳章 API。
 *
 * 坐标系口径（务必先读，详见桶内 `行为规格.md` 二、`未闭合.md` #1）：
 *  - [positionOfDigitRef] 以 `TextChapter.getContent()`（各页 `text` 顺次拼接）为基准，
 *    与引擎排版 `chapterPosition` **同一坐标系**，可直接作 `durChapterPos` 跳转；
 *  - [indexFromHtml] 产出的「锚点名 → 字符位」是 **标签剥除投影** 下标：入参必须是章源 HTML，
 *    而装配层当前拿不到章源 HTML（见上），且投影未经拆段 / 缩进 / 简繁 / 替换规则改写，
 *    与排版章文本 **不同源**，表内位不得直接当 `chapterPos` 跳转；仅作未来上游暴露同源 HTML 后的
 *    抽取口径预留。
 */
object InkAnchorIndexCore {

    /** HTML 标签（开 / 闭 / 自闭合）；属性值内不含 `>` 的保守匹配。 */
    private val tagRegex = Regex("<[^>]*>")

    /** `name="x"` / `name='x'` / `name=x`（属性名忽略大小写）。 */
    private val nameAttrRegex = Regex(
        """name\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)""",
        RegexOption.IGNORE_CASE,
    )

    /** `id="x"` / `id='x'` / `id=x`（属性名忽略大小写）。 */
    private val idAttrRegex = Regex(
        """id\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)""",
        RegexOption.IGNORE_CASE,
    )

    /** 常见实体与可见字符的最小映射；未收录实体原样保留（投影口径，不假装全量解码）。 */
    private val entityMap: Map<String, String> = mapOf(
        "&nbsp;" to " ", "&ensp;" to " ", "&emsp;" to " ",
        "&amp;" to "&", "&lt;" to "<", "&gt;" to ">",
        "&quot;" to "\"", "&#39;" to "'",
    )

    /**
     * 从章 HTML 抽出「锚点名 → 可见文本字符位」表。
     *
     * 命中形态（保守匹配，不臆造条目）：
     *  - `<a name="x">`（HTML4 命名锚点；单引号 / 无引号同收）；
     *  - `<a id="x">`（现代 id 锚点，挂在 `<a>` 上）；
     *  - 其他标签 `<span id="x">` / `<div id="x">` / `<p id="x">` 等通用 `id`；
     *  - 同名锚点取 **文档序首个**；空名 / 空白名不入表；无锚点返回空表。
     *
     * 字符位口径：标签剥除后、标签外可见文本逐字累计的边界下标（标签本身计 0 字）。
     * 注意：该投影未经过排版前置改写（拆段 / 段首缩进 / 简繁转换 / 净化替换 / 图片占位符），
     * 与 `TextChapter.getContent()` 不同源，见 [InkAnchorIndexCore] 头注与 `未闭合.md` #1。
     *
     * @param html 章源 HTML 字符串；空 / 空白返回空表。
     */
    fun indexFromHtml(html: String): Map<String, Int> {
        if (html.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, Int>()
        var visibleOffset = 0
        var cursor = 0
        tagRegex.findAll(html).forEach { match ->
            val between = html.substring(cursor, match.range.first)
            visibleOffset += decodeEntities(between).length
            cursor = match.range.last + 1
            val tag = match.value
            if (tag.startsWith("</", ignoreCase = true)) return@forEach
            val name = anchorNameOf(tag) ?: return@forEach
            if (name.isNotEmpty() && !result.containsKey(name)) {
                result[name] = visibleOffset
            }
        }
        return result
    }

    /**
     * 纯数字片段 → 排版同源章文本字符位（0 基）。
     *
     * 这是当前唯一与引擎排版同一坐标系的锚点路径：入参 `chapterText` 取
     * `TextChapter.getContent()`，下标口径对齐 `TextLine.chapterPosition`，可直接交
     * `openChapter(chapterIndex, chapterPos)`。
     *
     * @param ref 链接片段（`#` 前缀已由分类器剥除）；非纯数字 → null。
     * @param chapterText 排版章文本（`TextChapter.getContent()`）；空文本 → null。
     * @return 夹取到 `[0, lastIndex]` 的字符位；不可定位返回 null。
     */
    fun positionOfDigitRef(ref: String, chapterText: String): Int? {
        val raw = ref.trim()
        if (raw.isEmpty() || chapterText.isEmpty()) return null
        if (raw.any { it !in '0'..'9' }) return null
        val value = raw.toIntOrNull() ?: return null
        if (value < 0) return null
        return value.coerceIn(0, chapterText.lastIndex)
    }

    /**
     * 按锚点名查已建索引；未登记 / 名空白 / 位为负返回 null（不造空条目）。
     *
     * 调用侧须知：表内位的坐标系口径见 [indexFromHtml] 头注；跨源位不得直接跳转。
     */
    fun positionOfName(index: Map<String, Int>, ref: String): Int? {
        val key = ref.trim()
        if (key.isEmpty()) return null
        return index[key]?.takeIf { it >= 0 }
    }

    /**
     * 统一裁决：纯数字片段按排版章文本定位；否则查名索引。
     *
     * 名索引为跨源投影位时，是否采信由装配层按 `未闭合.md` #1 口径裁决；
     * 本件不做降级猜测、不凑位。
     */
    fun resolve(ref: String, chapterText: String, namedIndex: Map<String, Int>): Int? =
        positionOfDigitRef(ref, chapterText) ?: positionOfName(namedIndex, ref)

    /** 取标签上的锚点名：`<a>` 认 `name` 或 `id`；其余标签只认 `id`。 */
    private fun anchorNameOf(tag: String): String? {
        val isAnchorTag = tag.regionMatches(0, "<a", 0, 2, ignoreCase = true) &&
            (tag.length == 2 || tag[2] == '>' || tag[2].isWhitespace())
        val nameValue = if (isAnchorTag) {
            nameAttrRegex.find(tag)?.groupValues?.get(1) ?: idAttrRegex.find(tag)?.groupValues?.get(1)
        } else {
            idAttrRegex.find(tag)?.groupValues?.get(1)
        }
        return unquote(nameValue)
    }

    /** 剥引号并 trim；空串返回 null。 */
    private fun unquote(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim().removeSurrounding("\"").removeSurrounding("'")
        return trimmed.ifEmpty { null }
    }

    /** 最小实体解码：收录表内实体替换为可见字符，其余原样保留。 */
    private fun decodeEntities(text: String): String {
        if (text.isEmpty()) return text
        var out = text
        entityMap.forEach { (entity, visible) ->
            out = out.replace(entity, visible, ignoreCase = true)
        }
        return out
    }
}
