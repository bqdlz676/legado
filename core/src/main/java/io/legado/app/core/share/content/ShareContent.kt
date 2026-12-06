package io.legado.app.core.share.content

/**
 * 一份可分享内容（不可变纯数据；排版 / 目标层只读它，不就地改字段）。
 *
 * 为什么归 core：把「标题 · 正文 · 出处 · 落款」四段装进一个不可变结构体，是
 * 不碰网络 / 文件系统 / UI 的纯数据口径；本件不读时钟、不读全局状态，不 import
 * `android.*` 与 `io.legado.app.ui.*`（纯度闸机械判红）。四段之间如何换行、缩进、
 * 切格由 `core/share/format/` 各排版件负责，本件只承载语义。
 *
 * 〔口径冻结〕
 * - 不可变：全部 `val`；正文用 `List<String>` 段落表，构造时复制入参次序，调用方
 *   后续改动原列表不回写本结构体。
 * - 空段约定：`paragraphs` 内允许出现空串（排版件决定是否跳过）；整份内容是否为空
 *   由 `charCount` 与 `core/share/format/FormatGuard.kt` 判定，本件不抛异常。
 * - 出处行 `cite` 已由 [ShareCite] 渲染成最终字符串；缺字段回落结果就是空串，
 *   排版件见空串即不出出处行，不补占位符。
 * - 落款 `signature` 为空串表示无落款；纯文本排版把它放在全文末尾一行。
 *
 * @param title 标题；空串表示无标题，排版件跳过标题行。
 * @param paragraphs 正文段落表；顺序即展示顺序，段间空行由排版件加。
 * @param cite 出处行（书名 · 章节 · 进度）；空串表示无出处。
 * @param signature 落款；空串表示无落款。
 */
data class ShareContent(
    val title: String,
    val paragraphs: List<String>,
    val cite: String,
    val signature: String,
) {

    /**
     * 正文有效字数（不含标题 / 出处 / 落款）；供格式闸与目标可用性按长度判档。
     * 只计非空白段落、并去掉段首尾空白：与 [isEmpty] 及 TextFormat 跳空白段后的实际渲染口径一致，
     * 否则纯空白段会占字数，让闸口放行实际渲染为空的稿子。
     */
    val charCount: Int get() = paragraphs.filter { it.isNotBlank() }.sumOf { it.trim().length }

    /** 正文是否一字未含；空段落表与全空段落都算空。 */
    val isEmpty: Boolean get() = paragraphs.all { it.isBlank() }

    /**
     * 复制一份正文段落表，供需要本地改动的排版件取副本；本结构体自身字段永不回写。
     */
    fun paragraphsCopy(): List<String> = paragraphs.toList()
}
