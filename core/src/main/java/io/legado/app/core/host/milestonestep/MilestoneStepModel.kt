package io.legado.app.core.host.milestonestep

/**
 * 驿铺阶次：按里程间距把两亭之间的里距归入五档，只做道路设施注记，不推算具体铺名。
 * 五阶依次为十里、二十里、三十里、四十里、五十里，上界含、下界不含。
 */
enum class MilestoneStepTier(
    // 档名：沿用古驿铺十里一铺的习惯叫法，直接用于图鉴注记
    val label: String,
    // 本阶上界（里）：间距落在 (上一阶上界, 本阶上界] 即归本阶
    val upperLi: Double,
    // 阶序号：1 至 5，便于排序与统计直引，不依赖枚举下标
    val index: Int
) {
    TEN("十里", 10.0, 1),
    TWENTY("二十里", 20.0, 2),
    THIRTY("三十里", 30.0, 3),
    FORTY("四十里", 40.0, 4),
    FIFTY("五十里", 50.0, 5)
}

/**
 * 单条里程阶次注记：距离原值保留，阶次与超长标注随测算结果落定。
 * 适用条件：距离为 Double；非法距离记错误码，tier 为空，不抛异常。
 */
data class MilestoneStepModel(
    // 实测间距（里）：越界与非数值也保留原值，便于回溯量记过程
    val distanceLi: Double,
    // 归属阶次：非法输入为空，调用方判 errorCode 后再取 tier
    val tier: MilestoneStepTier?,
    // 阶序号：非法输入记 0，有效输入与 tier.index 一致
    val tierIndex: Int,
    // 超长标注：间距超过五十里上界时为 true，阶次仍归五十里档
    val overExtended: Boolean,
    // 错误码：0 有效；1 距离非正；2 含 NaN 或无穷
    val errorCode: Int,
    // 人读注记：说明落阶原因或越界原因
    val message: String
) {

    /** 是否有效：错误码为 0 且阶次非空才参与汇总。 */
    fun isValid(): Boolean = errorCode == ERROR_OK && tier != null

    companion object {
        // 有效：距离为正且落在五阶可归属范围
        const val ERROR_OK: Int = 0
        // 距离非正：零里或负里说明两亭位置记录有误，不能落阶
        const val ERROR_NON_POSITIVE: Int = 1
        // 数值无效：NaN 或无穷无法比较大小
        const val ERROR_NUMERIC: Int = 2

        // 五阶上界表：与枚举一一对应，供边界表导出与测试直引
        val BOUNDARIES: List<Double> = listOf(10.0, 20.0, 30.0, 40.0, 50.0)

        /** 错误占位模型：非法距离也返回确定对象，tier 置空、序号记 0。 */
        fun invalid(distanceLi: Double, errorCode: Int, message: String): MilestoneStepModel =
            MilestoneStepModel(
                distanceLi = distanceLi,
                tier = null,
                tierIndex = 0,
                overExtended = false,
                errorCode = errorCode,
                message = message
            )
    }
}
