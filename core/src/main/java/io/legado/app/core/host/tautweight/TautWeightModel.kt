package io.legado.app.core.host.tautweight

/**
 * 双权重排序模型：击打弹性与耗皮两套取向，条目按复合分排序并逐条分解贡献占比。
 * 为什么分两段打分：弹性决定音色回弹，耗皮决定皮料寿命，二者取向不同，必须能拆开看。
 */

/** 分数合法区间：弹性与耗皮都限 0–100，越界条目不进入排序。 */
object ScoreRange {
    const val MIN = 0.0
    const val MAX = 100.0
}

/** 并列时的次序策略：只认 id 升序，保证同分时结果确定可复现。 */
enum class TiePolicy {
    ID_ASC
}

/** 权重方案：弹性段与省皮段权重之和为 1；两套方案可切换。 */
enum class WeightScheme(
    val elasticityWeight: Double,
    val wearSavingWeight: Double,
    val label: String
) {
    BALANCED(0.5, 0.5, "均衡"),       // 弹性与省皮各半，通用排序
    HIDE_SAVER(0.3, 0.7, "省皮优先");  // 压低耗皮取向，延长皮料使用轮次

    /** 权重是否归一：两段之和应为 1，留作方案自检，不参与打分。 */
    fun isNormalized(): Boolean =
        kotlin.math.abs(elasticityWeight + wearSavingWeight - 1.0) < 1e-9

    /** 对侧方案：均衡对省皮优先，便于双方案对照时互换。 */
    fun opposite(): WeightScheme = when (this) {
        BALANCED -> HIDE_SAVER
        HIDE_SAVER -> BALANCED
    }

    /** 两段权重之和；归一方案应等于一，供自检调用。 */
    fun weightSum(): Double = elasticityWeight + wearSavingWeight
}

/** 鼓次条目：elasticity 越高越弹，wear 越高越费皮，两档均限 0–100。 */
data class DrumHitItem(
    val id: String,
    val elasticity: Double,
    val wear: Double
) {
    /** 条目自校验：两段分数都须落在闭区间 0–100。 */
    fun inRange(): Boolean =
        elasticity >= ScoreRange.MIN && elasticity <= ScoreRange.MAX &&
            wear >= ScoreRange.MIN && wear <= ScoreRange.MAX

    /** 省皮当量：100 减耗皮，越高越省皮，供省皮段打分直接取用。 */
    fun saveWear(): Double = 100.0 - wear

    /** 条目一句话注记：弹性与耗皮原值并列，供报告展示。 */
    fun describe(): String = "弹性 $elasticity，耗皮 $wear"
}

/** 方案目录：两套方案一览，供面板整表取用。 */
object WeightCatalog {
    /** 全部方案，顺序与枚举一致；面板整表取用与枚举对齐，不另造次序。 */
    fun all(): List<WeightScheme> = WeightScheme.values().toList()

    /** 方案总数，供自检核对是否齐全。 */
    fun count(): Int = all().size
}

/** 分数刻度工具：越界值钳回 0–100，仅供注记预览，不改变原始条目。 */
object ScoreScale {
    /** 越界值钳回 0–100；只用于注记预览，不回写原始条目，避免预览改动污染打分。 */
    fun clamp(value: Double): Double = when {
        value < ScoreRange.MIN -> ScoreRange.MIN
        value > ScoreRange.MAX -> ScoreRange.MAX
        else -> value
    }

    /** 是否已在区间内；钳制前先判此值，避免无谓拷贝。 */
    fun inRange(value: Double): Boolean =
        value >= ScoreRange.MIN && value <= ScoreRange.MAX

    /** 区间注记标签，供面板标注分数刻度。 */
    fun rangeLabel(): String = "0–100"
}

/** 排序结果条目补充算法：两段占比之和应趋近一，供一致性自检。 */
fun RankedEntry.shareSum(): Double = elasticityShare + wearShare

/** 是否榜首名次：名次为一即榜首，供 TopK 面板高亮。 */
fun RankedEntry.isTopRank(): Boolean = rank == 1

/** 名次一句话注记：名次号直出，供报告展示。 */
fun RankedEntry.rankNote(): String = "第 $rank 名"

/** 双方案对照结果：两套方案各自的完整名次表，并列存放便于比较。 */
data class SchemePair(
    val balanced: List<RankedEntry>,
    val saver: List<RankedEntry>
) {
    /** 两方案榜首 id 成对取出；空表对应位置记 null。 */
    fun leaders(): Pair<String?, String?> =
        balanced.firstOrNull()?.item?.id to saver.firstOrNull()?.item?.id

    /** 对照表条目总数：两表长度应一致，供自检有无漏排。 */
    fun size(): Int = balanced.size

    /** 省皮方案榜首 id；空表返回 null。 */
    fun saverLeader(): String? = saver.firstOrNull()?.item?.id
}

/** 排序结果条目：名次、复合分、两段原始贡献、两段占比逐条留痕。 */
data class RankedEntry(
    val item: DrumHitItem,
    val rank: Int,
    val compositeScore: Double,
    val elasticPart: Double,
    val wearPart: Double,
    val elasticityShare: Double,
    val wearShare: Double
)

/** 排序校验错误码：非法入参收口为码，不抛异常。 */
enum class WeightErrorCode {
    OK,
    EMPTY_INPUT,   // 条目列表为空
    NOT_FINITE,    // 出现 NaN 或无穷值
    OUT_OF_RANGE,  // 分数超出 0–100
    BAD_TOP_K      // TopK 非正
}

/** 宿主状态四态：Ready 出 TopK，Degraded 请求数超条目数，Empty 无条目，Failed 带错误码。 */
sealed class TautWeightState {
    object Empty : TautWeightState()
    data class Ready(
        val scheme: WeightScheme,
        val topK: Int,
        val entries: List<RankedEntry>
    ) : TautWeightState()
    data class Degraded(
        val scheme: WeightScheme,
        val requestedK: Int,
        val entries: List<RankedEntry>,
        val note: String
    ) : TautWeightState()
    data class Failed(val code: WeightErrorCode, val reason: String) : TautWeightState()
}

/** 宿主事件：排序留痕，无副作用。 */
sealed class TautWeightEvent {
    object Submitted : TautWeightEvent()
    data class Ranked(val count: Int) : TautWeightEvent()
    data class SchemeSwitched(val from: WeightScheme, val to: WeightScheme) : TautWeightEvent()
    data class Rejected(val code: WeightErrorCode) : TautWeightEvent()
}
