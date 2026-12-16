package io.legado.app.core.text.layout.assembly

/**
 * 单阶段执行记录：阶段标识、耗时、产出摘要。
 *
 * @property elapsedMs 本阶段墙钟耗时（毫秒）；仅作体检计数，不参与排版正确性判定。
 */
data class StageRecord(
    val stage: AssemblyStage,
    val elapsedMs: Long,
    val output: StageOutput,
)

/**
 * 总装报告：一次 [Assembler.assemble] 的全部接线痕迹。
 *
 * @property ok 全流程未抛异常为 true；任一阶段失败即 false。
 * @property executed 实际执行过的阶段序列，顺序与 [AssemblyStage.declaredOrder] 一致。
 * @property records 每阶段的耗时与产出摘要，与 [executed] 同位对应。
 * @property skipped 未执行的阶段：未注入函数、失败降级连带跳过、或阶段自报跳过。
 * @property failedStage 抛异常的阶段；未失败记 null。
 * @property priorOutputs 失败降级前已完成阶段的产出摘要；正常路径即全部已执行阶段。
 */
data class AssemblyReport(
    val ok: Boolean,
    val executed: List<AssemblyStage>,
    val records: List<StageRecord>,
    val skipped: List<AssemblyStage>,
    val failedStage: AssemblyStage?,
    val priorOutputs: Map<AssemblyStage, StageOutput>,
) {

    /** 已执行阶段数；与 [executed] 同位。 */
    val executedCount: Int get() = executed.size

    /** 报告内是否保留了前序成果（降级路径下至少含失败阶段之前的记录）。 */
    val retainedPriorCount: Int get() = priorOutputs.size
}
