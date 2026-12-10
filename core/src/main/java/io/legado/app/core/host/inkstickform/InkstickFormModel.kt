package io.legado.app.core.host.inkstickform

/**
 * 墨锭形制数据模型：只承载长、宽、厚三个几何量，不在模型内做工艺计算。
 *
 * 适用条件：本模型服务于制墨工序注记，三个尺寸单位统一为厘米（cm）；
 * 口径只覆盖墨锭本身的形制，不混入砚台研磨、墨斗划线、雕版印刷、抄纸成纸
 * 四个相邻工序的量纲，避免跨工序串档。
 *
 * 为什么把校验拆成 [isFinite] 与 [inBounds] 两步：
 * NaN、无穷大与越界是两类不同的故障，调用方需要分别给出错误码；
 * 模型只负责回答“是否有限”“是否在区间内”，判定与折损留给 Host 层。
 */
data class InkstickFormModel(
    /** 锭长（cm）：墨锭纵向尺寸，合法取值为有限正数且落在工艺区间内 */
    val length: Double,
    /** 锭宽（cm）：墨锭横向尺寸，合法取值为有限正数且落在工艺区间内 */
    val width: Double,
    /** 锭厚（cm）：墨锭垂直方向尺寸，合法取值为有限正数且落在工艺区间内 */
    val thickness: Double
) {

    /** 三个尺寸是否均为有限数。 */
    fun isFinite(): Boolean =
        length.isFinite() && width.isFinite() && thickness.isFinite()

    /** 三个单边尺寸是否全部落在工艺允许区间内。 */
    fun inBounds(): Boolean =
        length >= MIN_DIM && width >= MIN_DIM && thickness >= MIN_DIM &&
            length <= MAX_DIM && width <= MAX_DIM && thickness <= MAX_DIM

    /** 有限尺寸的个数：用于定位是哪一边出了问题，0 表示三边皆脏 */
    fun finiteSideCount(): Int = listOf(length, width, thickness).count { it.isFinite() }

    /**
     * 取指定边的数值。
     * 为什么按边取值：Host 报错时需要点名是长、宽还是厚越界，
     * 用枚举取边避免在判断里反复写三份字段名。
     */
    fun sideValue(side: DimSide): Double = when (side) {
        DimSide.LENGTH -> length
        DimSide.WIDTH -> width
        DimSide.THICKNESS -> thickness
    }

    /** 有限的边清单：NaN 与无穷大的边不参与区间比较，先在此剔除 */
    fun finiteSides(): List<DimSide> =
        DimSide.values().filter { sideValue(it).isFinite() }

    /** 低于下限的边清单：仅对有限边比较，脏值边由有限性分支单独处理 */
    fun belowMinSides(): List<DimSide> = finiteSides().filter {
        sideValue(it) < MIN_DIM
    }

    /** 超过上限的边清单：与 [belowMinSides] 对称，供错误定位逐边列出 */
    fun aboveMaxSides(): List<DimSide> = finiteSides().filter {
        sideValue(it) > MAX_DIM
    }

    companion object {
        /** 最小单边尺寸（cm）：低于此值视为碎料或残锭，不按整锭计体积 */
        const val MIN_DIM = 0.1

        /** 最大单边尺寸（cm）：超过此值视为录入串档（把料块尺寸填成了锭体），退回校核 */
        const val MAX_DIM = 30.0
    }
}

/**
 * 形制三边枚举：用于错误定位与逐边校验。
 * 顺序固定为长、宽、厚，统计遍历按此顺序输出。
 */
enum class DimSide(
    /** 边的中文名，用于注记文案 */
    val label: String
) {
    /** 锭长 */
    LENGTH("锭长"),

    /** 锭宽 */
    WIDTH("锭宽"),

    /** 锭厚 */
    THICKNESS("锭厚")
}

/**
 * 形制核算错误码：越界与非法入参各占一位。
 * 为什么用枚举码而不是抛异常：工序注记需要把坏数据留档并继续跑批，
 * 调用方按码分支处理，流程不中断；每个码对应一类可回溯的录入问题。
 */
enum class FormErrorCode {
    /** 锭长缺失、非有限数或越界，细分由 reason 文案说明 */
    INVALID_LENGTH,

    /** 锭宽缺失、非有限数或越界，细分由 reason 文案说明 */
    INVALID_WIDTH,

    /** 锭厚缺失、非有限数或越界，细分由 reason 文案说明 */
    INVALID_THICKNESS,

    /** 任一单边尺寸低于工艺下限，按碎料兜底，不参与整锭统计 */
    BELOW_MIN,

    /** 任一单边尺寸超过工艺上限，按录入串档退回校核 */
    ABOVE_MAX,

    /** 尺寸为 NaN 或无穷大，无法参与几何运算 */
    NOT_FINITE
}

/**
 * 形制核算成功结果：体积、底面积、锭重、烟料用量、出墨量、可磨次数。
 * 字段全部使用 Double/Int 值类型，杜绝 null 透传到上层排版引擎。
 */
data class FormSuccess(
    /** 单锭体积（cm³）：长 × 宽 × 厚 */
    val volumeCm3: Double,
    /** 锭体底面积（cm²）：长 × 宽，用于比对墨模型腔 */
    val baseAreaCm2: Double,
    /** 单锭估算重量（g）：体积 × 表观密度 */
    val stickWeightGram: Double,
    /** 单锭烟料用量（g）：按锭重与烟料占比折算 */
    val sootMassGram: Double,
    /** 单锭磨墨出墨量（ml）：按锭重与单位出墨率折算的中等浓度墨汁容量 */
    val inkYieldMl: Double,
    /** 一锭可磨次数：按每次研墨耗墨量折算的整数参考次数 */
    val grindRounds: Int
)

/**
 * 形制核算封装结果：成功带数值，失败带错误码与中文说明。
 * 为什么用 sealed class 而不是可空返回类型：上层可以穷举分支，
 * 且编译期就能保证不会把 null 传进渲染与统计链路。
 */
sealed class FormResult {

    /** 核算成功，携带 [FormSuccess] 数值结果 */
    data class Ok(val data: FormSuccess) : FormResult()

    /** 核算失败，携带错误码 [code] 与可回溯的中文原因 [reason] */
    data class Fail(val code: FormErrorCode, val reason: String) : FormResult()
}
