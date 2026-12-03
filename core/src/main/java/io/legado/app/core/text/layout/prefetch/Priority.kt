package io.legado.app.core.text.layout.prefetch
import kotlin.math.abs

/** 滑动方向：正向翻页、回翻、静止未定。 */
enum class Direction { FORWARD, BACKWARD, NONE }

/**
 * 单项预取优先级评分只读回执。
 *
 * @property score 优先级分，越大越应先取；同分时由预算层按稳定串兜底次序。
 * @property clamped 原始速度为负被钳 0 时为 true；负速度属于脏输入，不参与加成。
 */
data class PriorityScore(
    val score: Double,
    val clamped: Boolean,
)

/**
 * 预取优先级裁决：距离越近分越高，同章加成，与滑动方向一致再加成，速度越高整体越提前。
 *
 * 为什么口径收口在一处：距离、同章、方向、速度四组因子若散到各消费方，快速滑动与回翻时
 * 加成权重会漂移；这里只出只读评分，不改任务状态。本层不做 IO，速度为拍来的相邻帧位移估值。
 */
object Priority {

    /** 章距权重：跨一章的距离高于章内任意一页偏移，同章页才具备可比性。 */
    private const val CHAPTER_WEIGHT = 1000

    /** 同章加成：同章续读概率高于跨章，相邻页应优先。 */
    private const val SAME_CHAPTER_BONUS = 0.5

    /** 方向一致加成：落在滑动去向一侧的页先取，避免回翻时去预取反方向。 */
    private const val DIRECTION_BONUS = 0.25

    /** 速度刻度：每像素每秒折算的乘子增量；只做单调放大，不改变因子间次序。 */
    private const val SPEED_SCALE = 1e-3

    /**
     * 算某键相对当前键的优先级。
     *
     * @param key 待预取键；非法键返回 0 分。
     * @param currentKey 当前正在看的键；非法时无法定位距离，返回 0 分。
     * @param direction 当前滑动方向；只接受 [Direction] 三态。
     * @param speedPxPerSec 滑动速度估值；<0 钳为 0 并标 [PriorityScore.clamped]。
     */
    fun priority(
        key: PrefetchKey,
        currentKey: PrefetchKey,
        direction: Direction,
        speedPxPerSec: Double,
    ): PriorityScore {
        if (key.invalid || currentKey.invalid) return PriorityScore(score = 0.0, clamped = false)

        val clamped = speedPxPerSec < 0
        val speed = if (clamped) 0.0 else speedPxPerSec

        val chapterDelta = key.chapterIndex - currentKey.chapterIndex
        val pageDelta = key.pageOrdinal - currentKey.pageOrdinal
        val distance = abs(chapterDelta) * CHAPTER_WEIGHT + abs(pageDelta)

        val proximity = 1.0 / (1.0 + distance)
        val sameChapter = if (key.sameChapterAs(currentKey)) SAME_CHAPTER_BONUS else 0.0
        val aligned = if (alignedWith(key, currentKey, direction)) DIRECTION_BONUS else 0.0
        val speedFactor = 1.0 + speed * SPEED_SCALE

        return PriorityScore(
            score = (proximity + sameChapter + aligned) * speedFactor,
            clamped = clamped,
        )
    }

    /** 键是否落在当前滑动去向一侧；NONE 方向无一侧可对齐。 */
    private fun alignedWith(key: PrefetchKey, currentKey: PrefetchKey, direction: Direction): Boolean {
        val ahead = when {
            key.chapterIndex > currentKey.chapterIndex -> true
            key.chapterIndex < currentKey.chapterIndex -> false
            else -> key.pageOrdinal > currentKey.pageOrdinal
        }
        return when (direction) {
            Direction.FORWARD -> ahead
            Direction.BACKWARD -> !ahead
            Direction.NONE -> false
        }
    }
}
