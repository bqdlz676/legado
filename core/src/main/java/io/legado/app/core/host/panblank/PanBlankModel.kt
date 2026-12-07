// W1071 戥子制秤工艺注记 · 六种兜底包
// 口径：空杆/零皮/负杆/全 NaN/极巨/极微六类输入各回确定对象；禁 null、禁抛异常。
package io.legado.app.core.host.panblank

// 六类兜底场景键：与宿主 normalize 分支一一对应，台账按键回溯。
object PanBlankCase {
    const val EMPTY_ROD = "empty_rod"   // 空戥杆：杆长缺注，给默认杆长
    const val ZERO_TARE = "zero_tare"   // 零皮重：皮重为零，正常入注
    const val NEG_ROD = "neg_rod"       // 负杆长：越下界，钳到下限
    const val ALL_NAN = "all_nan"       // 参数全 NaN：脏值清零归一
    const val HUGE = "huge"             // 极巨：超上限，钳到上限
    const val TINY = "tiny"             // 极微：低于下限，钳到下限

    // 六类场景全集：resolveAll 按此表逐类出注。
    val ALL: List<String> = listOf(EMPTY_ROD, ZERO_TARE, NEG_ROD, ALL_NAN, HUGE, TINY)
}

// 兜底量程：与形制包同口径，杆长 5–300 寸，称量 0–1000 两；
// 适用条件：钳位只在本包内做安全归一，不代表原始入参合法。
const val PAN_MIN_ROD = 5.0
const val PAN_MAX_ROD = 300.0
const val PAN_MAX_LOAD = 1000.0
const val PAN_DEFAULT_ROD = 30.0
const val PAN_DEFAULT_LOAD = 100.0

// 兜底归一方式：默认补值 / 钳低 / 钳高 / 置零；便于统计哪类修正最多。
object PanFallback {
    const val DEFAULT = "default"
    const val CLAMP_LOW = "clamp_low"
    const val CLAMP_HIGH = "clamp_high"
    const val ZERO = "zero"
}

// 兜底模型：原始值原样留痕，安全值归一后落定；全程有限、无 null。
data class PanBlankModel(
    val caseKey: String,          // 场景键，见 PanBlankCase
    val rawRod: Double,           // 原始杆长
    val rawTare: Double,         // 原始皮重
    val rawLoad: Double,          // 原始最大称量
    val safeRod: Double,          // 归一后杆长，有限
    val safeTare: Double,         // 归一后皮重，有限非负
    val safeLoad: Double,         // 归一后称量，有限为正
    val fallbackKind: String,    // 归一方式，见 PanFallback
    val finite: Boolean,          // 归一后是否全部有限（恒为 true）
    val note: String             // 兜底说明：原值怎么归的、适用条件
)

// 场景描述条目：键、中文名、脏值类型、归一规则；
// 为什么留描述表：空态界面与台账要按场景名解释，不能只露英文键。
data class PanScenario(
    val key: String,        // 场景键
    val title: String,       // 中文名
    val dirtyKind: String,   // 脏值类型：缺注 / 零值 / 越界 / 脏值 / 极值
    val rule: String         // 归一规则说明
)

// 逐字段归一条目：字段名、原值、安全值、处置方式；
// 适用条件：用于复核归一是否动错字段，原始值与安全值并列留痕。
data class PanFieldNote(
    val field: String,      // 字段名：杆长/皮重/称量
    val raw: Double,        // 原始值
    val safe: Double,       // 归一值
    val action: String      // 处置：补默认 / 钳低 / 钳高 / 置零 / 保留
)
