package io.legado.app.core.host.swallowstep

/**
 * 轨迹点：时间戳与平面坐标；时间单位与距离单位由上层约定，本层只做比值计算。
 * 为什么时间单独成字段：速度依赖时间差，缺了时间戳就只能算位移不能算速率。
 */
data class TrackPoint(
    val t: Double,
    val x: Double,
    val y: Double
)

/** 活动强度五阶：栖（几乎不动）、立（小幅挪动）、行（常态移动）、翔（快速滑行）、疾（冲刺）。 */
enum class StepLevel(val code: Int, val label: String) {
    REST(0, "栖"),
    STAND(1, "立"),
    WALK(2, "行"),
    GLIDE(3, "翔"),
    RUSH(4, "疾");

    companion object {
        /** 按 code 反查档位；未知 code 兜底回 REST，避免枚举越界崩展示层。 */
        fun fromCode(code: Int): StepLevel = values().firstOrNull { it.code == code } ?: REST
    }
}

/** 档位边界常量：四个上界把速度切成五段；单位为距离/时间，与采样口径一致。 */
object StepBound {
    const val B1 = 0.05
    const val B2 = 0.20
    const val B3 = 0.60
    const val B4 = 1.50
}

/** 错误码：0 正常；1 空轨迹；2 坐标/时间非有限；3 时间差非正，速度不可计算。 */
object StepCode {
    const val OK = 0
    const val EMPTY = 1
    const val NON_FINITE = 2
    const val BAD_TIME = 3
}

/** 单条轨迹的强度判定结果：档位、平均速度、有效段数与错误码一并回传。 */
data class StepReport(
    val level: StepLevel,
    val speed: Double,
    val segmentCount: Int,
    val errorCode: Int,
    val message: String
)

/** 多条轨迹的档位分布统计：各档计数、主档、档位切换次数与平均速度。 */
data class StepStats(
    val counts: Map<StepLevel, Int>,
    val dominant: StepLevel,
    val transitionCount: Int,
    val averageSpeed: Double,
    val errorCode: Int
)

/** 档位文案表：code 到中文标签的只读映射，展示层统一从这里取标签。 */
object StepLabel {
    /** 按档位取标签；枚举与标签一一对应，不允许展示层另造别名。 */
    fun of(level: StepLevel): String = level.label

    /** 按 code 取标签；未知 code 兜底 REST，与 fromCode 的容错口径一致。 */
    fun ofCode(code: Int): String = StepLevel.fromCode(code).label
}

/** 档位边界数组：B1..B4 顺序存放，落阶与展示共用同一份阈值表。 */
object StepThreshold {
    /** 四档上界按档位顺序排列，索引与 StepLevel.code 对齐。 */
    val bounds = listOf(StepBound.B1, StepBound.B2, StepBound.B3, StepBound.B4)

    /** 取某档的上界；疾档之上无界，回 null 由展示层处理。 */
    fun upperOf(level: StepLevel): Double? = bounds.getOrNull(level.code)
}

/** 档位顺序工具：code 越大越活跃，供选最活跃档与持续快档判定。 */
object StepOrder {
    /** 按活跃度从低到高排列档位；与 code 顺序一致，单独列出便于遍历。 */
    val ascending = listOf(
        StepLevel.REST,
        StepLevel.STAND,
        StepLevel.WALK,
        StepLevel.GLIDE,
        StepLevel.RUSH
    )

    /** 活跃度差：levelB 减 levelA 的 code 差，正值表示 B 更活跃。 */
    fun activityGap(a: StepLevel, b: StepLevel): Int = b.code - a.code
}
