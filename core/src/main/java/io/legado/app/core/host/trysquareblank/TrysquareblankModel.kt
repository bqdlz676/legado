package io.legado.app.core.host.trysquareblank

/**
 * 六种兜底原型：空斗身、零线轮径、负墨槽深、参数全 NaN、极巨、极微。
 * 每种原型对应一个确定的处置码与中文注记；宿主识别到哪一类，就回哪一类的规范对象。
 */
enum class TrysquareblankArchetype(val code: Int, val label: String) {
    EMPTY_BODY(10, "空斗身"),
    ZERO_REEL(11, "零线轮径"),
    NEGATIVE_GROOVE(12, "负墨槽深"),
    ALL_NAN(13, "参数全 NaN"),
    OVERSIZE(14, "极巨超限"),
    UNDERSIZE(15, "极微低于下限"),
    NORMAL(0, "参数正常");

    companion object {
        /** 按处置码取回原型；未匹配回 NORMAL，保证调用方不拿到 null。 */
        fun byCode(code: Int): TrysquareblankArchetype {
            return values().firstOrNull { it.code == code } ?: NORMAL
        }
    }
}

/**
 * 兜底结果：归一后的四项参数、命中原型、是否已兜底处置、中文注记。
 * 为什么所有字段都是非空基础类型：六种异常输入都必须返回确定对象，
 * 禁止 null 逃逸，也禁止把异常抛给放线注记流程。
 */
data class TrysquareblankResult(
    val bodyLength: Double,
    val bodyWidth: Double,
    val reelDiameter: Double,
    val grooveDepth: Double,
    val archetypeCode: Int,
    val archetypeLabel: String,
    val handled: Boolean,
    val note: String
) {
    /** 是否走了兜底分支：非 NORMAL 即已按对应原型处置。 */
    val isFallback: Boolean
        get() = archetypeCode != TrysquareblankArchetype.NORMAL.code
}

/**
 * 入参审计留痕：原始四项快照、命中原型码与是否走兜底。
 * 为什么保留原始快照：兜底归一后字段被截断，复核时要能回看原始值落在哪一类。
 */
data class TrysquareblankAudit(
    val rawLength: Double,
    val rawWidth: Double,
    val rawReel: Double,
    val rawGroove: Double,
    val archetypeCode: Int,
    val handled: Boolean
)

/** 兜底口径常量：与形制包一致的上下限，用于极巨截断与极微托底。 */
object TrysquareblankConst {
    const val MIN_DIM = 1e-6
    const val MAX_DIM = 10000.0
}
