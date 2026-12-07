package io.legado.app.core.host.windfanform

// 风箱形制模块：只做扇车工艺注记（扇叶直径、转速、风道截面 → 风量、风速、扬谷能力），
// 不接仓场、砻谷、农事其余模块；所有数值口径在本包内闭合，越界只给错误码，不抛异常。

// 错误码：OK 为入参可算；其余码各对应一类越界，宿主按码回退到默认报告，不把异常抛给上层
enum class FormError(val label: String) {
    OK("入参可算"),
    NON_FINITE("含非有限值"),
    DIAMETER_OUT_OF_RANGE("扇叶直径越界"),
    SPEED_OUT_OF_RANGE("转速越界"),
    AREA_OUT_OF_RANGE("风道截面越界"),
}

// 风力档位：按出口风速分四档，仅作工艺注记；档位边界与扬谷分阶模块各自写死，互不引用
enum class FormGrade(val label: String) {
    BREEZE("微风"),
    GENTLE("和顺"),
    STRONG("劲吹"),
    GALE("狂风"),
}

// 形制输入：diameterM 扇叶直径（米）；speedRpm 主轴转速（转/分）；ductAreaM2 风道出口截面（平方米）
// 三个值都允许由上层直接传入，宿主先校验再计算，不在构造期抛异常
data class FanSpec(
    val diameterM: Double,
    val speedRpm: Double,
    val ductAreaM2: Double,
)

// 形制报告：tipSpeed 叶尖线速度（米/秒）；windSpeed 风道出口风速（米/秒）；
// airflowM3s 风量（立方米/秒）；liftCapacityKgS 扬谷能力（千克/秒，工艺估算口径）；
// circumferenceM 叶轮周长（米）；grade 为风速落档。非法入参时数值字段回退为 0.0，报告恒有值
data class FanReport(
    val diameterM: Double,
    val speedRpm: Double,
    val ductAreaM2: Double,
    val tipSpeed: Double,
    val windSpeed: Double,
    val airflowM3s: Double,
    val liftCapacityKgS: Double,
    val circumferenceM: Double,
    val grade: FormGrade,
    val error: FormError,
) {
    // valid 只认 OK 码：统计件与上层注记都以此为准，避免把越界报告当成有效产能
    val valid: Boolean get() = error == FormError.OK
}

// 逐次校验明细：把三个入参各自的越界原因留下，便于注记回溯是哪一项不合形制
data class FieldCheck(
    val diameter: FormError,
    val speed: FormError,
    val area: FormError,
)

// 宿主动作：Inspect 提交一次形制测算；Reset 清空累计计数回到空态
sealed class WindfanformAction {
    data class Inspect(val spec: FanSpec) : WindfanformAction()
    data object Reset : WindfanformAction()
}
