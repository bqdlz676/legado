package io.legado.app.core.host.reedmouthblank

/**
 * 六种兜底状态加正常态。
 * 为什么状态枚举化：兜底分支必须逐支可清点，台账要能按状态计数，
 * 用字符串会出现同义不同名的漏统。
 */
enum class ReedmouthBlankStatus(val code: Int, val label: String, val recovered: Boolean) {
    EMPTY(1, "空笛管", false),
    ZERO_BORE(2, "零内径", false),
    NEGATIVE_WALL(3, "负壁厚", true),
    ALL_NAN(4, "参数全 NaN", false),
    OVERSIZE(5, "极巨超上限", true),
    UNDERSIZE(6, "极微低于下限", true),
    OK(0, "正常", true)
}

/**
 * 处置等级：退回重量 / 复测补量 / 夹取可修 / 无需处置。
 * 与 recovered 分工：recovered 表示数据能否被安全落表，repairLevel 表示下一步工序动作。
 */
enum class ReedmouthRepairLevel(val label: String) {
    REJECT_BLANK("退回重量"),
    RECHECK("复测补量"),
    REPAIR("夹取后可修"),
    NONE("无需处置")
}

/**
 * 笛管参数输入：管长 / 内径 / 壁厚，单位毫米。
 * 六个工厂方法对应六类兜底工况，测试与台账直接按工厂取用，
 * 不必在各处手写一组容易抄错的边界数值。
 */
data class ReedmouthBlankInput(
    val lengthMm: Double,
    val innerDiameterMm: Double,
    val wallThicknessMm: Double
) {

    companion object {
        // 允许区间与形制包同口径：超此区间即走兜底夹取。
        const val LENGTH_MIN = 200.0
        const val LENGTH_MAX = 1200.0
        const val BORE_MIN = 6.0
        const val BORE_MAX = 30.0
        const val WALL_MIN = 1.0
        const val WALL_MAX = 8.0

        /** 空笛管：三参数全为零，尚未量出尺寸。 */
        fun empty(): ReedmouthBlankInput = ReedmouthBlankInput(0.0, 0.0, 0.0)

        /** 零内径：管壁空腔尚未打通。 */
        fun zeroBore(): ReedmouthBlankInput = ReedmouthBlankInput(600.0, 0.0, 4.0)

        /** 负壁厚：量测符号反向，工艺上不可能为负。 */
        fun negativeWall(): ReedmouthBlankInput = ReedmouthBlankInput(600.0, 18.0, -2.0)

        /** 参数全 NaN：量测数据缺失，三值均不可比。 */
        fun allNaN(): ReedmouthBlankInput = ReedmouthBlankInput(Double.NaN, Double.NaN, Double.NaN)

        /** 极巨：任一参数远超上限，疑似录入了厘米或英寸口径。 */
        fun oversize(): ReedmouthBlankInput = ReedmouthBlankInput(99999.0, 100.0, 50.0)

        /** 极微：任一参数低于下限，疑似小数点错位。 */
        fun undersize(): ReedmouthBlankInput = ReedmouthBlankInput(0.01, 0.01, 0.01)
    }
}

/**
 * 兜底结果：状态 + 清洗夹取后的安全参数 + 容积注记 + 处置等级。
 * 所有字段都有确定值，禁止 null；宿主链路拿到结果即可落表。
 * issueFields 记录是哪几个参数触发兜底，便于复测时定位问题字段。
 */
data class ReedmouthBlankResult(
    val status: ReedmouthBlankStatus,
    val repairLevel: ReedmouthRepairLevel,
    val lengthMm: Double,
    val boreMm: Double,
    val wallMm: Double,
    val cavityVolumeMm3: Double,
    val recovered: Boolean,
    val issueFields: List<String>,
    val note: String
)
