package io.legado.app.core.host.huskpeelstep

/**
 * 碾米分阶模型：把一批粮的水分、脱壳率、糠残留、白度、均匀度五项指标落到五道工序之一，
 * 并按白度折算糙米精度四档。本包只做碾米工艺注记判定，不接入农事与仓场既有包。
 */

// 晒谷边界（水分 %）：水分高于此值回晒；恰等于边界视为已晒干，不再回阶。
internal const val MOISTURE_BOUND: Double = 14.5

// 砻谷边界（脱壳率 %）：低于此值回砻；恰等于边界视为砻完。
internal const val HULLING_BOUND: Double = 80.0

// 筛糠边界（糠残留 %）：高于此值回筛；恰等于边界视为筛净。
internal const val BRAN_BOUND: Double = 6.0

// 碾白边界（白度 %）：低于此值回碾；恰等于边界视为碾白完成。
internal const val WHITENESS_BOUND: Double = 85.0

// 均匀度放行边界（%）：整碎粒占比达标才允许进入分级，低于此值在分级前再挑一次。
internal const val UNIFORMITY_BOUND: Double = 70.0

// 精度档位边界（白度 %）：10 入糙米档、40 入碾白档、75 入精米档；边界一律归高阶。
internal const val TIER_BROWN_LOW: Double = 10.0
internal const val TIER_WHITE_LOW: Double = 40.0
internal const val TIER_POLISHED_LOW: Double = 75.0

// 各指标合法区间：水分 0–30，其余比率 0–100；越界即判非法，不做静默裁剪。
internal const val RATE_MIN: Double = 0.0
internal const val RATE_MAX: Double = 100.0
internal const val MOISTURE_MIN: Double = 0.0
internal const val MOISTURE_MAX: Double = 30.0

/** 五道碾米工序，按流水顺序排列，order 越小越早。 */
enum class HuskpeelStage(val order: Int, val label: String) {
    SUNDRYING(0, "晒谷"),
    HULLING(1, "砻谷"),
    BRAN_SIEVING(2, "筛糠"),
    WHITENING(3, "碾白"),
    GRADING(4, "分级")
}

/** 糙米精度四档；lowBound 为该档下界，下界值本身归入本档（边界归高阶）。 */
enum class HuskpeelTier(val order: Int, val label: String, val lowBound: Double) {
    TIER_UNHULLED(0, "未脱壳", 0.0),
    TIER_BROWN(1, "糙米", TIER_BROWN_LOW),
    TIER_WHITE(2, "碾白", TIER_WHITE_LOW),
    TIER_POLISHED(3, "精米", TIER_POLISHED_LOW)
}

/** 分阶入参：五项指标均取百分数；NaN 与越界由宿主判错误码。 */
data class HuskpeelStepSpec(
    val moisturePct: Double,
    val hullingRate: Double,
    val branResiduePct: Double,
    val whitenessPct: Double,
    val uniformityPct: Double
)

/** 错误码：先拦 NaN，再按指标逐项给码，便于上层定位是哪一道工序的输入异常。 */
enum class HuskpeelStepErr(val code: Int, val label: String) {
    OK(0, "正常"),
    ERR_NAN(1, "参数含非数值"),
    ERR_MOISTURE(2, "水分越界"),
    ERR_HULLING(3, "脱壳率越界"),
    ERR_BRAN(4, "糠残留越界"),
    ERR_WHITENESS(5, "白度越界"),
    ERR_UNIFORMITY(6, "均匀度越界")
}

/** 五道闸门通过情况：每项指标是否达到本道放行标准，供逐道复盘卡点。 */
data class HuskpeelGateReport(
    val moistureOk: Boolean,
    val hullingOk: Boolean,
    val branOk: Boolean,
    val whiteningOk: Boolean,
    val uniformityOk: Boolean
)

/** 分阶结果：工序与档位同时给出，boundaryHit 标记白度恰好压在档位边界上。 */
data class HuskpeelStepOutcome(
    val errCode: Int,
    val errLabel: String,
    val stage: HuskpeelStage,
    val tier: HuskpeelTier,
    val stageOrder: Int,
    val tierOrder: Int,
    val boundaryHit: Boolean,
    val gatesPassed: Int,
    val nextStageLabel: String
)

/** 宿主状态四态：Ready 正常落阶；Degraded 压在边界上；Empty 尚无入参；Failed 非法入参。 */
sealed interface HuskpeelStepState {
    data class Ready(val outcome: HuskpeelStepOutcome) : HuskpeelStepState
    data class Degraded(val outcome: HuskpeelStepOutcome) : HuskpeelStepState
    data object Empty : HuskpeelStepState
    data class Failed(val errCode: Int, val errLabel: String) : HuskpeelStepState
}

/** 宿主动作：判定一批粮落在哪一阶，或复位累计。预留，尚未接线：当前 Host 直接调 resolve()/reset()，未走本动作密封面。 */
sealed interface HuskpeelStepHostAction {
    data class Resolve(val spec: HuskpeelStepSpec) : HuskpeelStepHostAction
    data object Reset : HuskpeelStepHostAction
}
