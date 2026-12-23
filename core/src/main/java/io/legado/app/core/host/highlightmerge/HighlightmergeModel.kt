package io.legado.app.core.host.highlightmerge

/**
 * 高亮合并状态机模型（正文标注 · 同段重叠区间归并）。纯 JVM 纯数据，不持有任何 UI /
 * 平台类型；本包独立声明自己的区间、归并结果与状态枚举，不引用其他 host 包。
 */

/**
 * 待合并高亮区间。
 *
 * @property id 高亮唯一标识；空白串视为非法记录。
 * @property paragraphIndex 所在段落全量下标；负值视为非法记录。
 * @property start 区间起（含）；须满足 0 <= start < end，否则非法。
 * @property end 区间止（不含）。
 * @property note 备注；null 与空串等价，均视为无注。
 */
data class HighlightMark(
    val id: String,
    val paragraphIndex: Int,
    val start: Int,
    val end: Int,
    val note: String?,
)

/**
 * 合并后的一条高亮区间（不可变，外部只读）。
 *
 * @property paragraphIndex 区间共同所属段落下标。
 * @property start 合并后左界（取所涉区间最小起点）。
 * @property end 合并后右界（取所涉区间最大止点）。
 * @property markCount 归并进来的原始高亮条数。
 * @property sourceIds 来源高亮 id，按字典序确定性排列。
 */
data class MergedSpan(
    val paragraphIndex: Int,
    val start: Int,
    val end: Int,
    val markCount: Int,
    val sourceIds: List<String>,
)

/**
 * 合并结果快照（不可变，外部只读）。
 *
 * @property spans 合并后的区间清单，按 (paragraphIndex, start) 确定性排序。
 */
data class MergeState(
    val spans: List<MergedSpan>,
)

/** 事件封闭集合：视觉侧发动作，合并规则收口在 [HighlightmergeHost]。 */
sealed interface MergeEvent {
    /** 高亮全量就绪（全量替换后重算合并）。 */
    data class DataReady(val list: List<HighlightMark>) : MergeEvent

    /** 高亮数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : MergeEvent

    /** 复位：清空区间。 */
    data object Reset : MergeEvent
}

/** 本包内收口标记。[PLAIN] 常规；[MERGED] 本轮有区间被并入他段；[INVALID] 非法记录被丢弃；[DEGRADED] 数据经降级处置。 */
enum class MergeVerdict { PLAIN, MERGED, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有重叠区间已合并；[Empty] 零有效高亮；[Failed] 数据缺失。
 */
enum class MergeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
