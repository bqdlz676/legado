package io.legado.app.core.host.ferryblank

// 退化型线六类：空型线 / 单点 / 零吃水 / 全 NaN / 极巨 / 极微，外加正常对照档。
// 为什么单列退化枚举：注记层要按退化类型决定兜底画法（空型线留占位、失稳型线标灰），
// 而不是拿到一个笼统的失败布尔值就放弃绘制。
enum class BlankKind(val label: String) {
    EMPTY_HULL("空型线"),
    SINGLE_POINT("单点"),
    ZERO_DRAFT("零吃水"),
    ALL_NAN("全 NaN"),
    HUGE("极巨"),
    TINY("极微"),
    NORMAL("正常")
}

// 退化检测输入：length/beam/draft 为型线三要素，samples 为型线采样点序列。
// samples 单列是因为空序列与单点是采样层退化，和尺寸层退化要分开归因。
data class FerryBlankInput(
    val length: Double,
    val beam: Double,
    val draft: Double,
    val samples: List<Double> = emptyList()
)

// 兜底报告：kind 为退化类型，isValid 标记是否为可用型线；
// fallback 指标一律给有限确定值，NaN 与无穷在进入报告前钳成 0，下游不踩空。
data class FerryBlankReport(
    val kind: BlankKind,
    val isValid: Boolean,
    val fallbackAspect: Double,
    val fallbackBlock: Double,
    val reason: String
)

// 修复优先级：P1 先修数据源，P2 补采即可复算，P3 观察待复核。
// 为什么分三级：调度层按优先级排队补数据，避免把脏值故障和采样不足混在一起处理。
enum class RepairPriority(val label: String) {
    P1_SOURCE("修数据源"),
    P2_RESAMPLE("补采复算"),
    P3_OBSERVE("观察复核")
}

// 兜底指标束：长宽比、方形系数、稳性指数、量级标记打包返回，
// 注记层一次取齐，不必对同一退化输入重复做钳制计算。
data class FallbackBundle(
    val aspect: Double,
    val block: Double,
    val stability: Double,
    val magnitude: String
)
