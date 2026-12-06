package io.legado.app.core.host.bookmarkmark

/**
 * 书签增删状态机模型（目录面板 · 书签标记）。纯 JVM 纯数据，不持有任何 UI / 平台
 * 类型；本包独立声明自己的标记与状态枚举，不引用其他 host 包。
 */

/**
 * 书签记录。
 *
 * @property id 书签唯一标识。
 * @property chapterIndex 所在章节全量下标。
 * @property offset 章内偏移。
 * @property note 备注；null 与空串等价，均视为无注。
 */
data class Bookmark(
    val id: String,
    val chapterIndex: Int,
    val offset: Int,
    val note: String?,
)

/**
 * 书签快照（不可变，外部只读）。
 *
 * @property bookmarks 按 (chapterIndex, offset, id) 确定性排序后的书签列表。
 * @property max 书签上限；默认 [BookmarkMarkHost.DEFAULT_MAX]。
 */
data class MarkState(
    val bookmarks: List<Bookmark>,
    val max: Int,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [BookmarkMarkHost]。 */
sealed interface MarkEvent {
    /** 书签全量就绪（全量替换）。 */
    data class DataReady(val list: List<Bookmark>) : MarkEvent

    /** 书签数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : MarkEvent

    /** 新增书签；同位置重复添加只覆盖旧注，不占新位。 */
    data class Add(val bookmark: Bookmark) : MarkEvent

    /** 删除书签；目标 id 不存在不动作。 */
    data class Remove(val id: String) : MarkEvent

    /** 改备注；超长截断，null 与空串等价为无注。 */
    data class Rename(val id: String, val note: String?) : MarkEvent

    /** 复位：清空书签并回默认上限。 */
    data object Reset : MarkEvent
}

/** 本包内收口标记。[PLAIN] 常规；[REJECTED] 达上限被拒；[INVALID] 目标不存在；[CLAMPED] 备注被截断；[DEGRADED] 数据被降级处置。 */
enum class MarkMark { PLAIN, REJECTED, INVALID, CLAMPED, DEGRADED }

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有重复已合并；[Empty] 零书签；[Failed] 数据缺失。
 */
enum class MarkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
