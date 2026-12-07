package io.legado.app.ui.highlight

/**
 * 高亮选区两端手柄调整状态机：纯函数、零平台依赖，只做拖动落点裁决、越界交换、边界钳回
 * 与最小长度保护。
 *
 * 为什么存在：阅读页拖动手柄改选区，必须把「两端越界自动交换 / 触文本首尾钳回 / 选区不得缩成
 * 空 / 负位与超长度拒绝 / 抬手回静止 / 同位置幂等 / 连续拖动累积」收敛到一处可单测的纯逻辑；
 * 本对象不持有可变状态，同一输入重复调用逐字段一致，触摸采样、线程调度与 UI 反馈由外层接线。
 *
 * 区间口径：半开区间 [start, end)，字符偏移 0 起始；合法选区满足 0 ≤ start < end ≤ textLength。
 * 阈值集中在本文件常量区，散落在消费方的魔法数视为越界。
 */
object SelectionHandleMachine {

    /**
     * 选区最小长度（码元）。
     *
     * 兜底取值：规格切片未单列选区最小长度（全文检索「选区 / 手柄 / 码元 / 拖选」零命中）；
     * 半开区间至少容纳一个码元才能构成可落档选区，空选区与 WB01
     * `app/src/main/java/io/legado/app/ui/highlight/HighlightSpanResolver.kt` 的零长度拒绝口径一致，
     * 故锚定 1 码元；若规格切片后续补入选区长度口径，只改本常量一处。
     */
    const val MIN_SELECTION_LENGTH: Int = 1

    /**
     * 构造初始静止选区；先做区间合法性校验，非法输入落 [HandleState.Rejected]，不出默认区间。
     *
     * @param start 区间下界（含）。
     * @param end 区间上界（不含）。
     * @param textLength 本章正文长度。
     * @return [HandleState.Idle] 或 [HandleState.Rejected]。
     */
    fun idle(start: Int, end: Int, textLength: Int): HandleState {
        validateRange(start, end, textLength)?.let { return it }
        return HandleState.Idle(start = start, end = end, textLength = textLength)
    }

    /**
     * 按下某只手柄进入拖动；落点裁决口径与 [move] 一致。
     *
     * @param current 当前状态；[HandleState.Rejected] 不再被后续拖动改写。
     * @param handle 被按下的手柄。
     * @param position 落点偏移。
     */
    fun startDrag(current: HandleState, handle: SelectionHandle, position: Int): HandleState =
        applyDrag(current, handle, position)

    /**
     * 拖动中移动手柄到新位置；以当前状态携带的区间为基准连续累积，同位置重复拖动结果幂等。
     *
     * @param current 当前状态（通常为 [HandleState.Dragging] / [HandleState.Swapped] /
     * [HandleState.ClampedBack] / [HandleState.Idle]）。
     * @param handle 被移动的手柄。
     * @param position 新落点偏移。
     */
    fun move(current: HandleState, handle: SelectionHandle, position: Int): HandleState =
        applyDrag(current, handle, position)

    /**
     * 抬手结束拖动：把拖动中 / 交换 / 钳回的区间收敛回 [HandleState.Idle]；拒绝态保持不变。
     */
    fun endDrag(current: HandleState): HandleState = when (current) {
        is HandleState.Idle -> current

        is HandleState.Dragging -> HandleState.Idle(
            start = current.start,
            end = current.end,
            textLength = current.textLength,
        )

        is HandleState.Swapped -> HandleState.Idle(
            start = current.start,
            end = current.end,
            textLength = current.textLength,
        )

        is HandleState.ClampedBack -> HandleState.Idle(
            start = current.start,
            end = current.end,
            textLength = current.textLength,
        )

        is HandleState.Rejected -> current
    }

    /**
     * 事件归约：把手势事件归一为状态迁移；拖动事件走落点裁决，抬手事件回静止。
     *
     * @param event 归一后的输入事件。
     * @param current 当前状态。
     */
    fun reduce(event: HandleEvent, current: HandleState): HandleState = when (event) {
        is HandleEvent.DragStart -> startDrag(current, event.handle, event.position)
        is HandleEvent.DragMove -> move(current, event.handle, event.position)
        HandleEvent.DragEnd -> endDrag(current)
    }

