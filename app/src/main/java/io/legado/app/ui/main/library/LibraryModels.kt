package io.legado.app.ui.main.library

/**
 * 馆藏浏览页模型（X71）。
 *
 * 状态提升：本子域只持有折平后的只读视图，不直接持有内核索引；内核枚举 / 过滤收口在
 * [LibraryCatalog]。字段为空由详情件与空态兜底，不抛异常、不留白。
 */

/** 馆藏三类模式；wire 与发现页库藏条目 key 逐字一致。 */
enum class LibraryMode(val wire: String, val title: String) {
    DICT("dict", "字典"),
    PLACE("place", "地名"),
    ALLUSION("allusion", "典故");

    companion object {
        fun fromWire(raw: String?): LibraryMode =
            entries.firstOrNull { it.wire == raw?.trim() } ?: DICT
    }
}

/** 条目大类（列表内区分单字 / 复词 / 地名 / 典故）。 */
enum class LibraryEntryKind { DICT_CHAR, DICT_WORD, PLACE, ALLUSION }

/** 分类树节点：类目键、展示名、在册条目数。 */
data class LibraryCategory(
    val key: String,
    val title: String,
    val count: Int,
)

/**
 * 浏览条目只读视图。
 *
 * @param id 内核主键（字头 / 词形 / placeId / 典故 id）
 * @param title 主标题
 * @param subtitle 一行副题（拼音 / 朝代 / 首义项 / 一句话释义）
 * @param kind 条目大类
 * @param categoryKey 所属分类树节点键
 * @param pinyin 拼音（字典 / 典故），无载为 null
 * @param radical 部首（单字），无载为 null
 * @param strokes 笔画（单字），无载为 null
 * @param senses 义项 / 释义列表
 * @param shuowen 《说文》释文（单字），无载为 null
 * @param usage 古籍用例（单字），无载为空列表
 * @param aliases 别称 / 异称
 * @param superior 上级政区（地名），无载为 null
 * @param note 沿革 / 一句话说明
 * @param fromYear 存在起年（公元年，负为公元前）；无载为 null
 * @param toYear 存在止年；无载为 null
 * @param era 朝代图层名（地名），无载为 null
 * @param tierLabel 坐标层级标签（地名）
 * @param kindLabel 点 / 面标签（地名）
 * @param confidenceLabel 置信度标签（地名）
 * @param sourceLabel 出处标注，不允许为空
 * @param detail 详情半屏完整内容（典故本事 + 原文引句）
 */
data class LibraryEntryRef(
    val id: String,
    val title: String,
    val subtitle: String,
    val kind: LibraryEntryKind,
    val categoryKey: String,
    val pinyin: String? = null,
    val radical: String? = null,
    val strokes: Int? = null,
    val senses: List<String> = emptyList(),
    val shuowen: String? = null,
    val usage: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
    val superior: String? = null,
    val note: String = "",
    val fromYear: Int? = null,
    val toYear: Int? = null,
    val era: String? = null,
    val tierLabel: String? = null,
    val kindLabel: String? = null,
    val confidenceLabel: String? = null,
    val sourceLabel: String,
    val detail: String = "",
)
