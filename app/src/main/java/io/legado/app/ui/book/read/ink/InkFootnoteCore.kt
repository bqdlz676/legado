package io.legado.app.ui.book.read.ink

/**
 * 脚注 / 正文链接面板纯状态机（对账 D03b；D03 外部 URL 跳转见阻塞清单2）。
 *
 * 口径：旧面未实现独立脚注 / 尾注模型（对账表 D03b），本件承接 core `footnotepopup`
 * 同款「登记 → 点击命中 → 面板显示脚注原文 → 关闭」闭环；锚点从正文抽取仍依赖引擎排版层，
 * 本件只维护已登记脚注表与开启 / 关闭状态，不解析链接、不抽锚点。
 */

/** 一条脚注：锚点标号 + 原文。 */
data class FootnoteEntry(
    val id: String,
    val label: String,
    val text: String,
)

/** 脚注面板状态：隐藏 / 已打开某条。 */
sealed interface FootnoteState {
    data object Hidden : FootnoteState

    data class Opened(val entry: FootnoteEntry) : FootnoteState
}

object InkFootnoteCore {

    /** 登记脚注表；同 id 后登记覆盖先登记；空 id 条目不入表。 */
    fun register(list: List<FootnoteEntry>): Map<String, FootnoteEntry> {
        val map = LinkedHashMap<String, FootnoteEntry>()
        list.forEach { entry ->
            if (entry.id.isNotBlank()) map[entry.id] = entry
        }
        return map
    }

    /** 打开指定脚注；id 不存在或表为空 → [FootnoteState.Hidden]。 */
    fun open(register: Map<String, FootnoteEntry>, id: String): FootnoteState {
        val entry = register[id] ?: return FootnoteState.Hidden
        return FootnoteState.Opened(entry)
    }

    /** 关闭面板。 */
    fun close(): FootnoteState = FootnoteState.Hidden

    /** 脚注面板标题：标号 + 截断后的首行原文；空原文回落标号。 */
    fun panelTitle(entry: FootnoteEntry): String {
        val head = entry.text.lineSequence().firstOrNull().orEmpty().trim()
        if (head.isEmpty()) return entry.label
        return if (head.length > 20) entry.label + " " + head.take(19) + "…" else entry.label + " " + head
    }
}
