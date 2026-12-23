package io.legado.app.ui.book.read.ink

import io.legado.app.ui.card.ShareBg
import io.legado.app.ui.card.shareCardFileName

/**
 * D20 书摘分享卡适配层（交付 4 接线）。
 *
 * 职责：把阅读页选中的书摘装配成既有 [io.legado.app.ui.card.ShareCard] 的入参。
 * 本层**只调用、不改卡**：卡片五态 / 四背景 / 导出落盘全部复用 `ui/card/ShareCard.kt`，
 * 不在 ink 侧复制阴影、底色或导出逻辑。
 */

/** 一份待分享书摘；字段缺失时由适配层兜底，不把空串透传给卡片。 */
data class Excerpt(
    val text: String,
    val bookName: String,
    val author: String,
    val date: String,
    /** 阅读方向同源：`true` 横排，`false` 竖排；透传给卡片切换逐字下排 / 自动换行。 */
    val horizontal: Boolean,
    val theme: ReaderTheme,
)

/**
 * 分享卡装配单例：纯映射逻辑，不持有 Compose 状态 / Context。
 *
 * 兜底出口：文段空、书名空、作者空、日期空均有占位或清洗出口；主题档位映射不到的
 * 背景复用既有最接近档，不新增卡片背景变体。
 */
object D20ShareAdapter {

    /**
     * 主题档位 → 既有分享卡四背景 [ShareBg]。
     *
     * 映射：纸白→Paper，护眼→EyeCare，暗色→Dark；纯黑在既有卡片族中无独立背景，
     * 复用 Dark 深墨底（不新增第五套背景，边界登记待卡片族补纯黑档）；烛光暖纸基调复用 Paper。
     */
    fun shareBg(theme: ReaderTheme): ShareBg = when (theme) {
        ReaderTheme.PAPER_WHITE -> ShareBg.Paper
        ReaderTheme.EYE_CARE -> ShareBg.EyeCare
        ReaderTheme.DARK -> ShareBg.Dark
        ReaderTheme.PURE_BLACK -> ShareBg.Dark
        ReaderTheme.CANDLELIGHT -> ShareBg.Paper
    }

    /**
     * 出处行文案：`作者 · 书名`；作者缺省只留书名，两者皆空回落通用占位。
     * 不把空白分隔符透传给卡片。
     */
    fun source(bookName: String, author: String): String {
        val book = bookName.trim()
        val writer = author.trim()
        return when {
            writer.isNotEmpty() && book.isNotEmpty() -> "$writer · $book"
            book.isNotEmpty() -> book
            writer.isNotEmpty() -> writer
            else -> "落文书摘"
        }
    }

    /** 文段兜底：纯空白替换为占位文案，避免卡片主文案空白；不截断原文。 */
    fun safeText(text: String): String =
        text.trim().ifEmpty { "（无书摘正文）" }

    /**
     * 导出文件名：委托既有 [shareCardFileName]（`书名_日期.png`，非法字符清洗 + 空书名兜底）。
     * 日期由调用方保证格式（建议 yyyy-MM-dd）；日期空时文件名第二段留空由既有函数处理。
     */
    fun fileName(bookName: String, date: String): String =
        shareCardFileName(bookName, date)

    /**
     * 一次性装配卡片入参（供宿主在 `ShareCard(...)` 调用处取值）。
     *
     * @return 卡片入参快照；[vertical] 与阅读方向相反（卡片 `true` = 竖排逐字下排）。
     */
    fun build(excerpt: Excerpt): ShareCardParams = ShareCardParams(
        text = safeText(excerpt.text),
        source = source(excerpt.bookName, excerpt.author),
        vertical = !excerpt.horizontal,
        bg = shareBg(excerpt.theme),
        sheetName = excerpt.bookName.trim().ifEmpty { "未命名" },
        date = excerpt.date.trim(),
    )
}

/** 装配后的卡片入参快照；字段口径与 [io.legado.app.ui.card.ShareCard] 形参一一对应。 */
data class ShareCardParams(
    val text: String,
    val source: String,
    val vertical: Boolean,
    val bg: ShareBg,
    val sheetName: String,
    val date: String,
)
