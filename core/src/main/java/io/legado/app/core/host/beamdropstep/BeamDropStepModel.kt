// W1071 戥子制秤工艺注记 · 校星分阶包
// 口径：五工序落阶 + 四档分度值判定；边界归属写死，不与权衡诸包共用量程。
package io.legado.app.core.host.beamdropstep

// 五道工序：按制秤先后排列，序号即工序位次，便于排程逐条落阶。
object BeamDropStage {
    const val ZERO = 1      // 校零：空盘定星位零点
    const val PIVOT = 2     // 定支点：提纽位置落定
    const val DIVIDE = 3    // 分度刻星：按臂比刻星档
    const val PAN = 4       // 挂盘：挂盘校皮重
    const val RECAL = 5     // 复校：满载往返复验

    // 序号 → 工序名；越界序号不在表内，由宿主归错误码。
    val NAMES: Map<Int, String> = mapOf(
        ZERO to "校零",
        PIVOT to "定支点",
        DIVIDE to "分度刻星",
        PAN to "挂盘",
        RECAL to "复校"
    )

    // 工序提示次序：下一工序序号；复校之后归 0 表示流程收束。
    fun nextOf(step: Int): Int {
        return when (step) {
            ZERO -> PIVOT
            PIVOT -> DIVIDE
            DIVIDE -> PAN
            PAN -> RECAL
            RECAL -> 0
            else -> -1
        }
    }
}

// 四档分度值边界（两/星）：毫 ≤ 0.01 < 小 ≤ 0.05 < 中 ≤ 0.2 < 大。
// 归属约定：边界值归低一档（分度值更小、更细的那一档）。
// 理由：临界从严——0.01 这样的边界值按毫档校对，不按小档放过，避免粗档吃掉临界误差。
object BeamDropTier {
    const val BOUND_LOW = 0.01
    const val BOUND_MID = 0.05
    const val BOUND_HIGH = 0.2

    const val TINY = 1   // 毫档：分度值最细
    const val SMALL = 2 // 小档
    const val MID = 3   // 中档
    const val LARGE = 4 // 大档：分度值最粗

    val NAMES: Map<Int, String> = mapOf(
        TINY to "毫档",
        SMALL to "小档",
        MID to "中档",
        LARGE to "大档"
    )
}

// 复校偏差阈值：零点偏差与往返偏差都以分度值为单位折算；
// 为什么按分度值折算：不同戥型绝对误差不可比，折到星档上才好统一判。
const val BEAM_ZERO_TOL = 0.5    // 零点偏差不超过半星
const val BEAM_REPEAT_TOL = 1.0  // 往返偏差不超过一星

// 错误码：0 有效；1 工序序号非法；2 分度值非法（非正/非有限）。
object BeamDropCode {
    const val OK = 0
    const val STEP_INVALID = 1
    const val DIV_INVALID = 2
}

// 校星分阶模型：工序落阶与分度档判定并列保留，便于台账对照。
data class BeamDropStepModel(
    val stepIndex: Int,            // 输入工序序号
    val stageName: String,         // 工序名，非法序号记 "未知工序"
    val divisionValue: Double,      // 输入分度值，两/星
    val tierCode: Int,             // 档级码，见 BeamDropTier
    val tierName: String,          // 档级名
    val boundaryHit: Boolean,      // 是否恰好落在边界值上
    val boundaryNote: String,      // 边界归属说明
    val errorCode: Int,           // 见 BeamDropCode
    val note: String             // 工艺注记：落阶理由与适用条件
)

// 工序必做项：一条目对应一个动作；required 为是否过工序必须完成。
// 适用条件：清单随工序走，越界工序不出清单。
data class BeamCheckItem(
    val stepIndex: Int,      // 所属工序序号
    val text: String,        // 动作说明
    val required: Boolean    // 是否必做
)

// 边界表条目：档级、下界、上界、边界归属说明；
// 为什么导出成表：排程与验收要对照同一套边界，避免各包各算。
data class BeamBoundary(
    val tierCode: Int,
    val tierName: String,
    val lowerBound: Double,   // 下界（含）
    val upperBound: Double,   // 上界（含）
    val ownerNote: String     // 边界归属说明
)

// 复校偏差记录：零点偏差与往返偏差折算成星，给出是否通过。
data class BeamDeviation(
    val zeroErr: Double,       // 零点偏差，星
    val repeatErr: Double,    // 往返偏差，星
    val passed: Boolean,       // 是否双双在阈值内
    val note: String          // 判定理由与适用条件
)
