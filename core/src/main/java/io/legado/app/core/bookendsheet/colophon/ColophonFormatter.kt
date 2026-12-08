package io.legado.app.core.bookendsheet.colophon

/** 版权页版式：COMPACT 只留核心身份行；FULL 追加扩展键值对。 */
enum class ColophonStyle {
    COMPACT, FULL
}

object ColophonFormatter {

    // 缺失字段统一占位文案；纯文案不抛异常，保证断数据也能出页。
    private const val UNKNOWN = "未知"

    /** 空串与纯空白视同缺失，与 fallback 规则保持一致。 */
    private fun String.orUnknown(): String = ifBlank { UNKNOWN }

    /**
     * 把版权模型渲染成行列表。nowMs 为时间注入位，本实现不读系统时钟、不做日期格式化。
     */
    fun format(c: Colophon, style: ColophonStyle, nowMs: Long): List<String> {
        val core = listOf(
            "书名：${c.title.orUnknown()}",
            "作者：${c.author.orUnknown()}",
            "来源：${c.sourceName.orUnknown()}",
            "版本：${c.versionLabel.orUnknown()}",
            "构建时间戳：${c.builtAtMs}" // 时间以原始毫秒数落盘，避免引入 java.time
        )
        if (style == ColophonStyle.COMPACT) return core
        val extra = c.fields.entries
            .sortedBy { it.key } // FULL 模式扩展键值对按 key 升序，输出顺序稳定可测
            .map { (k, v) -> "$k：${v.ifBlank { UNKNOWN }}" }
        return core + extra
    }
}
