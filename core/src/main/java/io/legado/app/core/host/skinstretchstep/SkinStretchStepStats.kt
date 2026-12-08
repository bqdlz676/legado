package io.legado.app.core.host.skinstretchstep

/**
 * 分阶宿主统计快照：总判定数、拒绝数、五阶分桶计数与最近阶名。
 * data class 自带 copy/equals/hashCode，统计件不手写，避免字段新增时漏改。
 */
data class SkinStretchStepStats(
    val judged: Int,       // 成功落阶条数（含 Degraded）
    val rejected: Int,     // 落 Failed 条数
    val pick: Int,         // 选皮桶
    val soak: Int,         // 浸软桶
    val stretch: Int,      // 上绷桶
    val tamp: Int,         // 踩鼓桶
    val edgeNail: Int,     // 钉边桶
    val lastStage: String  // 最近一次落阶中文名，无记录记空串
) {
    /** 快照即自身：外部读到的就是宿主当前值。 */
    fun snapshot(): SkinStretchStepStats = this

    /** 五桶合计；应与 judged 相等，可用于自检分桶有无漏记。 */
    fun bucketTotal(): Int = pick + soak + stretch + tamp + edgeNail

    /** 落阶成功率：judged 占已收口条数之比；无记录记零，不除零。 */
    fun successRate(): Double {
        val total = judged + rejected
        return if (total == 0) 0.0 else judged.toDouble() / total.toDouble()
    }

    /** 末阶占比：钉边区条目占落阶条数之比；无记录记零。 */
    fun finalStageRate(): Double = if (judged == 0) 0.0 else edgeNail.toDouble() / judged.toDouble()

    /** 单阶占比：指定阶段桶占落阶条数之比；无记录记零，不除零。 */
    fun stageShare(stage: StretchStage): Double {
        val count = when (stage) {
            StretchStage.PICK_HIDE -> pick
            StretchStage.SOAK -> soak
            StretchStage.STRETCH -> stretch
            StretchStage.TAMP -> tamp
            StretchStage.EDGE_NAIL -> edgeNail
        }
        return if (judged == 0) 0.0 else count.toDouble() / judged.toDouble()
    }

    /** 拒绝率：Failed 占全部提交之比；无记录记零，不除零。 */
    fun rejectRate(): Double {
        val total = judged + rejected
        return if (total == 0) 0.0 else rejected.toDouble() / total.toDouble()
    }

    /** 工艺顺序上的五阶名一览，与计数桶一一对应。 */
    fun orderedStageLabels(): List<String> = listOf(
        StretchStage.PICK_HIDE.label,
        StretchStage.SOAK.label,
        StretchStage.STRETCH.label,
        StretchStage.TAMP.label,
        StretchStage.EDGE_NAIL.label
    )

    /** 空桶阶段名一览：计数为零的阶段列入，供面板补录提示。 */
    fun emptyStageLabels(): List<String> {
        val pairs = listOf(
            pick to StretchStage.PICK_HIDE.label,
            soak to StretchStage.SOAK.label,
            stretch to StretchStage.STRETCH.label,
            tamp to StretchStage.TAMP.label,
            edgeNail to StretchStage.EDGE_NAIL.label
        )
        return pairs.filter { it.first == 0 }.map { it.second }
    }

    companion object {
        /** 空态：计数全零，最近阶名空串，不用 null 占位。 */
        val Empty = SkinStretchStepStats(0, 0, 0, 0, 0, 0, 0, "")
    }
}
