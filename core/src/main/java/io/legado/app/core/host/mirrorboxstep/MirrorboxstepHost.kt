package io.legado.app.core.host.mirrorboxstep

import kotlin.math.abs
import kotlin.math.isFinite

/**
 * 浓淡落阶宿主：纯函数，不读系统钟、不做 IO。
 * 分界写死在 companion，避免调用方各传一套阈值导致同值落不同阶。
 */
class MirrorboxstepHost {

    /**
     * 落阶主入口。
     * 归属规则写死：左闭右开，等于分界 0.2 / 0.4 / 0.6 / 0.8 归入上一阶；
     * 上界 1.0 闭，归入酽。先判有限性再判区间，防止 NaN 比较全部失配。
     */
    fun classify(raw: Double): MirrorboxstepModel {
        val code = validate(raw)
        if (code != MirrorboxstepCode.Ok) {
            return fail(code, raw, messageOf(code))
        }

        val bounds = BOUNDARIES
        var index = MirrorboxStep.Yan.index
        for (i in 0 until MirrorboxStep.entries.size - 1) {
            if (raw < bounds[i + 1]) {
                index = i
                break
            }
        }
        val step = MirrorboxStep.byIndex(index) ?: MirrorboxStep.Yan
        val lower = bounds[index]
        val upper = bounds[index + 1]
        val hit = bounds.any { it == raw }

        return MirrorboxstepModel(
            stage = MirrorboxstepStage.Ready,
            code = MirrorboxstepCode.Ok,
            raw = raw,
            step = step,
            index = step.index,
            lower = lower,
            upper = upper,
            boundaryHit = hit,
            message = "ok"
        )
    }

    /** 批量落阶：逐条透传，不在本层合并阶次。 */
    fun classifyAll(values: List<Double>): List<MirrorboxstepModel> {
        return values.map { classify(it) }
    }

    /** 阶名直查：供展示层按序号取 label，非法序号回退空串。 */
    fun labelOf(index: Int): String {
        return MirrorboxStep.byIndex(index)?.label ?: ""
    }

    /** 五阶名按序号排列：供图例 / 筛选项一次取全，不依赖枚举内部顺序外漏。 */
    fun labels(): List<String> {
        return MirrorboxStep.entries.map { it.label }
    }

    /** 递进一阶：已到酽阶再进返自身，避免出现越界第六阶。 */
    fun nextStep(step: MirrorboxStep): MirrorboxStep {
        return MirrorboxStep.byIndex(step.index + 1) ?: step
    }

    /** 回退一阶：已到素阶再退返自身，避免出现越界负阶。 */
    fun prevStep(step: MirrorboxStep): MirrorboxStep {
        return MirrorboxStep.byIndex(step.index - 1) ?: step
    }

    /** 两阶序号差绝对值：用于浓淡对照与跨阶提示，不比较原始浮点值。 */
    fun levelGap(a: MirrorboxStep, b: MirrorboxStep): Int {
        return abs(a.index - b.index)
    }

    /** 两阶是否相邻：差一阶才算相邻，用于翻页 / 切换提示。 */
    fun adjacent(a: MirrorboxStep, b: MirrorboxStep): Boolean {
        return levelGap(a, b) == 1
    }

    /** 越界值夹回 [0,1]：只做截断不改写原始入参，供调用方先规整再落阶。 */
    fun clampToDomain(value: Double): Double {
        if (!value.isFinite()) {
            return 0.0
        }
        return when {
            value < 0.0 -> 0.0
            value > 1.0 -> 1.0
            else -> value
        }
    }

    /** 取第 index 道分界；越界序号返回 0，不抛。 */
    fun boundaryAt(index: Int): Double {
        return BOUNDARIES.getOrElse(index) { 0.0 }
    }

    /** 分界总数：五阶对应六条刻度（含两端）。 */
    fun boundaryCount(): Int = BOUNDARIES.size

    /** 落阶序号直查：非法输入返 -1，供排序 / 分组时快速判别。 */
    fun stepIndexOf(raw: Double): Int {
        return classify(raw).index
    }

    /** 是否最素阶：底部档，用于"已最淡"提示。 */
    fun isBottom(model: MirrorboxstepModel): Boolean {
        return model.stage == MirrorboxstepStage.Ready && model.step == MirrorboxStep.Su
    }

