package io.legado.app.core.host.jadepolishform

/**
 * 玉作—琢磨阶—成器量：坯料形制模型。
 * 为什么单独建模：形制测算需要把坯料三维尺寸、莫氏硬度、目标器形一并带入 Host，
 * 入参与结果各自成数据类，便于 Stats 汇总与测试逐字段断言。
 * 适用条件：仅在 core 纯 JVM 层使用，不引入任何平台类型。
 */

/** 错误码常量：越界一律返回带码确定对象，不抛异常；码值分段便于验收层定位。 */
object JadepolishformError {
    const val OK = 0                 // 测算成功，无兜底
    const val DIM_NON_POSITIVE = 101 // 尺寸为零：坯料无体积，成器率无定义
    const val HARDNESS_RANGE = 102   // 硬度超出莫氏 1–10 合法刻度
    const val SHAPE_UNKNOWN = 103    // 目标器形不在保留系数表内
    const val INPUT_NAN = 104        // 任一数值入参为 NaN，禁止参与后续运算
    const val DIM_NEGATIVE = 105     // 尺寸为负：几何上不成立
}

/**
 * 坯料形制入参。
 * 长/宽/厚单位毫米；硬度按莫氏刻度；器形用编码查表，不在表内由 Host 报错。
 */
data class JadepolishformInput(
    val lengthMm: Double,
    val widthMm: Double,
    val thicknessMm: Double,
    val hardnessMohs: Double,
    val shapeCode: String
)

/**
 * 形制测算结果。
 * 所有字段类型非空；失败时以错误码加零值兜底，结果对象本身绝不返回 null。
 */
data class JadepolishformResult(
    val ok: Boolean,
    val errorCode: Int,
    val message: String,
    val initialVolumeMm3: Double,
    val finalVolumeMm3: Double,
    val removableVolumeMm3: Double,
    val workHours: Double,
    val yieldRate: Double
)

/** 体积分级：按坯料体积区间分小料/中料/大料，辅助下料与工时预估。 */
enum class VolumeGrade(val label: String, val upperMm3: Double) {
    // 小料：体积不超过 5000 mm³，多为佩饰碎料
    SMALL("小料", 5000.0),

    // 中料：5000–50000 mm³，常见挂牌把件
    MEDIUM("中料", 50000.0),

    // 大料：超过 50000 mm³，可出摆件或多件取材
    LARGE("大料", Double.MAX_VALUE);

    companion object {
        /** 按体积落级；非正体积归入小料档并由 Host 另行报错，这里只做分级。 */
        fun of(volumeMm3: Double): VolumeGrade = when {
            volumeMm3 <= SMALL.upperMm3 -> SMALL
            volumeMm3 <= MEDIUM.upperMm3 -> MEDIUM
            else -> LARGE
        }
    }
}

/** 硬度档位：按莫氏区间分软/中/硬，档位只作描述，不参与速率折减公式。 */
enum class HardnessBand(val label: String, val min: Double, val max: Double) {
    // 偏软：1.0–3.5，琢磨省力但易留痕
    SOFT("偏软", 1.0, 3.5),

    // 中等：3.5–6.5，常见和田玉、岫玉区间
    MEDIUM("中等", 3.5, 6.5),

    // 偏硬：6.5–10.0，翡翠一类硬料，去料慢
    HARD("偏硬", 6.5, 10.0);

    companion object {
        /** 按硬度落档；边界 3.5 归中等、6.5 归偏硬，与区间左闭右开一致。 */
        fun of(hardness: Double): HardnessBand = when {
            hardness < SOFT.max -> SOFT
            hardness < MEDIUM.max -> MEDIUM
            else -> HARD
        }
    }
}

/** 单条校验问题：code 对应错误码，detail 供上层逐条展示，不抛异常。 */
data class JadepolishformIssue(val code: Int, val detail: String)
