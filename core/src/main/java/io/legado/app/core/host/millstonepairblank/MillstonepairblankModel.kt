package io.legado.app.core.host.millstonepairblank

/**
 * 六种兜底模型：空水轮、零轮径、负水头、全 NaN、极巨、极微各返回确定对象。
 * 口径：不返回 null、不抛异常；安全计算值一律记 0，原始入参原样留存供注记复核。
 */

/** 常规模型上下界，与形制包同口径；越界分极巨（超上限）与极微（低于下限）两档。 */
internal object BlankBound {
    const val DIAMETER_MIN = 0.5
    const val DIAMETER_MAX = 10.0
    const val HEAD_MIN = 0.1
    const val HEAD_MAX = 30.0
    const val FLOW_MIN = 0.001
    const val FLOW_MAX = 5.0
}

/** 阈值注记表：把上下界拼成带单位的文字，供空态页展示常规模型范围。 */
internal object BlankThresholdNote {
    fun diameterRange(): String = "${BlankBound.DIAMETER_MIN}–${BlankBound.DIAMETER_MAX} m"
    fun headRange(): String = "${BlankBound.HEAD_MIN}–${BlankBound.HEAD_MAX} m"
    fun flowRange(): String = "${BlankBound.FLOW_MIN}–${BlankBound.FLOW_MAX} m³/s"
}

/** 入参包装：批量分发时用，避免裸三元组丢字段语义。 */
data class BlankRequest(val diameterM: Double, val headM: Double, val flowM3s: Double)

/** 兜底类别：六档之外另留 Nominal 表示入参本就正常，便于分发收口不留空。 */
enum class BlankKind(val label: String) {
    EmptyWheel("空水轮"),
    ZeroDiameter("零轮径"),
    NegativeHead("负水头"),
    AllNaN("参数全 NaN"),
    Overflow("极巨超上限"),
    Underflow("极微低于下限"),
    Nominal("参数正常")
}

/**
 * 兜底结果：类别、原始三项入参、安全转速 / 功率 / 日磨面（全 0）、注记。
 * 字段只读；安全值为 0 是约定，不是推算结果，避免上层把兜底值当真出力。
 */
data class BlankOutcome(
    val kind: BlankKind,
    val diameterM: Double,
    val headM: Double,
    val flowM3s: Double,
    val safeRpm: Double,
    val safePowerWatts: Double,
    val safeDailyFlourKg: Double,
    val note: String
)

/** 结果密封类：兜底一定 Handled；不存在失败分支，因为异常本身就是被禁的出路。 */
sealed class BlankResult {
    data class Handled(val outcome: BlankOutcome) : BlankResult()
}

/** 宿主对外状态：Ready 已出兜底对象；Empty 尚无输入；Failed 保留给未预见的内部矛盾。 */
sealed class BlankState {
    object Idle : BlankState()
    data class Ready(val outcome: BlankOutcome) : BlankState()
    data class Empty(val note: String) : BlankState()
    data class Failed(val reason: String) : BlankState()
}

/** 宿主动作：Resolve 触发一次兜底分发；Reset 回空态。 */
sealed class BlankAction {
    data class Resolve(val diameterM: Double, val headM: Double, val flowM3s: Double) : BlankAction()
    object Reset : BlankAction()
}

/** 由三元入参起请求：调用方少写字段名，字段口径与分发入口一致。 */
fun requestOf(diameterM: Double, headM: Double, flowM3s: Double): BlankRequest =
    BlankRequest(diameterM, headM, flowM3s)

/** 类别是否兜底：Nominal 为正常，其余六档为坏输入回退；与宿主判定同口径。 */
fun isFallbackKind(kind: BlankKind): Boolean = kind != BlankKind.Nominal

/** 正常样例请求：空态演示用基准条目，避免展示页各自造数、口径漂移。 */
fun nominalRequest(): BlankRequest = BlankRequest(2.0, 3.0, 0.5)
