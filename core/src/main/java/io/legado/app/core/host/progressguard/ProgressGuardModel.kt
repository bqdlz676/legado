package io.legado.app.core.host.progressguard

/**
 * 阅读进度守卫模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明自己的记录、
 * 回执与判定枚举，不引用其他 host 包）。
 */

/**
 * 一条阅读进度记录。
 *
 * @property bookId 书籍唯一标识；空白由 [ProgressGuardHost] 判 NoBook。
 * @property chapter 章节全量下标。
 * @property pageInChapter 章内页下标。
 * @property percent 章内已读百分比，口径 ∈ [0,1]。
 * @property updatedAtMs 记录时刻（毫秒，调用方传入；Host 不取系统时钟）。
 */
data class ReadingProgress(
    val bookId: String,
    val chapter: Int,
    val pageInChapter: Int,
    val percent: Float,
    val updatedAtMs: Long,
)

/**
 * 守卫回执：是否接受 + 判定原因。
 *
 * @property accept true 表示进度被采纳并落表；false 表示被拦，表内记录保持原样。
 * @property reason 判定原因；接受恒为 [GuardReason.Ok]。
 */
data class GuardDecision(
    val accept: Boolean,
    val reason: GuardReason,
)

/** 守卫判定原因封闭集合。 */
enum class GuardReason {
    /** 通过：首次落表 / 同位置幂等刷新 / 正常前进 / 容差内回读一页。 */
    Ok,

    /** 时刻早于同书上次记录，旧进度回写，拒绝。 */
    Stale,

    /** 位置倒退：跨章回到更早章节，或同章页退步 ≥2 页，拒绝。 */
    Regress,

    /** 时刻超前 nowMs + 5 分钟容差，拒绝。 */
    FutureStamped,

    /** bookId 空白，拒绝。 */
    NoBook,
}