    /** 落点裁决主流程：先做坐标闸，再按手柄分交换 / 钳回 / 普通拖动。 */
    private fun applyDrag(
        current: HandleState,
        handle: SelectionHandle,
        position: Int,
    ): HandleState {
        val (start, end, textLength) = rangeOf(current) ?: return current

        if (position < 0) {
            return HandleState.Rejected(
                HandleRejectReason.NEGATIVE_POSITION,
                "落点 $position 为负偏移，正文下标须 ≥ 0"
            )
        }
        if (position > textLength) {
            return HandleState.Rejected(
                HandleRejectReason.POSITION_OUT_OF_RANGE,
                "落点 $position 超出正文长度 $textLength"
            )
        }

        return when (handle) {
            SelectionHandle.START -> dragStartHandle(start, end, textLength, position)
            SelectionHandle.END -> dragEndHandle(start, end, textLength, position)
        }
    }

    /** 起点柄拖动：越过终点交换；贴终点最小长度钳回；贴首边界钳回；其余进拖动中态。 */
    private fun dragStartHandle(
        start: Int,
        end: Int,
        textLength: Int,
        position: Int,
    ): HandleState {
        if (position > end) {
            return HandleState.Swapped(
                start = end,
                end = position,
                textLength = textLength,
                activeHandle = SelectionHandle.START,
            )
        }
        if (position == end) {
            val clampedStart = (end - MIN_SELECTION_LENGTH).coerceAtLeast(0)
            return HandleState.ClampedBack(
                start = clampedStart,
                end = end,
                textLength = textLength,
                clampedHandle = SelectionHandle.START,
                kind = ClampKind.MIN_LENGTH,
                requestedPosition = position,
                clampedPosition = clampedStart,
            )
        }
        if (position == 0) {
            return HandleState.ClampedBack(
                start = 0,
                end = end,
                textLength = textLength,
                clampedHandle = SelectionHandle.START,
                kind = ClampKind.HEAD,
                requestedPosition = position,
                clampedPosition = 0,
            )
        }
        return HandleState.Dragging(
            handle = SelectionHandle.START,
            start = position,
            end = end,
            draftPosition = position,
            textLength = textLength,
        )
    }

    /** 终点柄拖动：越过起点交换；贴起点最小长度钳回；贴尾边界钳回；其余进拖动中态。 */
    private fun dragEndHandle(
        start: Int,
        end: Int,
        textLength: Int,
        position: Int,
    ): HandleState {
        if (position < start) {
            return HandleState.Swapped(
                start = position,
                end = start,
                textLength = textLength,
                activeHandle = SelectionHandle.END,
            )
        }
        if (position == start) {
            val clampedEnd = (start + MIN_SELECTION_LENGTH).coerceAtMost(textLength)
            return HandleState.ClampedBack(
                start = start,
                end = clampedEnd,
                textLength = textLength,
                clampedHandle = SelectionHandle.END,
                kind = ClampKind.MIN_LENGTH,
                requestedPosition = position,
                clampedPosition = clampedEnd,
            )
        }
        if (position == textLength) {
            return HandleState.ClampedBack(
                start = start,
                end = textLength,
                textLength = textLength,
                clampedHandle = SelectionHandle.END,
                kind = ClampKind.TAIL,
                requestedPosition = position,
                clampedPosition = textLength,
            )
        }
        return HandleState.Dragging(
            handle = SelectionHandle.END,
            start = start,
            end = position,
            draftPosition = position,
            textLength = textLength,
        )
    }

    /** 从状态中提取当前区间；拒绝态无区间，返回 null 由调用方保持拒绝不变。 */
    private fun rangeOf(state: HandleState): Triple<Int, Int, Int>? = when (state) {
        is HandleState.Idle -> Triple(state.start, state.end, state.textLength)
        is HandleState.Dragging -> Triple(state.start, state.end, state.textLength)
        is HandleState.Swapped -> Triple(state.start, state.end, state.textLength)
        is HandleState.ClampedBack -> Triple(state.start, state.end, state.textLength)
        is HandleState.Rejected -> null
    }

    /** 初始区间合法性校验：负位、超长度、零长度各落对应拒绝原因；合法返回 null。 */
    private fun validateRange(start: Int, end: Int, textLength: Int): HandleState.Rejected? {
        if (textLength < 0 || start < 0 || end < 0) {
            return HandleState.Rejected(
                HandleRejectReason.NEGATIVE_POSITION,
                "选区 [$start, $end) 或正文长度 $textLength 含负值"
            )
        }
        if (start > textLength || end > textLength) {
            return HandleState.Rejected(
                HandleRejectReason.POSITION_OUT_OF_RANGE,
                "选区 [$start, $end) 超出正文长度 $textLength"
            )
        }
        if (start >= end) {
            return HandleState.Rejected(
                HandleRejectReason.ZERO_LENGTH_SELECTION,
                "选区 [$start, $end) 长度为 0，小于最小长度 $MIN_SELECTION_LENGTH 码元"
            )
        }
        return null
    }
}
