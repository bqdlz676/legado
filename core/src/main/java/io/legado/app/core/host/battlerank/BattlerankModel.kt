package io.legado.app.core.host.battlerank

/**
 * 战功排序模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：每名单位按斩获、支援、存活三档加权折算战功分；按分数降序排名，
 * 同分先比存活、再比斩获、最后按标识升序；非法入参由宿主判 Failed，不做静默兜底。
 */

/**
 * 一条战功原始记录。
 *
 * @property id 单位标识，同批次内唯一且非空。
 * @property kills 斩获数，不得为负。
 * @property assists 支援数，不得为负。
 * @property survived 存活数（存活档位权重口径），不得为负。
 */
data class RankEntry(
    val id: String,
    val kills: Int,
    val assists: Int,
    val survived: Int,
)

/**
 * 一行排名结果。
 *
 * @property id 单位标识。
 * @property score 加权战功分。
 * @property kills 原始斩获数。
 * @property assists 原始支援数。
 * @property survived 原始存活数。
 * @property rank 名次，1 起，按排序位置顺次编号。
 */
data class RankedRow(
    val id: String,
    val score: Double,
    val kills: Int,
    val assists: Int,
    val survived: Int,
    val rank: Int,
)

/**
 * 排序事件回执集合。
 */
sealed interface RankEvent {

    /** 输入一次战功统计：原始记录只读表 [entries]，调用时刻 [nowMs] 由外部传入。 */
    data class Probe(
        val entries: List<RankEntry>,
        val nowMs: Long,
    ) : RankEvent

    /** 排序结果回执：名次只读表 [rows]。 */
    data class Result(
        val rows: List<RankedRow>,
    ) : RankEvent
}
