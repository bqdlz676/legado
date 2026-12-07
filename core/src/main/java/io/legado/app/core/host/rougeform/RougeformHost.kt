package io.legado.app.core.host.rougeform

import kotlin.math.PI
import kotlin.math.isFinite

/**
 * 妆器形制推算宿主：纯函数，入参全部透传，不读系统钟、不做 IO、不持可变全局。
 * 为什么按圆柱折算：圆盒是妆器最常见形制；折算口径写死在本类，避免不同调用方
 * 各算各的 π 系数，导致单格容积对不上。
 */
class RougeformHost {

    /**
     * 推算主入口。
     * 校验顺序写死：有限性 → 径 → 高 → 格数 → 填入量 → 溢出。
     * 先拦 NaN / 无穷，是因为后续正性比较一旦吃到 NaN 会全部失配，必须最先隔离；
     * 顺序固定后，归因码能直接指出第一个不合法的维度，便于上层逐项修正。
     */
    fun dispatch(diameter: Double, height: Double, cells: Int, filledVolume: Double): RougeformModel {
        if (!isFiniteSet(diameter, height, filledVolume)) {
            return fail(RougeformCode.NonFiniteInput, diameter, height, cells, filledVolume, "输入含 NaN 或无穷")
        }
        if (diameter <= 0.0) {
            return fail(RougeformCode.InvalidDiameter, diameter, height, cells, filledVolume, "直径必须为正")
        }
        if (height <= 0.0) {
            return fail(RougeformCode.InvalidHeight, diameter, height, cells, filledVolume, "高度必须为正")
        }
        if (cells <= 0) {
            return fail(RougeformCode.InvalidCells, diameter, height, cells, filledVolume, "格数必须为正整数")
        }
        if (filledVolume < 0.0) {
            return fail(RougeformCode.InvalidFill, diameter, height, cells, filledVolume, "填入体积不能为负")
        }

        val radius = diameter / 2.0
        val total = PI * radius * radius * height
        val cell = total / cells
        val ratio = filledVolume / total
        val perimeter = PI * diameter
        val aspect = height / diameter
        val shape = RougeShape.of(aspect)
        val residual = total - filledVolume

        if (filledVolume > total) {
            // 溢出也算可归因结果：几何量照算，填充率封顶到 1，另给溢出码提醒上层减量；
            // 不把 ratio 放成 >1 的脏值，是为了让下游绘制 / 断言都能按 0..1 信任。
            return RougeformModel(
                stage = RougeformStage.Failed,
                code = RougeformCode.FillOverflow,
                diameter = diameter,
                height = height,
                cells = cells,
                filledVolume = filledVolume,
                totalVolume = total,
                cellVolume = cell,
                fillRatio = 1.0,
                perimeter = perimeter,
                aspect = aspect,
                shape = shape,
                residual = 0.0,
                message = "填入体积超过总容积"
            )
        }

        return RougeformModel(
            stage = RougeformStage.Ready,
            code = RougeformCode.Ok,
            diameter = diameter,
            height = height,
            cells = cells,
            filledVolume = filledVolume,
            totalVolume = total,
            cellVolume = cell,
            fillRatio = ratio,
            perimeter = perimeter,
            aspect = aspect,
            shape = shape,
            residual = residual,
            message = "ok"
        )
    }

    /** 单格容积对外复算：与 dispatch 同公式，供测试与上层直查，不另起一套口径。 */
    fun cellVolumeOf(diameter: Double, height: Double, cells: Int): Double {
        if (!isFiniteSet(diameter, height) || diameter <= 0.0 || height <= 0.0 || cells <= 0) {
            return 0.0
        }
        val radius = diameter / 2.0
        return PI * radius * radius * height / cells
    }

    /** 总容积对外复算：与 dispatch 同公式；非法维度返回 0，不抛。 */
    fun totalVolumeOf(diameter: Double, height: Double): Double {
        if (!isFiniteSet(diameter, height) || diameter <= 0.0 || height <= 0.0) {
            return 0.0
        }
        val radius = diameter / 2.0
        return PI * radius * radius * height
    }

    /** 器口周长：πd，供边框 / 内衬用料估算；非法径返回 0。 */
    fun perimeterOf(diameter: Double): Double {
        if (!diameter.isFinite() || diameter <= 0.0) {
            return 0.0
        }
        return PI * diameter
    }

    /** 横截面积：π(d/2)²，供分层叠放时核对单层占位；非法径返回 0。 */
    fun crossAreaOf(diameter: Double): Double {
        if (!diameter.isFinite() || diameter <= 0.0) {
            return 0.0
        }
        val radius = diameter / 2.0
        return PI * radius * radius
    }

    /** 高径比：h/d，负值或零径返回 0，不把无穷比流出。 */
    fun aspectOf(diameter: Double, height: Double): Double {
        if (!isFiniteSet(diameter, height) || diameter <= 0.0 || height <= 0.0) {
            return 0.0
        }
        return height / diameter
    }

    /** 余隙容积：总容积减填入量；失败条目已归零，直接返 0。 */
    fun residualOf(model: RougeformModel): Double {
        return if (model.stage == RougeformStage.Ready) model.residual else 0.0
    }

    /** 每格均填：填入量 / 格数；格数非法或失败条目返回 0。 */
    fun perCellFillOf(model: RougeformModel): Double {
        if (model.stage != RougeformStage.Ready || model.cells <= 0) {
            return 0.0
        }
        return model.filledVolume / model.cells
    }

    /** 健康判定：只有 Ready 且码为 Ok 才算可采用；
     *  溢出虽算出几何量，但仍属 Failed，避免上层把超载妆器当成正常形制入库。 */
    fun isHealthy(model: RougeformModel): Boolean {
        return model.stage == RougeformStage.Ready && model.code == RougeformCode.Ok
    }

    /** 中文归因描述：把阶段与错误码翻成可读短句，供日志与空态页直接展示。 */
    fun describe(model: RougeformModel): String {
        val base = when (model.stage) {
            RougeformStage.Empty -> "尚未录入妆器尺寸"
            RougeformStage.Ready -> "形制推算成立"
            RougeformStage.Failed -> "形制推算未通过：" + model.message
        }
        return base + "（" + model.shape.label + "，格数 " + model.cells + "）"
    }

    /** 批量复算填充率列表：逐条透传给 dispatch，不在本层做跨条合并。 */
    fun fillRatios(models: List<RougeformModel>): List<Double> {
        return models.map { it.fillRatio }
    }

    /** 批量余隙列表：只收 Ready 条，失败条目的兜底 0 不混入。 */
    fun residuals(models: List<RougeformModel>): List<Double> {
        return models.map { residualOf(it) }
    }

    private fun fail(
        code: RougeformCode,
        diameter: Double,
        height: Double,
        cells: Int,
        filledVolume: Double,
        message: String
    ): RougeformModel {
        // 失败条目的容积字段一律归零，避免把未通过校验的几何量误当有效值流出。
        return RougeformModel(
            stage = RougeformStage.Failed,
            code = code,
            diameter = diameter,
            height = height,
            cells = cells,
            filledVolume = filledVolume,
            totalVolume = 0.0,
            cellVolume = 0.0,
            fillRatio = 0.0,
            perimeter = 0.0,
            aspect = 0.0,
            shape = RougeShape.Square,
            residual = 0.0,
            message = message
        )
    }

    private fun isFiniteSet(vararg values: Double): Boolean {
        return values.all { it.isFinite() }
    }
}
