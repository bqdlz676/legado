package io.legado.app.core.host.sealcase

/**
 * 印匣抽屉契约：书籍详情页按印章数量与尺寸算隔层排布，纯 JVM 内核，
 * 不持有 UI / 平台类型；本包与其他 host 子目录互不 import。
 */

/**
 * 匣内一枚印章（不可变，外部只读）。
 *
 * @property index 匣内隔层序号；同序号重复只保留先到者（判据③）。
 * @property sealName 印章名，空白兜底为「无名章」（判据①）。
 * @property sizeMm 印面尺寸 mm，钳到 [8, 40]（判据②）。
 */
data class SealSlot(
    val index: Int,
    val sealName: String,
    val sizeMm: Float,
)

/**
 * 印匣状态快照（不可变，外部只读）。
 *
 * @property slots 当前归一化后的印章清单。
 * @property opened 印匣抽屉是否展开。
 */
data class SealcaseState(
    val slots: List<SealSlot>,
    val opened: Boolean,
)

/** 事件封闭集合：印章清单就绪、开合匣盖、复位；迁移规则收口在 [SealcaseHost]。 */
sealed interface SealcaseEvent {
    /** 下发印章清单；空白名兜底、尺寸钳制、同序号去重、超量截断（判据①②③④）。 */
    data class DataReady(val list: List<SealSlot>) : SealcaseEvent

    /** 切换匣盖开合；匣内无印时被拒（判据⑤）。 */
    data object ToggleCase : SealcaseEvent

    /** 复位到空匣、闭合态。 */
    data object Reset : SealcaseEvent
}

/** 处置标记：常规接受 / 空白名兜底 / 尺寸钳制 / 同序号去重 / 超量截断 / 拒入 / 非法输入。 */
enum class SealcaseMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 印章名空白，兜底为「无名章」（判据①）。 */
    FILLED,

    /** 尺寸越界被钳回（判据②）。 */
    CLAMPED,

    /** 同隔层序号重复，保留先到者（判据③）。 */
    DEDUPED,

    /** 印章超 8 枚，只留尺寸最大的 8 枚（判据④）。 */
    TRIMMED,

    /** 空匣开合被拒（判据⑤）。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded(有 filled/clamped/deduped/trimmed) / Empty(无印) / Failed。 */
enum class SealcaseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
