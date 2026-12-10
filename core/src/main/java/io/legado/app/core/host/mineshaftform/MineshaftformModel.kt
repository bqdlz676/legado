package io.legado.app.core.host.mineshaftform

/**
 * 形制问题码常量：Host 校验与 Stats 统计共用，避免各处手抄数字。
 * 为什么单列对象：错误码是注记表落库的稳定口径，集中定义后改码只动这一处。
 */
object FormIssues {
    const val OK: Int = 0 // 估算有效，无问题
    const val BAD_DIAMETER: Int = 1001 // 硐径小于等于零，断面不成立
    const val BAD_DEPTH: Int = 1002 // 硐深小于等于零，巷道不成立
    const val BAD_DENSITY: Int = 1003 // 支护密度非正，按无支护兜底
    const val NON_FINITE: Int = 1004 // 入参含 NaN 或无穷值

    /** 问题码反查说明：查不到返回"未知问题码"，不抛异常 */
    fun labelOf(code: Int): String = when (code) {
        OK -> "有效"
        BAD_DIAMETER -> "硐径非法"
        BAD_DEPTH -> "硐深非法"
        BAD_DENSITY -> "支护密度越界"
        NON_FINITE -> "含非有限值"
        else -> "未知问题码"
    }
}

/**
 * 矿硐形制输入：硐径、硐深、支护密度。
 * 适用条件：本模块只做矿冶史注记式的形制估算，数值口径为示意性工程算法，不对应真实采矿安全设计。
 * 为什么用裸 Double：史志注记来源常为残缺记述，类型上不强制包装可空，合法性由 Host 统一校验。
 */
data class FormInput(
    val diameter: Double, // 硐径：圆形断面直径，单位米；小于等于 0 或非有限值视为非法
    val depth: Double, // 硐深：沿巷道走向的掘进深度，单位米；小于等于 0 视为非法
    val supportDensity: Double // 支护密度：每米巷道布置的棚架数量；小于等于 0 按无支护兜底处理
)

/**
 * 矿硐形制输出：断面面积、通风量、可采矿石体积，外加错误码与人读说明。
 * 设计取舍：越界时不抛异常，数值字段给中性兜底值，错误码非 0 即表示本结果不可用于注记。
 */
data class FormResult(
    val area: Double, // 断面面积：平方米，按圆形断面 π·(d/2)² 估算
    val ventilation: Double, // 通风量：立方米每秒，断面面积乘设计风速
    val oreVolume: Double, // 可采矿石体积：立方米，扣除支护占用后的净体积
    val errorCode: Int, // 0 成功；1001 硐径非法；1002 硐深非法；1003 支护密度越界；1004 含 NaN 或无穷
    val message: String // 人读说明，供史志注记与后续排查使用
) {
    /** 是否为有效估算：0 有效；1003 支护密度缺失按无支护兜底，属软提示仍可用于注记；其余错误码不可用。 */
    val isOk: Boolean
        get() = errorCode == FormIssues.OK || errorCode == FormIssues.BAD_DENSITY
}

/**
 * 断面附属性几何口径：周长、侧壁面积、估算棚架架数与坑木体积。
 * 为什么单列：面积与体积是注记主口径，周长、壁面、坑木是佐证口径，分开承载避免主结果字段膨胀。
 */
data class FormGeometry(
    val perimeter: Double, // 断面周长：米，圆形断面 π·d
    val wallArea: Double, // 侧壁面积：平方米，周长乘硐深
    val supportCount: Int, // 估算棚架架数：密度乘硐深后取整
    val timberVolume: Double // 坑木体积：立方米，架数乘单架坑木定额
)

/**
 * 两条矿硐形制的对照口径：面积比、体积比与较优一方标识。
 * 适用条件：只对两条有效结果做对照；无效条目的比值兜底为零，比较标识为空串。
 */
data class FormComparison(
    val leftArea: Double, // 左条断面面积，平方米
    val rightArea: Double, // 右条断面面积，平方米
    val areaRatio: Double, // 面积比：左条除右条；右条面积为零时兜底为零
    val leftVolume: Double, // 左条可采体积，立方米
    val rightVolume: Double, // 右条可采体积，立方米
    val volumeRatio: Double, // 体积比：左条除右条；右条体积为零时兜底为零
    val largerId: String, // 体量较优一方标识：left、right 或空串
    val note: String // 对照结论说明
)

/**
 * 形制聚合统计输入的中间口径：把一条有效结果累加进总账，Stats 只认有效条目。
 */
internal data class FormAccumulator(
    var count: Int = 0, // 已累加条目数，含无效条目以便对照
    var okCount: Int = 0, // 有效条目数，数值合计只累加这一部分
    var errorCount: Int = 0, // 无效条目数，用于评估注记来源的残缺程度
    var totalArea: Double = 0.0, // 有效断面面积合计，平方米
    var totalVentilation: Double = 0.0, // 有效通风量合计，立方米每秒
    var totalVolume: Double = 0.0, // 有效可采体积合计，立方米
    var maxArea: Double = 0.0, // 单条最大断面面积，平方米
    var maxVolume: Double = 0.0 // 单条最大可采体积，立方米
)
