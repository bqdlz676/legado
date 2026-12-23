package io.legado.app.ui.book.read.ink

/**
 * 落文 · 手势冲突优先级裁决（纯 JVM 状态机，可离线单测）。
 *
 * 优先级表（从高到低），对齐旧 ReadView.onTouchEvent 与 GestureRouter 既有不变式：
 *
 *  1. **边缘返回 / 系统手势**：系统返回手势区域（mandatory system gestures insets）内的事件先被
 *     返回通道消费，翻页 / 选词一概不抢（旧 ReadView.kt:334-347：底部返回 inset 内 ACTION 非 UP/CANCEL
 *     直接 return true）；硬件返回统一出口仍是 [ReaderShellHost.handleBack]。
 *  2. **文字选中**：已有选区（光标 / 高亮）时，拖动服务于选词，不进翻页委托（旧 ReadView.kt:421-422
 *     `selectedOnDown -> Unit`，465-469 抬起时仍交选词菜单）。
 *  3. **点中字**：未选中时点中非空白字符 → 出气泡 / 查词，优先于翻页（GestureRouter.kt:27-33 不变式）。
 *  4. **翻页**：以上都没命中才允许翻页；动画进行中翻页被门禁屏蔽（见 [PageTurnGate]）。
 *
 * 不变式：
 *  - 本件不持有 MotionEvent / View / Context，输入布尔与命中结论由宿主灌入；
 *  - 裁决结果互斥：一次手势只归一个出口；
 *  - 冲突输入（如动画位 stuck 但选中态并存）按表顺序取最高优先级出口，不在本层复位宿主标志。
 */

/** 手势最终出口（互斥）。 */
enum class GestureOutcome {
    /** 被系统边缘返回 / 返回键通道消费，页内不处理。 */
    ConsumedByBack,

    /** 被文字选中态消费（拖光标 / 保选区），不翻页。 */
    ConsumedBySelection,

    /** 动画进行中，本次手势被屏蔽（交 PageTurnGate 记 Animating）。 */
    ConsumedByAnimating,

    /** 点中字符：交出气泡 / 查词通道。 */
    ConsumedByCharHit,

    /** 空白处翻页。 */
    TurnPage,

    /** 其余：交宿主默认通道（底栏按钮自消费等）。 */
    Fallthrough,
}

/**
 * 手势裁决输入快照（宿主在分发前灌满；纯数据）。
 *
 * @param backActive 系统边缘返回 / 返回键已抢先消费本次手势。
 * @param textSelected 当前已有文字选区。
 * @param charHit 壳层字符探测命中；null 表示点在空白 / 图片外 / 行距留白。
 * @param animating 翻页动画进行中。
 * @param onBottomBar 触点是否落在底栏区域（底栏由 Compose 按钮自消费，不进翻页路由）。
 */
data class GestureInput(
    val backActive: Boolean,
    val textSelected: Boolean,
    val charHit: CharHit?,
    val animating: Boolean,
    val onBottomBar: Boolean,
) {
    companion object {
        /** 空态输入：未选中、未命中、非动画、非返回、非底栏。 */
        val IDLE = GestureInput(
            backActive = false,
            textSelected = false,
            charHit = null,
            animating = false,
            onBottomBar = false,
        )
    }
}

/** 手势优先级裁决器（无状态纯函数）。 */
object InkGesturePriority {

    /**
     * 按优先级表裁决一次触摸 / 点击手势归属。
     *
     * 裁决顺序：back → 底栏 → 选中 → 动画中 → 点中字 → 翻页。
     * 动画进行中即使点中字也不出气泡（对齐 GestureRouter.onLongPress / onTap 早返口径）。
     */
    fun resolve(input: GestureInput): GestureOutcome = when {
        input.backActive -> GestureOutcome.ConsumedByBack
        input.onBottomBar -> GestureOutcome.Fallthrough
        input.textSelected -> GestureOutcome.ConsumedBySelection
        input.animating -> GestureOutcome.ConsumedByAnimating
        input.charHit != null -> GestureOutcome.ConsumedByCharHit
        else -> GestureOutcome.TurnPage
    }
}

/**
 * 键翻页防抖口径（对齐旧 ReadBookActivity.keyPageDebounce，基线 ReadBookActivity.kt:1875-1898）。
 *
 * 旧实现：硬件键防抖窗口 600ms、鼠标滚轮 200ms；硬件键 leading（首击立即翻）、滚轮 trailing
 * （窗口结束再翻）。本对象只冻结窗口与首尾策略，真正的节流 / LeadingTrailing 执行由宿主调度器承担。
 */
object TurnDebouncePolicy {
    /** 硬件键翻页防抖窗口 ms。 */
    const val KEYBOARD_WINDOW_MILLIS = 600L

    /** 鼠标滚轮翻页防抖窗口 ms。 */
    const val WHEEL_WINDOW_MILLIS = 200L

    /** 取防抖窗口：鼠标滚轮用短窗，其余硬件键用长窗。 */
    fun windowMillis(fromMouseWheel: Boolean): Long =
        if (fromMouseWheel) WHEEL_WINDOW_MILLIS else KEYBOARD_WINDOW_MILLIS

    /** 首击是否立即放行：硬件键 leading=true，滚轮 trailing=false。 */
    fun leadingInvoke(fromMouseWheel: Boolean): Boolean = !fromMouseWheel
}
