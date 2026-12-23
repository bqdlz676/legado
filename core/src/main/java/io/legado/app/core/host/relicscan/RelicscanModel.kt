package io.legado.app.core.host.relicscan

/**
 * 正文器物识别模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：名物词表逐条在段落正文里扫命中，回执给偏移与词条 id；
 * 重叠区间按最长词条优先，同长重叠时取起始下标靠前的词条，仍并列记为歧义。
 */

/**
 * 名物词条。
 *
 * @property id 词条稳定编号，空串视为非法入参。
 * @property name 器物词面，长度 ≥1；扫描按该词面做原文匹配。
 */
data class ScanEntry(
    val id: String,
    val name: String,
)

/**
 * 一条正文命中。
 *
 * @property entryId 命中词条编号，回源到 [ScanEntry.id]。
 * @property name 命中词面，与词条名逐字一致。
 * @property startIndex 命中段落在正文里的起始下标（含）。
 * @property length 命中词面长度，与 [name] 长度一致。
 */
data class ScanHit(
    val entryId: String,
    val name: String,
    val startIndex: Int,
    val length: Int,
)

/**
 * 识别事件回执集合。
 */
sealed interface ScanEvent {

    /** 输入一次扫描：正文 [text] 与名物词表 [entries]。 */
    data class Probe(
        val text: String,
        val entries: List<ScanEntry>,
    ) : ScanEvent

    /** 扫描结果回执：命中只读表。 */
    data class Result(
        val hits: List<ScanHit>,
    ) : ScanEvent
}
