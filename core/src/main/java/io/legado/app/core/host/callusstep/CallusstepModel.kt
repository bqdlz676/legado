package io.legado.app.core.host.callusstep

/**
 * 笔力五阶模型：把笔力分数切成顿、驻、行、走、飞五阶。
 * 阶边界与等值归属在本层写死，Host 只负责落阶，不另造口径。
 */

/** 笔力五阶：rank 从重到轻编号，low 为下界（含），high 为上界（不含，最高阶闭到 100）。 */
enum class CallusStepStage(
    val label: String,
    val rank: Int,
    val low: Double,
    val high: Double,
    val motion: String
) {
    /** 顿：重按纸面上墨沉实，分数 80 到 100，上界闭。 */
    DUN("顿", 5, 80.0, 100.0, "按"),

    /** 驻：提按间停驻蓄力，分数 60 到 80，下界含 60，上界不含 80。 */
    ZHU("驻", 4, 60.0, 80.0, "蓄"),

    /** 行：中行平稳铺毫，分数 40 到 60，下界含 40，上界不含 60。 */
    XING("行", 3, 40.0, 60.0, "铺"),

    /** 走：轻走带提，分数 20 到 40，下界含 20，上界不含 40。 */
    ZOU("走", 2, 20.0, 40.0, "提"),

    /** 飞：飞白露锋，分数 0 到 20，下界含 0，上界不含 20。 */
    FEI("飞", 1, 0.0, 20.0, "露");

    /** 落阶判定：左闭右开；最高阶 DUN 的上界 100 闭，由 coversTop 单独处理。 */
    fun covers(force: Double): Boolean {
        return if (this == DUN) {
            force >= low && force <= high
        } else {
            force >= low && force < high
        }
    }

    /** 动作描述：阶位配一个笔法动作字，供文案层拼「顿按」这类两字词。 */
    fun describe(): String = "$label$motion"

    /** 区间宽度：高阶按闭区间算宽度，其余按开上界算，宽度仅供展示分层厚薄。 */
    fun bandWidth(): Double {
        return if (this == DUN) high - low + 1.0 else high - low
    }
}

/** 阶序表：从重到轻固定排列，统计与过渡描述都按这个顺序走，不依赖枚举声明顺序。 */
object CallusStepTable {
    /** 从重到轻的阶序列，过渡找相邻阶时沿这条链走。 */
    fun ordered(): List<CallusStepStage> = listOf(
        CallusStepStage.DUN,
        CallusStepStage.ZHU,
        CallusStepStage.XING,
        CallusStepStage.ZOU,
        CallusStepStage.FEI
    )

    /** 按排名取阶：排名越重编号越大；越界排名返空，由调用方兜底。 */
    fun byRank(rank: Int): CallusStepStage? {
        return ordered().firstOrNull { it.rank == rank }
    }
}

/** 阶边界定标：四条内边界值写死，等值归属逐条登记，避免测试与实现各说各话。 */
object CallusStepBoundary {
    /** 飞与走的分界：等值 20 归走。 */
    const val EDGE_TWO = 20.0

    /** 走与行的分界：等值 40 归行。 */
    const val EDGE_FOUR = 40.0

    /** 行与驻的分界：等值 60 归附。 */
    const val EDGE_SIX = 60.0

    /** 驻与顿的分界：等值 80 归顿。 */
    const val EDGE_EIGHT = 80.0

    /** 合法分数下界：0 归飞。 */
    const val MIN_FORCE = 0.0

    /** 合法分数上界：100 归顿。 */
    const val MAX_FORCE = 100.0
}

/** 落阶结果：阶段文案、排名、动作字、是否正落在边界上、错误码与说明；错误路径也给确定对象。 */
data class CallusStepResult(
    val stageLabel: String,
    val rank: Int,
    val motionWord: String,
    val onBoundary: Boolean,
    val errorCode: Int,
    val message: String
)

/** 输入：笔力分数 0 到 100；越界与 NaN 由 Host 归错误码。 */
data class CallusStepInput(val forceScore: Double)

/** 错误码定标：0 正常；4 非有限；5 超出 0 到 100 区间。 */
object CallusStepCode {
    const val OK = 0
    const val ERR_NONFINITE = 4
    const val ERR_RANGE = 5
}
