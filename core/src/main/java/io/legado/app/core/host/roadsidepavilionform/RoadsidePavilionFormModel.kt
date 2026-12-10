package io.legado.app.core.host.roadsidepavilionform

/**
 * 路亭形制注记模型：只记录亭身三个实测尺寸与由它们推出的待客、遮雨、通风三项注记。
 * 适用条件：本模型不绘图、不落库，仅作为 host 计算与 stats 汇总之间的纯数据载体。
 */
data class RoadsidePavilionFormModel(
    // 面阔（米）：亭正面开间方向实测宽度，越界时保留原值便于回溯，不静默改写
    val width: Double,
    // 进深（米）：亭前后方向实测深度，与面阔共同决定遮雨投影
    val depth: Double,
    // 檐口高（米）：檐口下皮到散水的竖向净高，决定立面敞开比例
    val eaveHeight: Double,
    // 可待客人数：按人均占地折算后向下取整，非法输入记 0
    val guests: Int,
    // 遮雨面积（平方米）：面阔乘进深的水平投影，非法输入记 0.0
    val rainArea: Double,
    // 通风比：四面敞开立面面积与亭面面积之比，非法输入记 0.0
    val ventilationRatio: Double,
    // 错误码：0 有效；1 面阔越界；2 进深越界；3 檐高越界；4 含 NaN 或无穷值
    val errorCode: Int,
    // 人读注记：说明本模型为何有效或为何越界，便于在图鉴侧直接展示
    val message: String
) {

    /** 是否为有效形制：错误码为 0 才参与排序与汇总。 */
    fun isValid(): Boolean = errorCode == ERROR_OK

    companion object {
        // 有效：三项尺寸均落在工程允许区间内
        const val ERROR_OK: Int = 0
        // 面阔越界：非正或超过面阔上限，亭面无法闭合
        const val ERROR_WIDTH: Int = 1
        // 进深越界：非正或超过进深上限，投影面不成立
        const val ERROR_DEPTH: Int = 2
        // 檐高越界：非正或超过檐高上限，人可通行的净空不成立
        const val ERROR_HEIGHT: Int = 3
        // 数值无效：出现 NaN 或正负无穷，无法参与四则运算
        const val ERROR_NUMERIC: Int = 4

        // 面阔工程上限（米）：路亭单开间少见超过此值，超出按越界处理而非强行折算
        const val MAX_WIDTH: Double = 50.0
        // 进深工程上限（米）：随面阔同向封顶，防止狭长廊道被误记为亭
        const val MAX_DEPTH: Double = 50.0
        // 檐高工程上限（米）：普通路亭檐高不过此值，超过视为记录错误
        const val MAX_HEIGHT: Double = 20.0
        // 人均占地（平方米/人）：路旁暂歇按宽松坐姿估，不取厅堂密排口径
        const val AREA_PER_GUEST: Double = 2.5

        /** 构造一个错误占位模型：越界时也返回确定对象，调用方判 errorCode 即可，不抛异常。 */
        fun invalid(
            width: Double,
            depth: Double,
            eaveHeight: Double,
            errorCode: Int,
            message: String
        ): RoadsidePavilionFormModel = RoadsidePavilionFormModel(
            width = width,
            depth = depth,
            eaveHeight = eaveHeight,
            guests = 0,
            rainArea = 0.0,
            ventilationRatio = 0.0,
            errorCode = errorCode,
            message = message
        )
    }
}
