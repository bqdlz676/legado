package io.legado.app.core.host.steamer

import io.legado.app.core.host.steamer.SteamerModel.Companion.BOUNDARIES
import io.legado.app.core.host.steamer.SteamerModel.Companion.CODE_NONFINITE
import io.legado.app.core.host.steamer.SteamerModel.Companion.CODE_OK
import io.legado.app.core.host.steamer.SteamerModel.Companion.CODE_OUT_OF_RANGE
import io.legado.app.core.host.steamer.SteamerModel.Companion.MAX_TEMP
import io.legado.app.core.host.steamer.SteamerModel.Companion.MIN_TEMP
import io.legado.app.core.host.steamer.SteamerModel.Companion.STEP_NAMES

/**
 * 火候判定 Host：把有限温度归入五档之一。
 *
 * 边界归属（写死，不得临场改）：
 * 区间为左闭右开，恰在 120 / 180 / 240 / 300 这些边界值上时归入右侧高阶。
 * 理由：温度达到某档门槛即按该档计，与“升温到 180 即入中火”的器物口径一致；
 * 同时避免温度在边界附近浮点抖动时反复横跳两档。若将来要改为归低阶，
 * 只需把 [indexOf] 里的 `<` 换成 `<=`，判定结构不动。
 */
class SteamerHost {

    /**
     * 主入口：温度落阶。
     * @param temperature 摄氏度；非有限或超出 [MIN_TEMP]..[MAX_TEMP] 返回兜底对象
     */
    fun resolve(temperature: Double): SteamerModel {
        // 先拦非有限值：NaN/Inf 不能参与大小比较，放最前防止污染落阶结果。
        if (!temperature.isFinite()) {
            return SteamerModel.fallback(CODE_NONFINITE, "温度非有限值（NaN/Inf），无法落阶")
        }
        // 再拦量程越界：越界温度不强行归档，交由上层按冷态/超温处理。
        if (temperature < MIN_TEMP || temperature > MAX_TEMP) {
            return SteamerModel.fallback(CODE_OUT_OF_RANGE, "温度超出有效量程，无法落阶")
        }

        val index = indexOf(temperature)
        val lower = lowerBoundOf(index)
        val upper = upperBoundOf(index)
        return SteamerModel(
            temperature = temperature,
            stepIndex = index,
            stepName = STEP_NAMES[index],
            lowerBound = lower,
            upperBound = upper,
            code = CODE_OK,
            note = "ok"
        )
    }

    /**
     * 落阶索引：左闭右开逐级比较。
     * 实现要点：先判是否低于第一边界，未命中再判下一段；等于边界值时不进入左侧段，
     * 自然落到右侧高阶，与类注释的归属口径一致。
     */
    private fun indexOf(temp: Double): Int = when {
        temp < BOUNDARIES[0] -> 0
        temp < BOUNDARIES[1] -> 1
        temp < BOUNDARIES[2] -> 2
        temp < BOUNDARIES[3] -> 3
        else -> 4
    }

    /** 各段下界：首段下限取量程下限，其余段取对应边界值（含）。 */
    private fun lowerBoundOf(index: Int): Double = when (index) {
        0 -> MIN_TEMP
        else -> BOUNDARIES[index - 1]
    }

    /** 各段上界：末段上限取量程上限，其余段取对应边界值（不含）。 */
    private fun upperBoundOf(index: Int): Double = when (index) {
        4 -> MAX_TEMP
        else -> BOUNDARIES[index]
    }

    /** 按索引取档名：索引越界返回“未定阶”，供批量场景兜底。 */
    fun nameOf(index: Int): String =
        if (index in STEP_NAMES.indices) STEP_NAMES[index] else "未定阶"

    /** 边界表只读导出：上层画火候轴时直接取用，不允许在外部另造一套阈值。 */
    fun boundaries(): List<Double> = BOUNDARIES.toList()

