package io.legado.app.core.host.shelfbookend

/**
 * 书挡纯数据模型（为什么这样做：把书架分卷挡板的落点、倾角与总厚度收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import）。
 */

/**
 * 书挡落点（不可变，外部只读）。
 *
 * @property afterBook 挡板所靠那本书的 0 基下标（挡板落在该书之前的分卷处，口径见 Host 归一段）。
 * @property tilt 挡板倾角，落点越靠右越小，钳到 [0, 0.02]（判据④）。
 */
data class BookendSpec(
    val afterBook: Int,
    val tilt: Float,
)

/**
 * 书挡状态快照（不可变，外部只读）。
 *
 * @property specs 落点归一并裁限之后的书挡序列。
 * @property totalThickness 全部书厚钳制之后的累计厚度（mm）。
 */
data class BookendState(
    val specs: List<BookendSpec>,
    val totalThickness: Float,
)

/** 事件封闭集合：书架侧发动作，归一与落点规则收口在 [ShelfbookendHost]。 */
sealed interface ShelfbookendEvent {

    /** 载入书厚序列；逐本钳厚、累计超 300mm 落挡、超 4 个裁末端（判据①②③④⑤）。 */
    data class DataReady(val thicknessList: List<Float>) : ShelfbookendEvent

    /** 复位到无书态；累计统计不清零。 */
    data object Reset : ShelfbookendEvent
}

/** 本包内收口标记：常规接受 / 书厚越界钳制 / 累计落挡 / 超量裁末端 / 非有限拒入 / 空态拒入。 */
enum class ShelfbookendMark {
    PLAIN,

    /** 书厚越出 [3, 60] mm 被钳回。 */
    CLAMPED,

    /** 累计厚度越过 300mm 落了一个书挡。 */
    PLACED,

    /** 书挡超过 4 个，只保留末端 4 个。 */
    TRIMMED,

    /** 厚度为非有限浮点值，落 Failed。 */
    INVALID,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / trimmed）/ Empty（无书）/ Failed。 */
enum class ShelfbookendStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
