package io.legado.app.core.host.inktable

/**
 * 墨案书案纯数据模型（为什么这样做：把案面器物与案面宽度收口成不可变快照，
 * 摆放坐标与宽度换算规则全部留在 Host 迁移器内；适用条件：纯 JVM 调度层，
 * 三包互不 import，不持有任何平台 / Compose / UI 类型，也不读系统时钟）。
 */

/**
 * 案上单件器物。
 *
 * @property name 器物名，同名列去重时以此为键（先到者保留，判据③）。
 * @property x 案面横向归一化坐标，钳到 [0,1]（判据②）。
 * @property y 案面纵向归一化坐标，钳到 [0,1]（判据②）。
 */
data class TableItem(
    val name: String,
    val x: Float,
    val y: Float,
)

/**
 * 书案状态快照（不可变，外部只读）。
 *
 * @property items 当前案面器物，超过 6 件只留前 6 件（判据④）。
 * @property deskWidth 案面宽度 dp，钳到 [320,1600]（判据①）。
 */
data class InktableState(
    val items: List<TableItem>,
    val deskWidth: Float,
)

/** 事件封闭集合：视觉侧只发事件，钳制 / 去重 / 裁切 / 重映射规则收口在 [InktableHost]。 */
sealed interface InktableEvent {

    /** 铺陈一批器物；坐标越界钳制、同名去重、超 6 件裁前 6（判据②③④）。 */
    data class DataReady(val items: List<TableItem>) : InktableEvent

    /** 改案面宽度；宽度越界钳制，器物 x 按新旧宽度比例重映射（判据①⑤）。 */
    data class SetDesk(val width: Float) : InktableEvent

    /** 复位到空案快照；累计统计不清零。 */
    data object Reset : InktableEvent
}

/** 本包内收口标记：常规接受 / 坐标或宽度钳制 / 同名去重 / 超量裁切 / 宽度重映射 / 非法输入拒入。 */
enum class InktableMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** deskWidth 或 x / y 越界被钳回。 */
    CLAMPED,

    /** 同名器物重复，保留先到者。 */
    DEDUPED,

    /** 器物超过 6 件，只保留前 6 件。 */
    TRIMMED,

    /** 案面宽度变化，x 按比例重映射。 */
    REMAPPED,

    /** 非有限浮点输入被拒，快照保持不动。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / deduped / trimmed / remapped）/ Empty（无器物）/ Failed。 */
enum class InktableStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
