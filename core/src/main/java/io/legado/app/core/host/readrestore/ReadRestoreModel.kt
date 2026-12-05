package io.legado.app.core.host.readrestore

/**
 * 重启恢复与撤销状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的标记与状态枚举，不引用 readpos / readprogress 两包（siblingFree）。
 */

/**
 * 阅读位置快照。
 *
 * @property bookId 书号；空白视为非法输入。
 * @property chapterIndex 章节下标。
 * @property pageInChapter 章内页下标。
 * @property atMs 落盘时间戳（调用方传入，Host 不取系统时钟）。
 */
data class Snapshot(
    val bookId: String,
    val chapterIndex: Int,
    val pageInChapter: Int,
    val atMs: Long,
)

/**
 * 恢复状态快照。
 *
 * @property current 当前生效快照；null 表示无保存记录。
 * @property undoStack 撤销栈（栈尾为最近一条），跨书切换时清空。
 * @property undoDepth 撤销栈深度，恒等于 undoStack.size。
 */
data class RestoreState(
    val current: Snapshot?,
    val undoStack: List<Snapshot>,
    val undoDepth: Int,
)

/** 事件封闭集合：阅读侧发动作，迁移规则收口在 [ReadRestoreHost]。 */
sealed interface RestoreEvent {
    /** 保存一条当前位置快照。 */
    data class Save(val snapshot: Snapshot) : RestoreEvent

    /** 取回指定书号的最近快照；找不到则 current 置空并进 Empty。 */
    data class Restore(val bookId: String) : RestoreEvent

    /** 撤销上一次保存：弹出栈顶成为 current。 */
    data object Undo : RestoreEvent

    /** 切书：只换 current，清空撤销栈（跨书撤销无意义）。 */
    data class SwitchBook(val bookId: String) : RestoreEvent

    /** 数据源报缺 / 报错，携带原因。 */
    data class DataMissing(val reason: String) : RestoreEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规；[REJECTED] 栈空撤销 / 未命中取回被拒；[EVICTED] 超上限逐出最旧；
 * [DEDUPED] 同位置连续保存只留最新；[CLEARED] 切书清空撤销栈。
 */
enum class RestoreMark { PLAIN, REJECTED, EVICTED, DEDUPED, CLEARED }

/** 宿主四态：Ready / Degraded（有被逐出的撤销项）/ Empty（无保存记录）/ Failed（携带 reason）。 */
enum class RestoreStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
