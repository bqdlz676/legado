package io.legado.app.core.host.camphorboxform

/**
 * 樟木箱—箱体形制数据模型。
 * 口径：长/宽/高/板厚统一用工分为单位；模型只承载原始数值与计算结果，
 * 不做越界校验，校验归 Host，汇总归 Stats，三层互不越界。
 */

/** 六面方位枚举：下料单逐面对应，避免用中文字符串散落各处做判等。 */
enum class CamphorBoxFace(val label: String) {
    TOP("盖板"),
    BOTTOM("底板"),
    FRONT("前板"),
    BACK("后板"),
    LEFT("左板"),
    RIGHT("右板");

    companion object {
        /** 按序号取面；越序返回盖板，避免下标越界抛异常。 */
        fun at(index: Int): CamphorBoxFace = entries.getOrElse(index) { TOP }
    }
}

/** 形制输入：箱长、箱宽、箱高、板厚。NaN 与负值由 Host 在计算前拦截。 */
data class CamphorBoxFormInput(
    val length: Double,
    val width: Double,
    val height: Double,
    val thickness: Double
) {
    /** 原始四值是否全部有限（非 NaN、非无穷）；供 Host 第一道口筛使用。 */
    fun allFinite(): Boolean =
        length.isFinite() && width.isFinite() && height.isFinite() && thickness.isFinite()
}

/** 单块面板的下料记法：面名 + 外形尺寸 + 净面积；六面各记一条，便于下料单逐面核对。 */
data class CamphorBoxPanel(
    val label: String,
    val length: Double,
    val width: Double,
    val area: Double
)

/**
 * 形制结果。
 * 越界时 ok=false、errorCode 非零，面积与容积字段一律置 0.0，避免下游拿到半对半错的数。
 */
data class CamphorBoxFormResult(
    val ok: Boolean,
    val errorCode: Int,
    val message: String,
    val topArea: Double,
    val bottomArea: Double,
    val frontArea: Double,
    val backArea: Double,
    val leftArea: Double,
    val rightArea: Double,
    val totalPanelArea: Double,
    val innerLength: Double,
    val innerWidth: Double,
    val innerHeight: Double,
    val innerVolume: Double,
    val boardVolume: Double,
    val wasteRatio: Double
) {
    companion object {
        /** 错误码 0：形制合法，全部面积容积可用。 */
        const val OK = 0
        /** 错误码 1：箱长非正、低于下限或超上限。 */
        const val ERR_LENGTH = 1
        /** 错误码 2：箱宽非正、低于下限或超上限。 */
        const val ERR_WIDTH = 2
        /** 错误码 3：箱高非正、低于下限或超上限。 */
        const val ERR_HEIGHT = 3
        /** 错误码 4：板厚非正、低于下限或超上限。 */
        const val ERR_THICKNESS = 4
        /** 错误码 5：板厚过半，内净尺寸无法为正。 */
        const val ERR_TOO_THICK = 5
        /** 错误码 6：入参含 NaN 或无穷大，无法参与几何计算。 */
        const val ERR_NON_FINITE = 6

        /** 越界结果统一构造：数值字段清零，只留判定信息。 */
        fun invalid(code: Int, message: String): CamphorBoxFormResult =
            CamphorBoxFormResult(
                ok = false,
                errorCode = code,
                message = message,
                topArea = 0.0,
                bottomArea = 0.0,
                frontArea = 0.0,
                backArea = 0.0,
                leftArea = 0.0,
                rightArea = 0.0,
                totalPanelArea = 0.0,
                innerLength = 0.0,
                innerWidth = 0.0,
                innerHeight = 0.0,
                innerVolume = 0.0,
                boardVolume = 0.0,
                wasteRatio = 0.0
            )
    }
}

/** 形制汇总口径：一批箱子的平均容积、最大面材、累计材积与错误码分布。 */
data class CamphorBoxFormSummary(
    val sampleCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgInnerVolume: Double,
    val maxPanelArea: Double,
    val totalBoardVolume: Double,
    val errorCodeCounts: Map<Int, Int>
)
