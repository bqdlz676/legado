package io.legado.app.core.host.excerptcard

/**
 * 摘录卡片生成模型（W568 · 纯 JVM 纯数据）。
 *
 * 本包独立声明自己的卡片、样式与选项类型，不引用其他 host 包，不持有任何
 * UI / 平台类型；时间戳以 [Long] 毫秒值入参，格式化由外部函数提供，本包不读系统钟。
 */

/**
 * 一张摘录卡片的原始数据。
 *
 * @property bookTitle 书名；空白视为缺书名（validate 报错）。
 * @property chapterTitle 章节标题；可空串，footer 照常拼接。
 * @property text 摘录正文；空白视为缺正文（validate 报错）。
 * @property note 批注；空白串与纯空格等价为无注，showNote 忽略。
 * @property createdAtMs 摘录产生的毫秒时间戳；仅作为格式化入参，不做时钟读取。
 */
data class ExcerptCard(
    val bookTitle: String,
    val chapterTitle: String,
    val text: String,
    val note: String,
    val createdAtMs: Long,
)

/** 卡片视觉风格枚举：[Silk] 绢帛、[Ink] 墨爆、[Paper] 纸本；样式只影响外部渲染，不改文本。 */
enum class CardStyle {
    Silk,
    Ink,
    Paper,
}

/**
 * 渲染后的卡片三分栏文本。
 *
 * @property title 卡片标题（取书名）。
 * @property body 卡片正文（超长截断加省略号；可选批注另起一行）。
 * @property footer 落款：书名 · 章节 · 时间戳文本。
 */
data class CardRender(
    val title: String,
    val body: String,
    val footer: String,
)

/**
 * 渲染选项。
 *
 * @property style 目标视觉风格；不改变标题 / 正文 / 落款文本。
 * @property maxChars 正文字符上限；Host 内部夹取到 [ExcerptCardHost.MIN_CHARS]..[ExcerptCardHost.MAX_CHARS]。
 * @property showNote 是否展示批注；批注空白时该开关被忽略。
 */
data class CardOptions(
    val style: CardStyle,
    val maxChars: Int,
    val showNote: Boolean,
)
