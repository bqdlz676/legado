package io.legado.app.core.host.jamblowblank

// 六种兜底模块：空风箱 / 零转速 / 负扇叶直径 / 参数全 NaN / 极巨 / 极微，六类输入各返回确定对象；
// 禁止 null、禁止抛异常，越界参数在本包内修复到安全口径，只做扇车工艺注记。

// 兜底归类：NORMAL 为正常输入；其余六类各对应一种需要兜底的工况
enum class BlankKind(val label: String) {
    NORMAL("正常"),
    EMPTY_FAN("空风箱"),
    ZERO_SPEED("零转速"),
    NEGATIVE_DIAMETER("负扇叶直径"),
    ALL_NAN("参数全 NaN"),
    EXTREME_HUGE("极巨"),
    EXTREME_TINY("极微"),
}

// 单参数修复出处：KEPT 为原样保留；DEFAULT_* 为回默认口径；CLAMP_MAX 为夹到上限；RAISE_MIN 为抬到下限
enum class FieldReason(val label: String) {
    KEPT("原样保留"),
    DEFAULT_DIAMETER("回默认直径"),
    DEFAULT_SPEED("回默认转速"),
    DEFAULT_AREA("回默认截面"),
    CLAMP_MAX("夹到上限"),
    RAISE_MIN("抬到下限"),
}

// 兜底错误码：OK 为原样可用；FALLBACK 为触发过修复，数值已回退到安全口径
enum class BlankError(val label: String) {
    OK("原样可用"),
    FALLBACK("已兜底修复"),
}

// 兜底输入：三件形制参数原样收下，宿主先归类再修复，不在构造期判错
data class BlankFanSpec(
    val diameterM: Double,
    val speedRpm: Double,
    val ductAreaM2: Double,
)

// 单参数修复条目：fieldLabel 为参数名；original 原值；repaired 修复值；reason 为修复出处
data class RepairEntry(
    val fieldLabel: String,
    val original: Double,
    val repaired: Double,
    val reason: FieldReason,
)

// 兜底报告：original 保留入参原值；repaired 为修复后安全值；entries 逐参数留修复档；
// fallbackUsed 记是否动过修复；note 留一句中文处置说明。报告所有字段恒有值，不出 null
data class BlankReport(
    val kind: BlankKind,
    val originalDiameter: Double,
    val originalSpeed: Double,
    val originalArea: Double,
    val repairedDiameter: Double,
    val repairedSpeed: Double,
    val repairedArea: Double,
    val entries: List<RepairEntry>,
    val fallbackUsed: Boolean,
    val error: BlankError,
    val note: String,
) {
    val valid: Boolean get() = error == BlankError.OK
}

// 宿主动作：Inspect 提交一次兜底处置；Reset 清空累计计数
sealed class JamblowblankAction {
    data class Inspect(val spec: BlankFanSpec) : JamblowblankAction()
    data object Reset : JamblowblankAction()
}
