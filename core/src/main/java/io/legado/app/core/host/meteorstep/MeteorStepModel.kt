package io.legado.app.core.host.meteorstep

/**
 * 亮度阶位。
 * 为什么边界写进阶位对象：落阶判定后需要向界面回报该阶的数值区间，
 * 调用方不用再反推边界；lowerBound 为含下界，upperBound 为不含上界（末阶除外）。
 */
data class MeteorStepLevel(
    val id: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double
)

/**
 * 阶边界剖面。
 * 为什么边界与标签分离：边界是纯数值切分，标签是展示文案，调整文案不动数值口径；
 * 五阶对应四条边界，构造时由 Host 做排序与去重保护。
 */
data class MeteorStepProfile(
    val boundaries: List<Double>,
    val labels: List<String>
) {
    /** 阶数由标签数决定，固定五阶；边界数恒为阶数减一。 */
    fun levelCount(): Int = labels.size

    /** 边界条数自检：正常剖面应为阶数减一，供测试与兜底分支核对。 */
    fun boundaryCount(): Int = boundaries.size
}

/** 宿主对外状态：可落阶的进 Classified，非有限值进 Unknown，绝不返回 null。 */
sealed class MeteorStepState {
    data class Classified(val level: MeteorStepLevel, val brightness: Double) : MeteorStepState()
    data object Unknown : MeteorStepState()
}

/** 宿主动作：只承载待判亮度值，不含平台依赖。 */
sealed class MeteorStepAction {
    data class Classify(val brightness: Double) : MeteorStepAction()
}

/** 错误码：非有限值统一记 -1，与五阶 id 0–4 区分开。 */
object MeteorStepErrors {
    const val NON_FINITE = -1
}

/**
 * 阶位数值带。
 * width 为上下界之差，用于判断各阶疏密：带宽过小说明该阶在标度上被挤压，展示时需要留意。
 */
data class MeteorStepBand(
    val levelId: Int,
    val lowerBound: Double,
    val upperBound: Double,
    val width: Double
)

/**
 * 剖面自检报告。
 * valid 为边界是否齐套；issues 逐条写死问题原因，供兜底分支与测试回查，不只给一个布尔。
 */
data class MeteorStepProfileReport(
    val valid: Boolean,
    val levelCount: Int,
    val issueCount: Int,
    val issues: List<String>
)
