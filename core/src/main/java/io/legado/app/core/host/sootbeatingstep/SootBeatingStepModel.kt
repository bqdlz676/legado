package io.legado.app.core.host.sootbeatingstep

/**
 * 捶墨分阶数据模型：以累计捶打次数为唯一进度量，落定五道工序阶段。
 *
 * 工序链条：烧烟 → 和胶 → 捶打 → 入模 → 晾墨。
 * 适用条件：本模型只记录捶打次数与批次注记，不承载烟料配方、胶料比例；
 * 与形制包（inkstickform）、色度排序包（glossweight）、兜底包（moldcrackblank）
 * 之间通过显式数据对象交接，不共享可变状态。
 */
data class BeatingRecord(
    /** 累计捶打次数（锤）：非负整数；负值由 Host 判为非法并返回错误码 */
    val hits: Int,
    /** 批次注记：可留空串，用于追溯是哪一炉墨坯；不参与阶段判定 */
    val batchNote: String
) {

    /** 次数是否非负；判定放在模型层，Host 据此决定走成功分支还是失败分支 */
    fun isNonNegative(): Boolean = hits >= 0

    /** 次数是否为零：零锤对应烧烟备料阶段，是边界判定的起点 */
    fun isZero(): Boolean = hits == 0

    /** 注记回退：留空串时给一个固定批次标记，避免注记槽位空白 */
    fun noteOrFallback(): String = batchNote.ifBlank { "未注记批次" }

    /** 紧凑标签：次数加注记，用于台账一行展示 */
    fun compactLabel(): String = "${hits}锤·${noteOrFallback()}"
}

/**
 * 工序交接边界：一次锤数边界连接相邻两阶。
 * [hits] 为边界锤数；[lower] 为边界归属的高阶侧说明，[upper] 为下一阶。
 * 为什么用对象承载：边界归属理由需要随阈值一起留档，不能只存一个整数。
 */
data class StepBoundary(
    /** 边界锤数 */
    val hits: Int,
    /** 边界之前所属的低阶 */
    val lower: BeatingStage,
    /** 边界之后进入的高阶 */
    val upper: BeatingStage
)

/**
 * 五道工序阶段。
 * [order] 为工序链条上的先后序号，越小越靠前；统计与进度展示按此序号排序。
 */
enum class BeatingStage(
    /** 工序中文名，直接用于注记与界面文案，不依赖外部字典 */
    val label: String,
    /** 工序先后序号：0 最前，4 最后 */
    val order: Int
) {
    /** 烧烟：炼制烟炱，尚未落锤 */
    SOOT_BURNING("烧烟", 0),

    /** 和胶：烟料与胶料初步拌和，捶打次数尚轻 */
    GLUE_MIXING("和胶", 1),

    /** 捶打：烟胶反复捶炼融合的主力阶段 */
    BEATING("捶打", 2),

    /** 入模：捶炼达标后压入墨模成型 */
    MOLDING("入模", 3),

    /** 晾墨：出模后静置阴干，脱去多余水分 */
    DRYING("晾墨", 4);

    /** 是否为最后一道工序；晾墨之后不再转阶 */
    fun isFinal(): Boolean = this == DRYING

    /**
     * 下一阶；已到末阶时返回自身。
     * 为什么不返回可空类型：工序推进需要确定落点，末阶自环比 null 更安全。
     */
    fun next(): BeatingStage = when (this) {
        SOOT_BURNING -> GLUE_MIXING
        GLUE_MIXING -> BEATING
        BEATING -> MOLDING
        MOLDING -> DRYING
        DRYING -> DRYING
    }
}

/**
 * 分阶判定错误码。
 * 为什么用错误码而不是异常：批次回灌时可能出现负值录入，
 * 判定失败也要留档并继续统计其他批次，流程不中断。
 */
enum class StepErrorCode {
    /** 捶打次数为负，属于录入笔误，退回校核 */
    NEGATIVE_HITS,

    /** 次数超出可记录范围（如溢出），按非法入参兜底 */
    INVALID_HITS
}

/**
 * 阶段进度信息：阶段、原始次数与在工序链上的序号。
 * 供注记与进度条直接取用，字段不为 null。
 */
data class StageInfo(
    /** 落定阶段 */
    val stage: BeatingStage,
    /** 原始捶打次数 */
    val hits: Int,
    /** 阶段序号，取自 [BeatingStage.order] */
    val order: Int
) {
    /** 阶段中文名直取，避免上层再拼枚举文案 */
    fun label(): String = stage.label
}

/**
 * 分阶判定封装结果。
 * 成功携带阶段信息与原始记录；失败携带错误码与中文原因，字段均不为 null。
 */
sealed class StepResult {

    /** 判定成功：[info] 为阶段进度，[record] 为原始批次记录 */
    data class Ok(val info: StageInfo, val record: BeatingRecord) : StepResult()

    /** 判定失败：[code] 为错误码，[reason] 为可回溯的中文说明 */
    data class Fail(val code: StepErrorCode, val reason: String) : StepResult()
}
