package io.legado.app.core.host.bookmarkfold

/**
 * 书签折叠状态机模型（目录面板 · 同章近距书签归并）。纯 JVM 纯数据，不持有任何 UI /
 * 平台类型；本包独立声明自己的记录、分组与状态枚举，不引用其他 host 包。
 */

/**
 * 待折叠书签记录。
 *
 * @property id 书签唯一标识；空白串视为非法记录。
 * @property chapterIndex 所在章节全量下标；负值视为非法记录。
 * @property offset 章内偏移；负值视为非法记录。
 * @property note 备注；null 与空串等价，均视为无注。
 */
data class FoldMark(
    val id: String,
    val chapterIndex: Int,
    val offset: Int,
    val note: String?,
)

/**
 * 折叠后的一条书签组（不可变，外部只读）。
 *
 * @property chapterIndex 组内书签共同所属章节下标。
 * @property anchorOffset 组内最早偏移（被保留的代表偏移）。
 * @property memberCount 组内原始书签条数（含代表书签）。
 * @property memberIds 组成员 id，按字典序确定性排列。
 * @property note 代表书签备注；null 表示无注。
 */
data class FoldGroup(
    val chapterIndex: Int,
    val anchorOffset: Int,
    val memberCount: Int,
    val memberIds: List<String>,
    val note: String?,
)

/**
 * 折叠结果快照（不可变，外部只读）。
 *
 * @property groups 折叠后的书签组清单，按 (chapterIndex, anchorOffset) 确定性排序。
 * @property threshold 折叠阈值（章内偏移差，严格小于该值才归并）。
 */
data class FoldState(
    val groups: List<FoldGroup>,
    val threshold: Int,
)

/** 事件封闭集合：视觉侧发动作，折叠规则收口在 [BookmarkfoldHost]。 */
sealed interface FoldEvent {
    /** 书签全量就绪（全量替换后重算折叠）。 */
    data class DataReady(val list: List<FoldMark>) : FoldEvent

    /** 书签数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : FoldEvent

    /** 复位：清空分组并回默认阈值。 */
    data object Reset : FoldEvent
}

/** 本包内收口标记。[PLAIN] 常规；[FOLDED] 本轮有书签被并入他组；[INVALID] 非法记录被丢弃；[DEGRADED] 数据经降级处置。 */
enum class FoldVerdict { PLAIN, FOLDED, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有近距书签已折叠；[Empty] 零有效书签；[Failed] 数据缺失。
 */
enum class FoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
