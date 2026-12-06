package io.legado.app.core.host.shelfplaque

/**
 * 书架铭牌纯数据模型（为什么这样做：把分组铜牌的字长、书数归一与溢出判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 单块铭牌规格（不可变，外部只读）。
 *
 * @property group 分组名；空白项载入时跳过计 dropped（判据①）。
 * @property bookCount 分组内书数，钳到 [0, 500]，越界计 clamped（判据②）。
 */
data class PlaqueSpec(
    val group: String,
    val bookCount: Int,
)

/**
 * 铭牌状态快照（不可变，外部只读）。
 *
 * @property spec 当前铭牌规格；牌面显示名只取前 8 字（判据④）。
 * @property plateWidthDp 牌宽 = 64 + min(120, bookCount × 0.8)，钳到 [64, 184]（判据③）。
 * @property overflow 分组名超 8 字为 true，计 truncated（判据④）。
 */
data class PlaqueState(
    val spec: PlaqueSpec,
    val plateWidthDp: Float,
    val overflow: Boolean,
)

/** 事件封闭集合：书架侧发动作，归一 / 去重 / 截断规则收口在 [ShelfplaqueHost]。 */
sealed interface ShelfplaqueEvent {

    /** 载入分组批次；空白跳过、书数钳制、同名折叠、超 8 字截断（判据①②④⑤）。 */
    data class DataReady(val groups: List<PlaqueSpec>) : ShelfplaqueEvent

    /** 复位到无分组态；累计统计不清零。 */
    data object Reset : ShelfplaqueEvent
}

/** 本包内收口标记：常规接受 / 空白跳过 / 书数钳制 / 超长截断 / 同名折叠 / 空态或 Failed 拒入。 */
enum class ShelfplaqueMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 分组名空白，整条跳过。 */
    DROPPED,

    /** 书数越界被钳回 [0, 500]。 */
    CLAMPED,

    /** 分组名超 8 字，牌面只留前 8 字。 */
    TRUNCATED,

    /** 同名分组折叠，保留书数多者。 */
    DEDUPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 dropped / clamped / truncated / deduped）/ Empty（无分组）/ Failed。 */
enum class ShelfplaqueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