    /** 是否最酽阶：顶部档，用于"已最浓"提示。 */
    fun isTop(model: MirrorboxstepModel): Boolean {
        return model.stage == MirrorboxstepStage.Ready && model.step == MirrorboxStep.Yan
    }

    /** 中文区间描述：把落阶结果翻成可读短句，供日志与空态页直接展示。 */
    fun describe(model: MirrorboxstepModel): String {
        if (model.stage != MirrorboxstepStage.Ready) {
            return "未落入有效阶次：" + model.message
        }
        return model.step.label + "阶（区间 " + model.lower + " 到 " + model.upper + "）"
    }

    /** 某一阶的区间直查：返 (下界含, 上界不含)，末段酽上界闭，供图例标注。 */
    fun rangeOf(step: MirrorboxStep): Pair<Double, Double> {
        val lower = BOUNDARIES[step.index]
        val upper = BOUNDARIES[step.index + 1]
        return lower to upper
    }

    /** 原始值是否正好压在分界上：不含 0 与 1 两端，只认中间四条临界。 */
    fun isBoundaryValue(raw: Double): Boolean {
        return raw.isFinite() && BOUNDARIES.drop(1).dropLast(1).any { it == raw }
    }

    /** 最素阶：序列起点，供"从头预览"取用。 */
    fun firstStep(): MirrorboxStep = MirrorboxStep.Su

    /** 最酽阶：序列终点，供"拉满预览"取用。 */
    fun lastStep(): MirrorboxStep = MirrorboxStep.Yan

    /** 阶总数：五阶固定，供进度条分段刻度。 */
    fun stepCount(): Int = MirrorboxStep.entries.size

    /** 阶位归一：序号 / (阶数 - 1)，落到 0..1，供滑动条位置回写。 */
    fun normalizedIndex(model: MirrorboxstepModel): Double {
        if (model.stage != MirrorboxstepStage.Ready) {
            return 0.0
        }
        val span = MirrorboxStep.entries.size - 1
        return model.index.toDouble() / span
    }

    /** 两阶序号比较：a 在前返 -1，同位返 0，a 在后返 1，供排序稳定化。 */
    fun compare(a: MirrorboxStep, b: MirrorboxStep): Int {
        return a.index.compareTo(b.index)
    }

    /** 区间中点：供刻度标签落在段内，不压分界刻度。 */
    fun midpoint(step: MirrorboxStep): Double {
        val (lo, hi) = rangeOf(step)
        return (lo + hi) / 2.0
    }

    /** 图例条目：阶名配区间文本，供筛选器 / 图例行一次性渲染。 */
    fun legendEntries(): List<String> {
        return MirrorboxStep.entries.map { step ->
            val (lo, hi) = rangeOf(step)
            step.label + " [" + lo + ", " + hi + ")"
        }
    }

    /** 校验归因：有限性先于区间，NaN / 无穷单独成码，不混进越界档。 */
    private fun validate(raw: Double): MirrorboxstepCode {
        if (!raw.isFinite()) {
            return MirrorboxstepCode.NonFinite
        }
        if (raw < 0.0) {
            return MirrorboxstepCode.OutOfRangeLow
        }
        if (raw > 1.0) {
            return MirrorboxstepCode.OutOfRangeHigh
        }
        return MirrorboxstepCode.Ok
    }

    private fun messageOf(code: MirrorboxstepCode): String {
        return when (code) {
            MirrorboxstepCode.NonFinite -> "浓淡值含 NaN 或无穷"
            MirrorboxstepCode.OutOfRangeLow -> "浓淡值低于下界 0"
            MirrorboxstepCode.OutOfRangeHigh -> "浓淡值高于上界 1"
            MirrorboxstepCode.Ok -> "ok"
        }
    }

    private fun fail(code: MirrorboxstepCode, raw: Double, message: String): MirrorboxstepModel {
        // 失败条目区间归零、阶次占位素，避免把未通过校验的区间当有效值流出。
        return MirrorboxstepModel(
            stage = MirrorboxstepStage.Failed,
            code = code,
            raw = raw,
            step = MirrorboxStep.Su,
            index = -1,
            lower = 0.0,
            upper = 0.0,
            boundaryHit = false,
            message = message
        )
    }

    companion object {
        /** 五条分界切四段内部边界，末段上界 1.0 闭。 */
        val BOUNDARIES = listOf(0.0, 0.2, 0.4, 0.6, 0.8, 1.0)
    }
}
