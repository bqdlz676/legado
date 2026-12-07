package io.legado.app.core.host.flyerframestep

import kotlin.math.isFinite

/**
 * 牵伸分阶判定入口（Host 层）。
 *
 * 边界归属写死：四条边界值一律归低阶（下界含入）。
 * 理由：临界牵伸仍接近上一阶段的出口状态，保守留在低阶，可避免临界波动被
 * 抬入高阶后把不匀率放大；若归高阶，小幅抖动就会在阶间反复横跳。
 */
class FlyerFrameStepHost {

    /**
     * 判定单条牵伸倍数所属阶段。
     *
     * @param draftRatio 牵伸倍数
     * @return 确定结果；非法入参 stage 为 null，不抛异常
     */
    fun classify(draftRatio: Double): DraftStepModel {
        // 第一关：非数值先拦，NaN 参与区间比较会落到错误分支。
        if (!draftRatio.isFinite()) {
            return DraftStepModel.fallback(draftRatio, DraftStepModel.CODE_NAN)
        }

        // 第二关：小于等于 0 不成立；小于 1 也视为无牵伸，按非法口径处理。
        if (draftRatio <= 0.0 || draftRatio < 1.0) {
            return DraftStepModel.fallback(draftRatio, DraftStepModel.CODE_RANGE)
        }

        // 第三关：超出细纱上限，已脱离本注记覆盖范围。
        if (draftRatio > DraftStepConst.RATIO_MAX) {
            return DraftStepModel.fallback(draftRatio, DraftStepModel.CODE_OVER)
        }

        // 是否踩在边界上：命中任一常量边界即标记，供统计层单独盘点临界批次。
        val onBoundary = DraftStepConst.BOUNDARIES.any { boundary ->
            kotlin.math.abs(draftRatio - boundary) < 1e-9
        }

        val stage = when {
            // 络筒：几乎不牵伸，区间含上边界 1.2。
            draftRatio <= DraftStepConst.BOUND_LOW -> DraftStage.WINDING

            // 梳棉：(1.2, 3.0]，上边界 3.0 归本阶。
            draftRatio <= DraftStepConst.BOUND_MID1 -> DraftStage.CARDING

            // 制条：(3.0, 6.0]，上边界 6.0 归本阶。
            draftRatio <= DraftStepConst.BOUND_MID2 -> DraftStage.DRAWING

            // 粗纱：(6.0, 12.0]，上边界 12.0 归本阶。
            draftRatio <= DraftStepConst.BOUND_MID3 -> DraftStage.ROVING

            // 细纱：(12.0, 60.0]，余下的有效区间全部落入本阶。
            else -> DraftStage.SPINNING
        }

        return DraftStepModel(
            draftRatio = draftRatio,
            stage = stage,
            onBoundary = onBoundary,
            errorCode = DraftStepModel.CODE_OK
        )
    }

    /**
     * 批量判定：逐条独立归类，返回顺序与入参一致。
     * 单条非法不影响其余条目，非法条目在结果集中以错误码体现。
     */
    fun classifyAll(ratios: List<Double>): List<DraftStepModel> {
        val result = ArrayList<DraftStepModel>(ratios.size)
        for (ratio in ratios) {
            result.add(classify(ratio))
        }
        return result
    }

    /**
     * 判断牵伸倍数是否落在有效工艺区间。
     * 抽出给统计层复用：放行口径与 classify 完全一致，避免两处标准漂移。
     */
    fun isValidRatio(ratio: Double): Boolean {
        if (!ratio.isFinite()) return false
        if (ratio <= 0.0 || ratio < 1.0) return false
        return ratio <= DraftStepConst.RATIO_MAX
    }

    /**
     * 找离给定倍数最近的边界值。
     * @return 最近边界；非有限输入返回 null，不猜最近值。
     */
    fun nearestBoundary(ratio: Double): Double? {
        if (!ratio.isFinite()) return null
        return DraftStepConst.BOUNDARIES.minByOrNull { kotlin.math.abs(it - ratio) }
    }

    /**
     * 生成阶段可读描述：阶段名加区间说明。
     * 用于报告行内批注；非法输入返回原因码文本，不抛异常。
     */
    fun describe(ratio: Double): String {
        val model = classify(ratio)
        val stage = model.stage ?: return "未归类（${model.errorCode}）"
        val rangeText = when (stage) {
            DraftStage.WINDING -> "[1.0, 1.2]"
            DraftStage.CARDING -> "(1.2, 3.0]"
            DraftStage.DRAWING -> "(3.0, 6.0]"
            DraftStage.ROVING -> "(6.0, 12.0]"
            DraftStage.SPINNING -> "(12.0, 60.0]"
        }
        return "${stage.label} ${rangeText}"
    }

    /**
     * 估算相邻阶段之间的跨度倍数。
     * 上边界除以下边界，用于观察各档牵伸放宽幅度；边界为 0 时记 1.0，不除零。
     */
    fun stageSpan(lower: Double, upper: Double): Double {
        if (lower <= 0.0 || upper <= 0.0) return 1.0
        return upper / lower
    }

    /**
     * 取某阶段的区间上下界。
     * 返回闭区间文本对应的数值对，供工艺表逐档核对；阶段名与枚举一一对应。
     */
    fun stageBounds(stage: DraftStage): Pair<Double, Double> = when (stage) {
        DraftStage.WINDING -> 1.0 to DraftStepConst.BOUND_LOW
        DraftStage.CARDING -> DraftStepConst.BOUND_LOW to DraftStepConst.BOUND_MID1
        DraftStage.DRAWING -> DraftStepConst.BOUND_MID1 to DraftStepConst.BOUND_MID2
        DraftStage.ROVING -> DraftStepConst.BOUND_MID2 to DraftStepConst.BOUND_MID3
        DraftStage.SPINNING -> DraftStepConst.BOUND_MID3 to DraftStepConst.RATIO_MAX
    }

    /**
     * 判断两条牵伸记录是否同阶。
     * 非法条目之间视为不同阶；用于快速筛出阶内批次。
     */
    fun sameStage(a: DraftStepModel, b: DraftStepModel): Boolean {
        if (!a.isValid || !b.isValid) return false
        return a.stage == b.stage
    }

    /**
     * 取阶段名次：有效记录返回阶段排名，非法返回 0。
     * 名次与枚举 rank 一致，供轨迹序列直接作图。
     */
    fun rankOf(model: DraftStepModel): Int = model.stage?.rank ?: 0

    /**
     * 批量生成可读阶段描述。
     * 顺序与入参一致；非法条目描述原因码，不中断整批文本拼装。
     */
    fun describeAll(ratios: List<Double>): List<String> = ratios.map { describe(it) }

    /**
     * 阶段名次中文标签：阶段名加阶次。
     * 用于表头与批注，文案固定由枚举拼接，避免手写漂移。
     */
    fun stageLabelWithRank(stage: DraftStage): String = "${stage.label}（${stage.rank}阶）"
}
