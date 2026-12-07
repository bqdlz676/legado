package io.legado.app.core.host.tablecite

/**
 * 地址互转模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：A1 式地址（列字母 + 1 起行号）与 0 起行列下标双向精确换算；列字母支持 AA、AB 多位。
 */

/**
 * 0 起行列下标引用。
 *
 * @property col 列 0 起下标。
 * @property row 行 0 起下标。
 */
data class CellRef(
    val col: Int,
    val row: Int,
)

/**
 * 地址事件回执集合。
 */
sealed interface CiteEvent {

    /** 编码：由 0 起下标 [col]、[row] 转 A1 地址，调用时刻 [nowMs] 由外部传入。 */
    data class Encode(
        val col: Int,
        val row: Int,
        val nowMs: Long,
    ) : CiteEvent

    /** 解码：由 A1 地址 [address] 转 0 起下标，调用时刻 [nowMs] 由外部传入。 */
    data class Decode(
        val address: String,
        val nowMs: Long,
    ) : CiteEvent

    /** 互转结果回执：[ref] 为下标引用，[address] 为规范 A1 地址。 */
    data class Result(
        val ref: CellRef,
        val address: String,
    ) : CiteEvent
}
