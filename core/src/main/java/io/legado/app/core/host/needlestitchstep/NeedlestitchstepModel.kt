package io.legado.app.core.host.needlestitchstep

/**
 * 运针分阶模型：按针距把绣活切成上绷/起针/平针/盘金/收针五阶，纯 JVM 纯数值。
 *
 * 为什么按针距分阶：针法阶段的外在可测信号就是落针疏密——上绷最密、收针最疏，
 * 针距单调变化对应工艺阶段递进，故用四道针距边界做阶梯判定，不引入手感等不可测量。
 */

/** 分阶归因：READY 正常落阶；NAN_INPUT 入参含 NaN 或无穷；INVALID 针距为负。 */
enum class StepReason {
    READY,
    NAN_INPUT,
    INVALID,
}

/**
 * 运针分阶结论（字段全部非空，禁 null 兜底）。
 *
 * @property reason 分阶归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否给出有效阶位。
 * @property spacingMm 入参针距（毫米，原值回显便于排查）。
 * @property stageIndex 阶位序号：0 上绷 / 1 起针 / 2 平针 / 3 盘金 / 4 收针；非法记 -1。
 * @property stageName 阶位中文名。
 * @property boundaryHit 是否恰落在四道边界值之一上。
 * @property boundaryLabel 命中的边界文案；未命中为空串。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val spacingMm: Double,
    val stageIndex: Int,
    val stageName: String,
    val boundaryHit: Boolean,
    val boundaryLabel: String,
)

/** 事件封闭集合：壳层发动作，分阶规则收口在 [NeedlestitchstepHost]。 */
sealed interface StepEvent {

    /** 按针距落阶；非数落 NAN_INPUT，负值落 INVALID。 */
    data class Classify(
        val spacingMm: Double,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空分阶结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记与归因同构，便于观测打点直接枚举取值。 */
enum class StepMark {
    READY,
    NAN_INPUT,
    INVALID,
}

/** 宿主显式二态：Ready 已落阶；Failed 入参非法或非数。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Failed : StepStage
}

/**
 * 阶位元信息：把每档针距区间与工艺注记绑在一起，供壳层落阶后展示区间与说明。
 *
 * @property index 阶位序号，与 [StepResolution.stageIndex] 对齐。
 * @property name 阶位中文名。
 * @property lowerBoundMm 区间下界（毫米）；上绷下界取 0，其余为前一道边界。
 * @property upperBoundMm 区间上界（毫米）；收针无上界，记无穷大。
 * @property note 工艺注记：该阶典型走针方式与落针意图。
 */
data class StageMeta(
    val index: Int,
    val name: String,
    val lowerBoundMm: Double,
    val upperBoundMm: Double,
    val note: String,
)
