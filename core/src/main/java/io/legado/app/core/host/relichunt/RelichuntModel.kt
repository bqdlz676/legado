package io.legado.app.core.host.relichunt

/**
 * 线索递进查找模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：一组线索词分别在正文里计数，命中数高者居前；命中数相同按首次出现位置靠前优先，
 * 仍并列时按编号字典序兜底。
 */

/**
 * 一条器物线索。
 *
 * @property id 器物稳定编号，空串视为非法入参。
 * @property name 器物称谓，用于回执展示。
 * @property words 递进线索词表；逐词在正文里做原文匹配。
 */
data class ClueSpec(
    val id: String,
    val name: String,
    val words: List<String>,
)

/**
 * 一个排序后的候选器物。
 *
 * @property id 器物编号，回源到 [ClueSpec.id]。
 * @property name 器物称谓。
 * @property hitCount 命中的不同线索词个数。
 * @property firstPosition 首个命中词在正文里的起始下标；未命中不进候选。
 */
data class HuntCandidate(
    val id: String,
    val name: String,
    val hitCount: Int,
    val firstPosition: Int,
)

/**
 * 查找事件回执集合。
 */
sealed interface HuntEvent {

    /** 输入一次查找：正文 [text] 与线索表 [clues]。 */
    data class Probe(
        val text: String,
        val clues: List<ClueSpec>,
    ) : HuntEvent

    /** 查找结果回执：已排序候选只读表。 */
    data class Result(
        val candidates: List<HuntCandidate>,
    ) : HuntEvent
}
