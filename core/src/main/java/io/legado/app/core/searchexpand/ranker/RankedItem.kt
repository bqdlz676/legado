package io.legado.app.core.searchexpand.ranker

/**
 * 排序后的一条命中结论：最终得分、位次与原始字段一并回传，[rank] 从 1 起。
 *
 * @param originalIndex 原始候选下标；与输入序列对齐，供上层回源
 * @param surface 命中文面原样回传
 * @param score 最终得分：词长加权 + 头部位次加分；分数高者排前
 * @param position 钳制后的命中起始下标（负值已归 0）
 * @param matchLength 钳制后的命中词长（负值已归 0）
 * @param rank 排序位次，1 起；与列表下标对齐，便于上层展示名次
 */
data class RankedItem(
    val originalIndex: Int,
    val surface: String,
    val score: Int,
    val position: Int,
    val matchLength: Int,
    val rank: Int,
)

/**
 * 排序留痕汇总：位置加分、长度破并列、稳定保序三类计数逐条可回源；成功态必带本对象。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 synonym / queryplan / ranker 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；与既有 `dict/historyglue`、`dict/entry` 各包 `Trace` 亦 FQN 隔离，详见批单 DUP 节。
 */
data class Trace(
    /** 拿到头部位次加分的候选数。 */
    val positionBoosted: Int,

    /** 同分且靠词长二次拆开的相邻候选对数。 */
    val tieBrokenByLength: Int,

    /** 同分同词长、按下标兜底保序的相邻候选对数。 */
    val stableTieKept: Int,

    /** 文面为空白、未占位的候选条数。 */
    val blankCount: Int,
)

/**
 * 排序结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface RankOutcome {

    /**
     * 排序态：至少一条存活候选。条目按得分降序 → 词长降序 → 原始下标升序，
     * 稳定确定性排序，不引入随机 / 哈希次序。
     */
    data class Ranked(
        val items: List<RankedItem>,
        val trace: Trace,
    ) : RankOutcome

    /**
     * 空态：输入序列为空，或候选文面全为空白。带原因与空白计数交上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val blankCount: Int,
    ) : RankOutcome
}
