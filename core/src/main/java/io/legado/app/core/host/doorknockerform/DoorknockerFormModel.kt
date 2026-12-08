package io.legado.app.core.host.doorknockerform

/**
 * 铺首形制（doorknockerform）数据模型。
 * 口径：只做铺首铸造工艺注记，输入兽面径 / 环径 / 环截面径，
 * 推算衔环自重、叩击面宽度与门板额定承重；越界一律返回错误码，Host 层不抛异常。
 */

/** 铺首形制输入：三径均以毫米计，调用方负责把市寸、市尺等旧制先换算成毫米再传入。 */
data class DoorknockerFormInput(
    val faceDia: Double,   // 兽面径：铺首底盘外径，决定锚固面大小与挂重基准
    val ringDia: Double,   // 环径：衔环中径，即环圈中心线所在圆的直径
    val barDia: Double     // 环截面径：环身圆杆直径，决定环重与叩击接触面宽度
)

/**
 * 形制计算结果。status 为错误码；只有 status == FORM_OK 时，各项物理量才可直接采用，
 * 非法入参时重量、宽度、承重一律回退为 0，message 说明越界原因，供台账与界面展示。
 */
data class DoorknockerFormResult(
    val status: Int,
    val weightG: Double,        // 衔环自重，克
    val strikeWidthMm: Double,  // 叩击面宽度，毫米（环与兽面相接接触带的投影宽度）
    val panelLoadKg: Double,    // 门板额定承重，千克
    val margin: Double,         // 安全裕度：额定承重 / 挂重比，小于 1 即超挂
    val beastWeightG: Double,    // 兽面估重，克（挂重的一部分，留档供用料核算）
    val message: String
)

// 错误码集中在此声明，Host 与测试共用同一套口径，避免各处硬编码魔法数。
const val FORM_OK = 0              // 三径合法且几何关系成立
const val FORM_ERR_FACE = 1        // 兽面径越界：不在 [FACE_MIN, FACE_MAX]
const val FORM_ERR_RING = 2        // 环径越界：不在 [RING_MIN, RING_MAX]
const val FORM_ERR_BAR = 3         // 截面径越界：不在 [BAR_MIN, BAR_MAX]
const val FORM_ERR_NAN = 4         // 任一入参为 NaN，无法参与数值运算
const val FORM_ERR_RELATION = 5    // 几何关系不成立：截面径不得大于环径，环径不得宽出兽面过多

// 工艺区间（毫米）：取传统木门铺首常见尺度；超出即判形制不可铸，不做外推。
const val FACE_MIN = 20.0
const val FACE_MAX = 400.0
const val RING_MIN = 30.0
const val RING_MAX = 500.0
const val BAR_MIN = 3.0
const val BAR_MAX = 60.0

// 材料常数：铸铜密度取 8.96 g/cm³（纯铜口径；青铜件密度略低，本注记按纯铜估重留上限）。
const val COPPER_DENSITY = 8.96
// 兽面嵌门厚度占径比：外露浮雕约占径的两成二，余者嵌入门板，估重时按扁圆柱折算。
const val FACE_THICK_RATIO = 0.22
// 叩击接触面折算系数：圆杆与兽面相撞，接触弧投影宽度约为截面径的 0.6，余量为弧面倒角。
const val STRIKE_FACE_RATIO = 0.60
// 锚固经验系数：每毫米兽面径可挂 0.12 千克，取自仿古木门铁件安全挂重口径。
const val ANCHOR_PER_MM = 0.12
// 环径相对兽面径的宽出上限：衔环可略大于兽面，但不得超过一成二，否则环身出盘无依托。
const val RING_OVER_FACE = 1.20
