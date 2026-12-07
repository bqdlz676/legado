package io.legado.app.core.host.streetblockweight

/**
 * 街区双权重排序（市肆口径：按摊档数与日均客流给街区排序）。
 *
 * 本模块只出排序与贡献分解，不接街区落位、不接交易流水；
 * 两套权重方案可切换，逐条结果拆出摊档段与客流段，便于回源核对。
 */

/** 街区画像：身份标识 + 摊档数 + 日均客流。 */
data class BlockProfile(
    val id: String,
    val stalls: Int,
    val visitors: Int
)

/**
 * 权重方案。
 * @param stallWeight 摊档段权重
 * @param visitorWeight 客流段权重
 * @param label 方案中文名
 */
enum class WeightScheme(
    val stallWeight: Double,
    val visitorWeight: Double,
    val label: String
) {
    /** 均权：摊档与客流各占一半，适合体量相近的一批街区横比。 */
    EQUAL(0.5, 0.5, "均权"),

    /** 摊档优先：摊档占七成、客流占三成，适合看供给规模而非瞬时人流的口径。 */
    STALL_FIRST(0.7, 0.3, "摊档优先");

    companion object {
        /** 按名反查方案；未知名返回 null，由调用方走失败分支。 */
        fun ofName(name: String): WeightScheme? =
            entries.firstOrNull { it.name == name }
    }
}

/**
 * 单条排序结果。
 * @param id 街区标识
 * @param total 总分（摊档段 + 客流段）
 * @param stallPart 摊档段得分（归一化后乘摊档权重）
 * @param visitorPart 客流段得分（归一化后乘客流权重）
 * @param rank 名次，从 1 开始
 */
data class BlockScore(
    val id: String,
    val total: Double,
    val stallPart: Double,
    val visitorPart: Double,
    val rank: Int
)

/** 排序失败结果：错误码 + 中文说明；非法入参一律返回本对象，不抛异常。 */
data class WeightError(
    val code: Int,
    val message: String
)

/** 出参封闭类型：成功携带完整排序表，失败携带错误码。 */
sealed class WeightOutcome {
    data class Ok(
        val scores: List<BlockScore>,
        val scheme: WeightScheme
    ) : WeightOutcome()

    data class Fail(val error: WeightError) : WeightOutcome()
}

/**
 * 榜单分段：头部、腰部、尾部。
 * 分段按名次比例切，供展示层分档着色，不改变总分与名次。
 */
enum class BlockBand(val label: String) {
    HEAD("头部"),
    MIDDLE("腰部"),
    TAIL("尾部")
}

/** 得分区间统计：最低分、最高分与方差，用于判断批次得分是否拉开档次。 */
data class ScoreInterval(
    val min: Double,
    val max: Double,
    val variance: Double,
    val count: Int
)

/** 错误码集中编号。 */
enum class WeightErrorCode(val code: Int, val label: String) {
    /** 指标含 NaN 或无穷大。 */
    NOT_A_FINITE_NUMBER(301, "指标不是有限数值"),

    /** 摊档数或客流为负。 */
    NEGATIVE_METRIC(302, "摊档数与客流均不得为负"),

    /** 街区标识为空，排序结果无法回源。 */
    BLANK_ID(303, "街区标识不能为空");

    fun fail(message: String): WeightOutcome.Fail =
        WeightOutcome.Fail(WeightError(code, message))
}
