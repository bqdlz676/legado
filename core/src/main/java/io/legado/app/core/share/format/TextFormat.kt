package io.legado.app.core.share.format

import io.legado.app.core.share.content.ShareContent

/**
 * 纯文本排版：标题 → 缩进正文段（段间空行）→ 出处行 → 末尾落款。
 *
 * 为什么归 core：换行 / 缩进 / 落款位置是纯字符串规则，不碰画布 / 网络 / 存储；
 * 本件不读时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。字体度量、剪贴板写入
 * 归接线层，本件只出排版好的文字列。
 *
 * 〔口径冻结〕
 * - 正文每段首行缩进两个全角空格；空白段落直接跳过，不产出空行。
 * - 段与段之间一个空行（`\n\n`）；标题与正文、正文与出处、出处与落款之间同样一个空行。
 * - 出处行以「—— 」起头；出处 / 落款为空串时整段省略，不补占位行。
 * - 纯函数：不改动入参 [ShareContent]，重复调用结果逐字符一致。
 */
object TextFormat {

    /** 首行缩进：两个全角空格，保证中文排版下缩进宽度稳定，不随半角空格折行漂移。 */
    private const val INDENT: String = "　　"

    /** 段间空行分隔符；空段已在入口剔除，拼接时不会出现连续空行。 */
    private const val BLOCK_SEPARATOR: String = "\n\n"

    /** 出处行前缀；与正文区分开，避免被当成正文段落误缩进。 */
    private const val CITE_PREFIX: String = "—— "

    /**
     * 把 [ShareContent] 排成纯文本文字列。
     *
     * @param content 待排版内容；标题 / 出处 / 落款任一为空即省略对应行。
     */
    fun format(content: ShareContent): String {
        val lines = mutableListOf<String>()
        if (content.title.isNotBlank()) {
            lines += content.title.trim()
        }
        for (paragraph in content.paragraphs) {
            if (paragraph.isBlank()) continue
            lines += INDENT + paragraph.trim()
        }
        if (content.cite.isNotBlank()) {
            lines += CITE_PREFIX + content.cite.trim()
        }
        if (content.signature.isNotBlank()) {
            lines += content.signature.trim()
        }
        return lines.joinToString(BLOCK_SEPARATOR)
    }
}