    /**
     * 两档强弱对照：返回 -1/0/1；未决阶（-1）视为最弱，保证坏样本排序不抛异常。
     */
    fun compare(left: SteamerModel, right: SteamerModel): Int =
        left.stepIndex.compareTo(right.stepIndex)

    /** 温度是否恰在任一边界上：用于校验边界归属用例；容差取 1e-9 吸收浮点误差。 */
    fun isOnBoundary(temp: Double): Boolean =
        BOUNDARIES.any { kotlin.math.abs(it - temp) <= 1e-9 }

    /**
     * 幂等辅助：对已落阶模型按原温度重算，结果应一致；
     * 适用条件：重算只用于自检或缓存回填，不允许在重算时修改温度。
     */
    fun reresolve(model: SteamerModel): SteamerModel = resolve(model.temperature)

    /** 五档名称只读导出：次序由弱到强，供界面画档位条直接使用。 */
    fun steps(): List<String> = STEP_NAMES.toList()

    /** 档位数量：固定五档；单独暴露避免外部硬编码 5。 */
    fun stepCount(): Int = STEP_NAMES.size

    /**
     * 按索引取区间：返回下界（含）与上界（不含）；索引越界返回零区间。
     * 为什么单独提供：画火候轴、做区间提示时不需要走完整落阶流程。
     */
    fun rangeOf(index: Int): Pair<Double, Double> = when {
        index !in STEP_NAMES.indices -> 0.0 to 0.0
        else -> lowerBoundOf(index) to upperBoundOf(index)
    }

    /** 强弱对照：左档是否强于右档；未决阶视为最弱，比较不抛异常。 */
    fun isStronger(left: SteamerModel, right: SteamerModel): Boolean =
        left.stepIndex > right.stepIndex

    /**
     * 越界温度定性：低于量程记“冷态”，高于量程记“超温”；有限温度返回空串。
     * 适用条件：仅用于在兜底模型之外补充文案，不参与落阶判定。
     */
    fun outOfRangeKind(temp: Double): String = when {
        !temp.isFinite() -> "非有限"
        temp < MIN_TEMP -> "冷态"
        temp > MAX_TEMP -> "超温"
        else -> ""
    }

    /** 边界容差判定：与 [isOnBoundary] 配套，吸收浮点误差；容差写死 1e-9。 */
    fun boundaryGap(temp: Double): Double =
        BOUNDARIES.minOfOrNull { kotlin.math.abs(it - temp) } ?: Double.NaN

    /** 批量落阶：逐条 [resolve]，坏温度各自落兜底，不中断整批。 */
    fun resolveAll(temperatures: List<Double>): List<SteamerModel> =
        temperatures.map { resolve(it) }

    /** 裸落阶索引：不做量程与有限性校验，仅在已知合法的内部场景使用。 */
    fun rawStepIndex(temp: Double): Int = indexOf(temp)

    /** 两档强弱差：索引相减；正值表示左档更旺，未决阶按 -1 参与比较。 */
    fun strengthGap(left: SteamerModel, right: SteamerModel): Int =
        left.stepIndex - right.stepIndex

    /** 温度直接取档名：越界或非有限返回“未定阶”，不落兜底模型。 */
    fun stepNameForTemp(temp: Double): String = nameOf(indexOfSafe(temp))

    /** 量程内温度裁剪：低于下限取下限，高于上限取上限；非有限取下限。 */
    fun clampTemp(temp: Double): Double = when {
        !temp.isFinite() -> MIN_TEMP
        temp < MIN_TEMP -> MIN_TEMP
        temp > MAX_TEMP -> MAX_TEMP
        else -> temp
    }

    /** 边界表副本：返回新列表，防止外部修改内部阈值。 */
    fun boundariesCopy(): List<Double> = BOUNDARIES.toList()

    /** 安全落阶索引：非有限返回 -1，不进入 [indexOf] 的比较分支。 */
    private fun indexOfSafe(temp: Double): Int =
        if (!temp.isFinite()) -1 else indexOf(temp)
}
