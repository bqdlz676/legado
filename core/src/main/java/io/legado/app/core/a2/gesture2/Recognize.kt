package io.legado.app.core.a2.gesture2

import kotlin.math.hypot

/** 手势四型：点击、长按、滑动、双击；仍按与非法输入走独立结论，不混进枚举。 */
enum class GestureType { TAP, LONG_PRESS, SLIDE, DOUBLE_TAP }

/** 一次触摸轨迹的起止点与时值。 */
data class GestureEvent(
    val startX: Double,
    val startY: Double,
    val endX: Double,
    val endY: Double,
    val durationMs: Double,
) {
    /** 起止直线位移；负时长等非法输入不在此清洗，交由 classify 判 invalid。 */
    val displacement: Double get() = hypot(endX - startX, endY - startY)
}

/** 识别结论：命中的候选型列表 + 仍按/非法标记，候选取舍交裁决层。 */
data class Recognition(
    val candidates: List<GestureType>,
    val still: Boolean,
    val invalid: Boolean,
)

/**
 * 手势识别：按位移与时长阈值把单次轨迹归到候选型。
 *
 * 为什么先出候选再交裁决：一条轨迹常同时踩中多条规则（如按住超时既像长按又像点），
 * 识别层只负责「哪些规则命中」，优先级取舍留给 Veto，避免阈值互相打架。
 */
object Recognize {

    /** 点击位移上限：指腹按住自然抖动约 6–10px，留余量到 12，超出即不再算点。 */
    const val TAP_MAX_DISPLACEMENT = 12.0

    /** 长按最短时长：主流系统长按基准 400–500ms，取下限 400，跟手优先。 */
    const val LONG_PRESS_MIN_MS = 400.0

    /** 滑动起手位移：越过抖动阈再抬一档到 24，与滚动起手口径一致，防轻抖触发翻页。 */
    const val SLIDE_MIN_DISPLACEMENT = 24.0

    /** 双击两次间隔上限：人连点经验窗口约 300ms，超窗不再合成双击。 */
    const val DOUBLE_TAP_MAX_GAP_MS = 300.0

    /** 仍按最短时长：位移恒为零且按住超过 500ms 记 still，与长按区分（长按允许微抖）。 */
    const val STILL_MIN_MS = 500.0

    /** 点击最长时长：超过 200ms 的短促触碰不再归点击，交给长按或未分类支路。 */
    const val TAP_MAX_MS = 200.0

    /** 位移视为零的容差：浮点抖动不可见，1e-9 内按零处理。 */
    private const val STILL_EPS = 1e-9

    /** 由轨迹事件识别；位移与时长都从事件取，避免调用方另算一遍。 */
    fun classify(event: GestureEvent): Recognition =
        classify(event.displacement, event.durationMs)

    /** 由位移与时长直接识别；便于单测喂纯数值，不依赖坐标系。 */
    fun classify(displacement: Double, durationMs: Double): Recognition {
        if (durationMs < 0.0 || displacement < 0.0) {
            return Recognition(candidates = emptyList(), still = false, invalid = true)
        }
        // 位移恒为零且超时：纯仍按，不参与长按/点击候选，防止静置被误判成长按。
        if (displacement <= STILL_EPS && durationMs > STILL_MIN_MS) {
            return Recognition(candidates = emptyList(), still = true, invalid = false)
        }
        val candidates = buildList {
            if (displacement <= TAP_MAX_DISPLACEMENT && durationMs <= TAP_MAX_MS) {
                add(GestureType.TAP)
            }
            if (durationMs >= LONG_PRESS_MIN_MS && displacement <= TAP_MAX_DISPLACEMENT) {
                add(GestureType.LONG_PRESS)
            }
            if (displacement > SLIDE_MIN_DISPLACEMENT) {
                add(GestureType.SLIDE)
            }
        }
        return Recognition(candidates = candidates, still = false, invalid = false)
    }
}

/**
 * 双击合成器：在单次识别之上记上一次点击，第二次点落在间隔窗与位移窗内即合成 DOUBLE_TAP。
 *
 * 为什么独立成小状态机：双击是两次事件的时序关系，单次 classify 拿不到历史；
 * 状态只留上一次点击，不维护手势队列，内存口径固定。
 */
class DoubleTapTracker {

    private var lastTapMs: Double? = null
    private var lastX: Double = 0.0
    private var lastY: Double = 0.0

    /** 记一次点击落点与时值；返回本次应归的型（TAP 或 DOUBLE_TAP）。 */
    fun noteTap(nowMs: Double, x: Double, y: Double): GestureType {
        val prevMs = lastTapMs
        val inGap = prevMs != null && nowMs - prevMs in 0.0..Recognize.DOUBLE_TAP_MAX_GAP_MS
        val inSpot = prevMs != null && hypot(x - lastX, y - lastY) <= Recognize.TAP_MAX_DISPLACEMENT
        return if (inGap && inSpot) {
            // 合成成功即清空上一次，防止第三次点误与第二次再凑成双击。
            lastTapMs = null
            GestureType.DOUBLE_TAP
        } else {
            // 无历史点击时才把本次记为上一次；落在间隔窗外的点击不刷新旧落点，避免与陈旧点误合成。
            if (prevMs == null) {
                lastTapMs = nowMs
                lastX = x
                lastY = y
            }
            GestureType.TAP
        }
    }

    /** 清空上一次点击；手势序列被打断（如滑出区域）时调用，避免旧点误合成双击。 */
    fun reset() {
        lastTapMs = null
    }
}
