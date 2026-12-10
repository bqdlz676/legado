package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sign

/**
 * S-10 · 书架滚动速度驱动的 3D 前倾共享状态（一页书架只持一对归一化倾角，N 张卡片同读）。
 *
 * 〔职责边界〕本层只做「列表位置采样 → 速度归一 → 一阶平滑 → 静止回正」：
 * 不碰 Compose 绘制、不挂手势；卡片渲染只读 [tiltX] / [tiltY] 两个 [-1,1] 标量，
 * 不在每张卡片上重复算速度。倾角角度换算（× 最大倾角度数）在卡片层完成。
 *
 * 〔为什么速度从 layoutInfo 采样〕`LazyGridState` 不直接暴露滚动速度；用首条可见项的
 * 「index × 项高 + 项顶偏移」拼出虚拟滚动位置，相邻采样差即 px/采样间隔速度。
 * 采样在协程轮询里读 layoutInfo，不进 measure / 布局阶段，不每帧分配对象。
 *
 * 〔降级口径〕[enabled] 为 false（减少动效 / 无障碍档）时倾角恒 0、平滑值清零，
 * 下次开启不残留上一次倾斜；静止超过 [SCROLL_TILT_RESET_DELAY_MS] 后目标值归零，
 * 由卡片侧弹簧拉回正中。
 */
class ShelfScrollTiltState internal constructor(enabled: Boolean) {

    /** 归一化俯仰倾角（-1 前倾 → +1 后倾），卡片层乘最大角度换算成 rotationX。 */
    var tiltX by mutableStateOf(0f)
        private set

    /** 归一化偏航倾角（-1 左歪 → +1 右歪），卡片层乘最大角度与偏航比例换算成 rotationY。 */
    var tiltY by mutableStateOf(0f)
        private set

    private var enabled: Boolean = enabled

    /** 平滑后的速度幅值 0..1；一阶惰性跟踪，抑制单帧抖动。 */
    private var smoothSpeed: Float = 0f

    /** 最近一次非零速度的方向符号，避免过零瞬间倾角反向跳变。 */
    private var lastSign: Float = 0f

    /** 最近一次检测到滚动的时间戳 ms；超过复位延迟即判静止。 */
    private var lastMoveMs: Long = 0L

    /** 上一采样的虚拟滚动位置；首帧 NaN 不产生速度。 */
    private var lastPos: Float = Float.NaN

    /** 开关切换：关闭即回中，避免下次开启残留旧倾角（口径同 ShelfParallaxState.setEnabled）。 */
    internal fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) {
            tiltX = 0f
            tiltY = 0f
            smoothSpeed = 0f
        }
        // 无论开关方向都对齐采样起点：重开首帧不拿旧位置差值当假速度。
        lastPos = Float.NaN
        lastSign = 0f
        lastMoveMs = 0L
    }

    /**
     * 每采样间隔推入一次列表位置。
     *
     * @param scrollPos 首条可见项的虚拟滚动位置 px（index × 项高 + 项顶偏移）
     * @param inProgress 列表是否仍在手势 / 惯性滚动中
     * @param nowMs 当前时间戳 ms（注入便于单测，不直接读系统时钟）
     */
    internal fun onSample(scrollPos: Float, inProgress: Boolean, nowMs: Long) {
        if (!enabled) {
            tiltX = 0f
            tiltY = 0f
            smoothSpeed = 0f
            lastPos = scrollPos
            return
        }
        if (!scrollPos.isFinite()) {
            lastPos = scrollPos
            return
        }

        val raw = if (lastPos.isNaN()) 0f else scrollPos - lastPos
        lastPos = scrollPos

        val speed = (abs(raw) / SCROLL_TILT_REF_PX).coerceIn(0f, 1f)
        val rawSign = raw.sign
        if (rawSign != 0f) {
            lastSign = rawSign
            lastMoveMs = nowMs
        }
        smoothSpeed += (speed - smoothSpeed) * SCROLL_TILT_SMOOTH_ALPHA

        val idle = !inProgress && nowMs - lastMoveMs > SCROLL_TILT_RESET_DELAY_MS
        val target = if (idle) 0f else smoothSpeed
        // 方向口径：内容上滚（raw>0）卡片略向后仰；符号若真机实测镜像，只改本处正负号。
        tiltX = -lastSign * target
        tiltY = lastSign * target * SCROLL_TILT_YAW_RATIO
    }
}

/**
 * 记住书架滚动前倾状态：单协程按帧轮询列表位置，全页共享一对倾角。
 *
 * 〔生命周期〕轮询随 composition 存活启停；[enabled] 关闭时不进轮询循环，
 * 状态值保持归零，不扣功耗。列表状态换键（重组重建）时重新对齐采样起点，不产生首帧假速度。
 */
@Composable
fun rememberShelfScrollTiltState(
    listState: LazyGridState,
    enabled: Boolean,
): ShelfScrollTiltState {
    val state = remember { ShelfScrollTiltState(enabled) }

    LaunchedEffect(enabled) {
        state.setEnabled(enabled)
    }

    LaunchedEffect(listState, enabled) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            val info = listState.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            val pos = first?.let { it.index * it.size.height + it.offset.y } ?: 0
            state.onSample(pos.toFloat(), listState.isScrollInProgress, System.currentTimeMillis())
            delay(SCROLL_TILT_POLL_MS)
        }
    }
    return state
}

// ── 滚动前倾本地规格常数（口径同 ShelfParallaxTokens 平滑 / 轮询档位）──

/** 速度归一化参考位移（px）：单采样位移达到该值归一到满幅倾角。 */
private const val SCROLL_TILT_REF_PX: Float = 24f

/** 一阶平滑跟踪系数（0..1，越小越惰行）。 */
private const val SCROLL_TILT_SMOOTH_ALPHA: Float = 0.06f

/** 静止复位延迟（ms）：超过该时长无滚动即目标归零。 */
private const val SCROLL_TILT_RESET_DELAY_MS: Long = 400L

/** 偏航相对俯仰的比例系数（偏航弱于俯仰）。 */
private const val SCROLL_TILT_YAW_RATIO: Float = 0.6f

/** 列表位置采样轮询间隔（ms）。 */
private const val SCROLL_TILT_POLL_MS: Long = 16L
