package io.legado.app.core.host.eavescornerweight

/** 雕饰等级：由素面到重饰共五级，level 用于归一化得分。 */
enum class DecorGrade(val level: Int, val label: String) {
    PLAIN(1, "素面"),
    SIMPLE(2, "简饰"),
    ORNATE(3, "繁饰"),
    LAVISH(4, "华饰"),
    REGAL(5, "重饰");

    companion object {
        /** 等级越界兜底：小于 1 归素面，大于 5 归重饰，保证入参永远落到确定等级。 */
        fun fromLevel(level: Int): DecorGrade {
            return when {
                level < PLAIN.level -> PLAIN
                level > REGAL.level -> REGAL
                else -> values().first { it.level == level }
            }
        }
    }
}

/** 权重方案：均衡方案两段各半；雕饰优先方案加重雕饰段、压低开间段。 */
enum class WeightScheme(
    val label: String,
    val bayWeight: Double,    // 开间段权重
    val decorWeight: Double    // 雕饰段权重
) {
    BALANCED("均衡", 0.5, 0.5),
    DECOR_FIRST("雕饰优先", 0.35, 0.65);

    /** 两段权重之和：用于自检方案权重是否配平，正常应等于 1.0。 */
    val weightSum: Double get() = bayWeight + decorWeight
}

/** 开间合法区间：间数下限/上限。 */
const val BAY_MIN = 1
const val BAY_MAX = 9

/** 排序前的原始输入：id 标识牌坊，bays 开间数，gradeLevel 雕饰等级 1..5。 */
data class WeightRaw(
    val id: String,
    val bays: Int,
    val gradeLevel: Int
)

/**
 * 两段贡献分解：保存归一得分、加权分段值、总分与两段占比。
 * 分段值与占比分开存，便于上层同时展示“加权贡献”和“贡献结构”。
 */
data class WeightBreakdown(
    val bayScore: Double,     // 开间段归一得分 0..1
    val decorScore: Double,   // 雕饰段归一得分 0..1
    val baySegment: Double,  // 开间段加权后分段值
    val decorSegment: Double, // 雕饰段加权后分段值
    val totalScore: Double,   // 加权后总分
    val bayShare: Double,     // 开间段贡献占比
    val decorShare: Double    // 雕饰段贡献占比
) {
    // 两段加权值之差的绝对值：越大说明贡献越向单一段倾斜，供结构均衡参考。
    val segmentGap: Double get() = kotlin.math.abs(baySegment - decorSegment)
}

/**
 * 排序条目：携带标识、等级、分解结果与合法性标记。
 * reason 在合法时为空串，非法时说明原因，便于排障回溯。
 */
data class WeightEntry(
    val id: String,
    val bays: Int,
    val grade: DecorGrade,
    val breakdown: WeightBreakdown,
    val isValid: Boolean,
    val reason: String
) {
    // 下列只读属性保持与旧字段口径一致，供上层按总分 / 占比直接取用。
    val totalScore: Double get() = breakdown.totalScore
    val bayScore: Double get() = breakdown.bayScore
    val decorScore: Double get() = breakdown.decorScore
    val bayShare: Double get() = breakdown.bayShare
    val decorShare: Double get() = breakdown.decorShare
}

/** 权重排序错误码：空 id、开间数非法、等级非法。 */
enum class WeightErrorCode {
    INVALID_ID,
    INVALID_BAYS,
    INVALID_GRADE
}
