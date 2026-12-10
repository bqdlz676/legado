package io.legado.app.core.host.crucibleform

/**
 * 熔铸注记错误码：把“参数坏在哪一位”收敛成枚举分档，Host 据此返回错误快照而不是抛异常。
 * 适用条件：仅用于本包内单次配比回执；上层可按码决定提示文案，不解析裸字符串。
 */
enum class FormErrorCode {
    /** 三项入参均在合法区间，派生量正常算出。 */
    OK,

    /** 坩埚容积为非有限值（NaN 或无穷大）：容积无法参与任何乘除，先于负值拦截，避免污染后续派生量。 */
    VOLUME_NAN,

    /** 坩埚容积为负：物理上不存在负容积，按非法输入处理，派生量回退零值。 */
    VOLUME_NEGATIVE,

    /** 风箱风量为非有限值（NaN 或无穷大）：风量是炉温抬升的乘数，进公式会让炉温峰值整条链路失准。 */
    AIRFLOW_NAN,

    /** 风箱风量为负：鼓风不存在反向送风，负风量按非法输入处理。 */
    AIRFLOW_NEGATIVE,

    /** 砧面尺寸为非有限值（NaN 或无穷大）：砧面面积是变形量反比项，非有限值会让变形量无法定值。 */
    ANVIL_NAN,

    /** 砧面尺寸为负：砧面面积不能为负，负面积按非法输入处理。 */
    ANVIL_NEGATIVE
}

/**
 * 炉温温区分档：只按峰值温度归类，供上层选择锻打时机。
 * 为什么分三档：刚达熔点时金属流动性差，可锻温区适合整型，高温温区适合锻合，三档对应不同工序。
 */
enum class FormTempBand(val label: String) {
    /** [熔点, 1120)：刚达熔点，液面刚稳，只适合浇铸不适合重击。 */
    AT_MELT("刚达熔点"),

    /** [1120, 1250)：可锻温区，金属塑性适中，整型与定型主要落在此档。 */
    WARM("可锻温区"),

    /** [1250, 封顶]：高温温区，塑性高但氧化快，适合短时间锻合。 */
    HOT("高温温区")
}

/**
 * 熔铸配比输入三件套。
 * 为什么用 Double 承载：容积、风量、砧面都是连续物理量，整数精度不足以表达小炉试铸。
 * 适用条件：调用方负责给出非负有限值；NaN 与负值由 Host 显式识别并回退。
 */
data class FormInput(
    /** 坩埚容积，单位升；合法区间 [0, +∞)。 */
    val volumeLiters: Double,

    /** 风箱风量，单位立方米每小时；合法区间 [0, +∞)。 */
    val airflow: Double,

    /** 砧面面积，单位平方分米；合法区间 [0, +∞)。 */
    val anvilArea: Double
)

/**
 * 单次熔铸注记回执。
 * 不可变 data class：计算完成后字段不再改动，上层只读；错误路径下派生量一律回退 0.0，永不为 null。
 */
data class FormResult(
    /** 估得熔铜量，单位千克；错误路径为 0.0。 */
    val copperMassKg: Double,

    /** 估得炉温峰值，单位摄氏度；错误路径为 0.0。 */
    val peakTempC: Double,

    /** 单位锤击变形量，无量纲比值；错误路径为 0.0。 */
    val deformationPerBlow: Double,

    /** 本次实际采用的装填率，便于上层复核配比口径。 */
    val fillRate: Double,

    /** 错误码：OK 表示合法，其余分档对应具体坏参。 */
    val errorCode: FormErrorCode,

    /** 中文提示：说明本次回退原因或正常结论，纯文本不上抛异常。 */
    val message: String
)

/**
 * 经验常数快照：把配方系数从计算内核里拆出来，便于调参与单测逐值比对。
 * 为什么成组存放：容积装填率、铜密度、熔点、风量温升系数、温度封顶、基准变形量、砧面参考面积
 * 七个数同属一套熔铸口径，分散成顶层常量会让口径漂移难以追踪。
 */
data class FormConstants(
    /** 装填率：坩埚不能灌满，需留液面上浮与排气空间，取 0.72 的经验装填上限。 */
    val fillRate: Double,

    /** 铜密度，单位千克每升；纯铜密度约 8.96 g/cm³，折合 8.96 kg/L。 */
    val copperDensityKgPerL: Double,

    /** 铜熔点，单位摄氏度；炉温低于此值时铜液尚未成形，派生量只作参考。 */
    val meltingPointC: Double,

    /** 风量温升系数：每单位风量抬升的炉温度数，线性段内适用。 */
    val airflowPerDegree: Double,

    /** 炉温封顶：超过此值说明鼓风已达上限，不再线性外推，避免高温段失真。 */
    val tempCapC: Double,

    /** 基准锤击变形量：砧面取参考面积、炉温恰在熔点时的单位变形比值。 */
    val baseDeformation: Double,

    /** 砧面参考面积，单位平方分米；变形量按实际砧面与此参考面的反比折算。 */
    val anvilRefArea: Double
) {
    companion object {
        /** 默认口径：经验值成组给出，调用方不传常数时沿用这一套。 */
        val DEFAULT: FormConstants = FormConstants(
            fillRate = 0.72,
            copperDensityKgPerL = 8.96,
            meltingPointC = 1083.0,
            airflowPerDegree = 0.45,
            tempCapC = 1350.0,
            baseDeformation = 0.020,
            anvilRefArea = 6.0
        )
    }
}
