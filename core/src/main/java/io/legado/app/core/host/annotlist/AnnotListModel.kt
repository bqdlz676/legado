package io.legado.app.core.host.annotlist

/**
 * 批注列表状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用 quoteshelf / personpanel 等其他 host 包（siblingFree）。
 */

/** 批注类型：对应古籍五种标记中的四种，第五种由上层扩展。 */
enum class AnnotKind {
    HIGHLIGHT,
    UNDERLINE,
    NOTE,
    MARK,
}

/**
 * 一条批注。
 *
 * @property id 批注唯一标识；完全同 id 只保留首条。
 * @property bookId 所属书籍标识。
 * @property chapterIndex 所在章节全量下标。
 * @property offset 章内偏移。
 * @property kind 批注类型。
 * @property note 批注正文；null 表示无注。
 */
data class Annotation(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val offset: Int,
    val kind: AnnotKind,
    val note: String?,
)

/**
 * 批注快照（不可变，外部只读）。
 *
 * @property items 当前类型筛选后可见的批注；原始全量列表保存在 Host 内部。
 * @property kindFilter 类型过滤集；空集表示全部显示。
 * @property pendingDelete 两步删除确认中的待删 id；null 表示无待删项。
 */
data class AnnotState(
    val items: List<Annotation>,
    val kindFilter: Set<AnnotKind>,
    val pendingDelete: String?,
)

/** 事件封闭集合：批注侧发动作，迁移规则收口在 [AnnotListHost]。 */
sealed interface AnnotEvent {

    /** 批注全量就绪（全量替换，先按 id 去重）。 */
    data class DataReady(val list: List<Annotation>) : AnnotEvent

    /** 批注数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : AnnotEvent

    /** 按类型过滤；空集表示全部显示。 */
    data class FilterKind(val set: Set<AnnotKind>) : AnnotEvent

    /** 第一步：置待删；不真删，列表条数不变。 */
    data class AskDelete(val id: String) : AnnotEvent

    /** 第二步：确认删除待删项；无待删项记 INVALID。 */
    data object ConfirmDelete : AnnotEvent

    /** 取消待删；不删任何项。 */
    data object CancelDelete : AnnotEvent

    /** 复位：清空批注、过滤集与待删项。 */
    data object Reset : AnnotEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规通过；[INVALID] 引用了不存在的 id 或无待删项却确认；[DEGRADED] 有去重。
 */
enum class AnnotMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有去重或非法 id 被拒；[Empty] 零批注；
 * [Failed] 数据缺失，携带可读原因。
 */
enum class AnnotStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
