package io.legado.app.core.render

/**
 * 单帧渲染阶段记账 · 封闭状态模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔职责〕给定本帧各渲染阶段的分配毫秒与实测耗时，逐阶段出余量 / 超支判定，再汇总出整帧
 * 轨迹结论；不测量耗时、不读系统时钟、不调度线程，耗时样本由接线层回填。本件只做记账裁决：
 * 阶段内余量、哪几阶段超支、整帧是否守得住帧预算。
 *
 * 〔与既有件边界〕`core/perf/FrameBudgetAllocator` 管「帧前按权重把预算切给各任务 + 欠账
 * 回收 + 降级建议」，是预分配；[RenderStageAccountant] 管「帧后各阶段实测对账」，不回写分配
 * 权重、不发起降级。[RenderBudgetContract] 管特效档位降级梯，本件不砍层、不调粒子上限。
 *
 * 〔阶段登记〕度量 → 排版 → 装饰 → 叠加 四阶段固定枚举，次序即记账次序；阶段重复提交
 * 视为输入冲突。阶段内耗时 ≤ 分配 + 容差为 [StageVerdict.Within]；分配为 0 记
 * [StageVerdict.Skipped]；超出记 [StageVerdict.Overrun] 并带回负余量。
 *
 * 〔单位口径〕毫秒（Double）；不绑平台 Choreographer / FrameCallback。决策数据不可变，
 * 非法输入走封闭 sealed 分支，禁 `null` 兜底、禁裸抛、禁空白态。
 */
object RenderStageThresholds {

    /**
     * 默认帧预算（毫秒）：参照 16ms/帧口径。
     * 锚点：`docs/落文-规格切片/切片-08-性能红线.md:9`「翻页全程 16ms/帧」；本件口径以
     * 请求内传入的预算为准，此常量只作参照默认值。
     */
    const val DEFAULT_FRAME_BUDGET_MS: Double = 16.0

    /** 余量比较容差（毫秒）：避免累计误差把「恰好守线」误判为超支。 */
    const val ELAPSED_EPSILON: Double = 1e-6
}

/** 渲染阶段固定登记；[order] 自度量到叠加，即记账次序。 */
enum class RenderStage(val order: Int, val title: String) {
    /** 文本 / 字形度量：首次分页与重排的逐字测量。 */
    MEASURE(0, "度量"),

    /** 分页 / 列排布：竖排列宽、换行、落格。 */
    LAYOUT(1, "排版"),

    /** 装饰：首字下沉 / 浮动绕排 / 页眉页码 / 表格表头。 */
    DECORATION(2, "装饰"),

    /** 叠加：批注注音 / 进度线 / 特效贴图合成。 */
    OVERLAY(3, "叠加"),
}

/**
 * 阶段耗时样本（不可变；接线层回填实测值）。
 *
 * @property stage 阶段登记项。
 * @property allottedMs 本阶段分配毫秒（帧前分配结果回填）；0 表示本轮跳过。
 * @property elapsedMs 本阶段实测毫秒；须为有限值且 ≥ 0。
 */
data class StageSample(
    val stage: RenderStage,
    val allottedMs: Double,
    val elapsedMs: Double,
)

/** 阶段记账结论封闭集：守线 / 超支 / 跳过 三态互斥。 */
sealed class StageVerdict {

    /** 守线：耗时 ≤ 分配 + 容差；[headroomMs] 为正余量。 */
    data class Within(val headroomMs: Double) : StageVerdict()

    /** 超支：耗时 > 分配 + 容差；[headroomMs] 为负余量（= 分配 − 耗时）。 */
    data class Overrun(val headroomMs: Double) : StageVerdict()

    /** 跳过：分配为 0，本轮不执行；实测耗时若非 0 在记录中如实带回，不瞒报。 */
    data class Skipped(val elapsedMs: Double) : StageVerdict()
}

/**
 * 单阶段记账记录（不可变）。
 *
 * @property stage 阶段。
 * @property allottedMs 分配毫秒。
 * @property elapsedMs 实测毫秒。
 * @property verdict 阶段结论。
 */
data class StageRecord(
    val stage: RenderStage,
    val allottedMs: Double,
    val elapsedMs: Double,
    val verdict: StageVerdict,
)

/** 拒绝原因码：预算 / 样本维度非法；不补默认耗时、不静默抹掉超支阶段。 */
enum class AccountantRejectReason {
    /** 整帧预算非正（≤ 0）或非有限值：无帧预算可对账。 */
    BUDGET_INVALID,

    /** 样本集为空：无阶段可记账，须上层先回传本帧阶段样本。 */
    EMPTY_STAGES,

    /** 同一阶段重复提交：阶段账冲突，须上层去重。 */
    DUPLICATE_STAGE,

    /** 分配毫秒为负或非有限值：分配口径非法。 */
    ALLOTTED_INVALID,

    /** 实测耗时为负或非有限值：耗时口径非法。 */
    ELAPSED_INVALID,
}

/** 整帧记账结论封闭集：守线 / 阶段超支但整帧守线 / 整帧超支 / 数据不足 四态互斥。 */
sealed class FrameAccountState {

    /**
     * 整帧守线：各阶段均守线，总耗时 ≤ 帧预算。
     *
     * @property records 阶段记录，按 [RenderStage.order] 升序。
     * @property totalElapsedMs 各阶段实测合计。
     * @property totalBudgetMs 帧预算。
     * @property headroomMs 整帧正余量（= 预算 − 合计）。
     */
    data class OnTrack(
        val records: List<StageRecord>,
        val totalElapsedMs: Double,
        val totalBudgetMs: Double,
        val headroomMs: Double,
    ) : FrameAccountState()

    /**
     * 阶段超支但整帧守线：存在阶段超支，合计仍 ≤ 帧预算；[overrunStages] 逐条列出。
     */
    data class StageOverrun(
        val records: List<StageRecord>,
        val overrunStages: List<RenderStage>,
        val totalElapsedMs: Double,
        val totalBudgetMs: Double,
        val headroomMs: Double,
    ) : FrameAccountState()

    /**
     * 整帧超支：合计 > 帧预算 + 容差；[excessMs] 为超支毫秒（正）。
     */
    data class FrameOverrun(
        val records: List<StageRecord>,
        val overrunStages: List<RenderStage>,
        val totalElapsedMs: Double,
        val totalBudgetMs: Double,
        val excessMs: Double,
    ) : FrameAccountState()

    /**
     * 数据不足 / 输入非法：携带原因码与非法维度实测取值。
     */
    data class InsufficientData(val reason: String, val reasonCode: AccountantRejectReason) :
        FrameAccountState()
}

/** 状态机事件序列：按记账顺序记录观测与落定节点。 */
sealed class FrameAccountEvent {

    /** 收到一次帧记账请求。 */
    data class SamplesReceived(
        val samples: List<StageSample>,
        val budgetMs: Double,
    ) : FrameAccountEvent()

    /** 输入已检视；[valid] 为 false 时随后落不足分支。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : FrameAccountEvent()

    /** 单阶段记账落定。 */
    data class StageAssessed(val record: StageRecord) : FrameAccountEvent()

    /** 整帧结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: FrameAccountState) : FrameAccountEvent()
}
