package io.legado.app.core.host.rougeform

/**
 * 妆器形制包（rougeform）：只做几何容积推算，纯计算、不持状态、不碰 IO。
 * 口径：妆器按正圆柱折算（圆粉盒 / 镜匣是最常见形制），输入径 d、高 h、格数 n。
 * 方盒或异形器由调用方先折算等效径，本包不承担外形拟合。
 */

/** 处理三态：Empty 尚未喂入数据；Ready 推算成立；Failed 归因到具体错误码。 */
enum class RougeformStage {
    Empty,
    Ready,
    Failed
}

/** 归因错误码：越界一律返回码而不是抛异常，便于上层按码分支兜底、不崩。 */
enum class RougeformCode {
    Ok,
    NonFiniteInput,
    InvalidDiameter,
    InvalidHeight,
    InvalidCells,
    InvalidFill,
    FillOverflow
}

/** 器形归类：按高径比 h/d 分扁匣 / 正匣 / 高匣，阈值写死便于展示层统一分型。 */
enum class RougeShape(val label: String) {
    Flat("扁匣"),
    Square("正匣"),
    Tall("高匣");

    companion object {
        /** 高径比低于 0.5 为扁匣，0.5 到 1.5 为正匣，超过 1.5 为高匣。 */
        fun of(aspect: Double): RougeShape {
            return when {
                aspect < 0.5 -> Flat
                aspect <= 1.5 -> Square
                else -> Tall
            }
        }
    }
}

/**
 * 一次形制推算的不可变结果。
 * @param totalVolume 总容积，按圆柱 V = π(d/2)²h 折算，立方单位随径高单位走
 * @param cellVolume 单格容积 = 总容积 / 格数，格数为正时才与总容积同口径
 * @param fillRatio 填充率 = 填入体积 / 总容积，健康结果落在 0..1 之间
 * @param perimeter 器口周长 = πd，供边框 / 内衬用料估算
 * @param aspect 高径比 = h/d，配合器形归类使用
 * @param residual 余隙容积 = 总容积 - 填入体积，健康时非负
 */
data class RougeformModel(
    val stage: RougeformStage,
    val code: RougeformCode,
    val diameter: Double,
    val height: Double,
    val cells: Int,
    val filledVolume: Double,
    val totalVolume: Double,
    val cellVolume: Double,
    val fillRatio: Double,
    val perimeter: Double,
    val aspect: Double,
    val shape: RougeShape,
    val residual: Double,
    val message: String
) {
    companion object {
        /** 空态占位：字段全零 / 默认，供上层在无数据时直接持有，避免出现 null。 */
        val Empty = RougeformModel(
            stage = RougeformStage.Empty,
            code = RougeformCode.Ok,
            diameter = 0.0,
            height = 0.0,
            cells = 0,
            filledVolume = 0.0,
            totalVolume = 0.0,
            cellVolume = 0.0,
            fillRatio = 0.0,
            perimeter = 0.0,
            aspect = 0.0,
            shape = RougeShape.Square,
            residual = 0.0,
            message = "empty"
        )
    }
}
