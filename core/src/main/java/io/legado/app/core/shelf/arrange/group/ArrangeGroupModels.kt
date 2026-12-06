package io.legado.app.core.shelf.arrange.group

/**
 * 分组归并 · 结果模型（不可变纯数据）。
 *
 * 为什么结果必须带留痕：同名合并、空组剔除、组内去重都是有损折叠；不留痕则上层无法核对
 * 丢弃 / 合并了什么，脏数据会被静默吞掉。本件只载结果形态，折叠规则在 [ArrangeGroupMerger]。
 */

/** 留痕类别：别名并入 / 空组剔除 / 组内去重丢弃；三类互斥，便于单测按类别回源断言。 */
enum class ArrangeGroupTraceKind {
    /** 别名并入：不同原文拼写规范化后落到同一组名，记录被吸收的别名。 */
    MERGED_ALIAS,

    /** 空组剔除：归并后组内无书，整组壳被移除，记录被剔除的组名。 */
    EMPTY_DROPPED,

    /** 组内去重丢弃：同 id 重复条目只保首条，后续重复条目在此留痕。 */
    DEDUP_DROPPED,
}

/**
 * 一条折叠 / 剔除留痕记录（不可变）。
 * @param kind 留痕类别，见 [ArrangeGroupTraceKind]。
 * @param detail 人读明细：别名原文 / 被剔组名 / 被弃条目 id 与书名；固定文案供单测逐字核对。
 */
data class ArrangeGroupTrace(
    val kind: ArrangeGroupTraceKind,
    val detail: String,
)

/**
 * 归并后的一个分组（不可变）。
 * @param name 规范化组名；恒非空，空白名已回落 [ArrangeGroupConstants.FALLBACK_GROUP_NAME]。
 * @param books 组内书籍，保首次出现次序；同 id 重复已被折叠。
 */
data class ArrangeGroupBucket(
    val name: String,
    val books: List<ArrangeGroupBook>,
)

/**
 * 归并总结果（不可变）。
 * @param buckets 归并后分组，按组名首次出现顺序收录（LinkedHashMap 口径）。
 * @param traces 留痕序列，按发生先后收录；空折叠时为空列表，不留空壳记录。
 */
data class ArrangeGroupReport(
    val buckets: List<ArrangeGroupBucket>,
    val traces: List<ArrangeGroupTrace>,
)
