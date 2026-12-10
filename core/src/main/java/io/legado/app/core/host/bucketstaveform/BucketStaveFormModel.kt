package io.legado.app.core.host.bucketstaveform

/**
 * 桶身形制入参。
 * 为什么用纯 Double 字段而不在构造期校验：形制判定要把“非法形态”交给 Host 统一落错误码，
 * 若构造函数直接抛异常，兜底链路就会被打断；因此这里只承载原始数值，合法性由上层裁决。
 * 适用条件：口径、底径、桶高均以厘米为单位；盛水容量在 Host 内换算为升。
 */
data class BucketFormInput(
    val topDiameter: Double,
    val bottomDiameter: Double,
    val height: Double,
)

/**
 * 桶身形制产出。
 * 为什么错误码与数值字段并列：越界时不能抛异常，调用方拿到的仍是一个确定对象，
 * 数值字段回退为安全默认值，message 说明落码原因，避免下游再判 null。
 */
data class BucketFormResult(
    val staveCount: Int,
    val topArcLength: Double,
    val bottomArcLength: Double,
    val capacityLiter: Double,
    val errorCode: Int,
    val message: String,
)

/**
 * 形制常量集中登记。
 * 为什么单独成对象：板宽、径高上下限都属于“桶型工艺口径”，后续换木种或换桶型时
 * 只改这一处，Host 与 Stats 不散落魔法数。
 */
object BucketFormLimits {
    /** 允许的最大口径/底径（厘米）：超出即视为非人工箍制的巨型桶，落超上限码。 */
    const val MAX_DIAMETER_CM = 300.0

    /** 允许的最小口径/底径（厘米）：低于此值木板无法拼合，落低于下限码。 */
    const val MIN_DIAMETER_CM = 1.0

    /** 允许的最大桶高（厘米）：高过此值桶身稳定性不足，工艺上不接。 */
    const val MAX_HEIGHT_CM = 300.0

    /** 允许的最小桶高（厘米）：矮于此值不成桶形。 */
    const val MIN_HEIGHT_CM = 1.0

    /** 单板上口最大料宽（厘米）：超过此宽需加板条数，保证弧面可拼。 */
    const val MAX_STAVE_WIDTH_CM = 18.0

    /** 板条数下限：三块板才能围成闭合桶身，再少必然开口。 */
    const val MIN_STAVE_COUNT = 3

    /** 圆周率取双精度近似值，容量与弧长共用，避免各处精度不一。 */
    const val PI = 3.141592653589793

    /** 立方厘米换算升的系数：1 升 = 1000 立方厘米。 */
    const val CM3_PER_LITER = 1000.0
}

/** 形制错误码表，集中定义便于测试逐条对照，也避免 Host 内出现裸数字。 */
object BucketFormCode {
    /** 计算成功。 */
    const val OK = 0

    /** 顶口径非有限值（NaN 或无穷）。 */
    const val ERR_TOP_NOT_FINITE = 101

    /** 底径非有限值（NaN 或无穷）。 */
    const val ERR_BOTTOM_NOT_FINITE = 102

    /** 桶高非有限值（NaN 或无穷）。 */
    const val ERR_HEIGHT_NOT_FINITE = 103

    /** 任一项超出工艺上限。 */
    const val ERR_OVER_LIMIT = 104

    /** 任一项低于工艺下限。 */
    const val ERR_UNDER_LIMIT = 105

    /** 顶口径小于底径，违背木桶上略宽下略稳的常规形制。 */
    const val ERR_INVERTED_TAPER = 106
}
