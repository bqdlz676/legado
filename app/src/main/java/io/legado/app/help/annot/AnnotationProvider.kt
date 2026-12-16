package io.legado.app.help.annot

import android.content.Context

/**
 * 章句注释数据源（规格 §8「注释/批注播放」数据层）。
 *
 * 〔assets 位〕`app/src/main/assets/annotations/<书名>.json`，章节名作一级键。
 * 本批不内置真实注文：公版注文待按 ctext 段落对齐数据入库；在那之前读不到一律返回空列表，
 * UI 回落「灰图标 + 不开条」，不伪造注文、不占位气泡。解析口径见 [AnnotationJsonCodec]。
 *
 * 〔兜底口径〕Context 为空 / 书名或章节名为空 / 文件缺失 / JSON 解析异常 → 空列表；
 * 任何异常都 runCatching 兜住，不向阅读页抛。
 */
object AnnotationProvider {

    /** assets 内注释表目录（相对 assets 根）。 */
    private const val ASSET_DIR = "annotations"

    /**
     * 取当前章节注释表。
     *
     * @param context 宿主 Context；预览 / 测试环境为空直接回落空表。
     * @param bookName 书名（落资产文件名的唯一键，非法文件名字符替换为下划线）。
     * @param chapterTitle 当前章节名，与 JSON 一级键精确匹配（去首尾空白后）。
     */
    fun loadChapter(
        context: Context?,
        bookName: String?,
        chapterTitle: String?,
    ): List<ChapterAnnotation> {
        val ctx = context ?: return emptyList()
        val book = bookName?.trim().orEmpty()
        val title = chapterTitle?.trim().orEmpty()
        if (book.isEmpty() || title.isEmpty()) return emptyList()

        val json = runCatching {
            ctx.assets.open("$ASSET_DIR/${sanitizeFileName(book)}.json")
                .bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()

        return runCatching { AnnotationJsonCodec.parse(json, title) }
            .getOrDefault(emptyList())
    }

    /** 文件名净化：仅留汉字 / 字母 / 数字 / 连字符 / 下划线，其余替成下划线，防路径穿越与非法文件名。 */
    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[^\\p{IsHan}A-Za-z0-9_-]"), "_")
}
