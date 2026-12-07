package io.legado.app.ui.highlight

/**
 * 被拖动的选区手柄：区间下界一侧的起点柄，与上界一侧的终点柄。
 *
 * 为什么存在：选区两端各挂一个可拖手柄，手势层只需把「哪一端被拖 + 新位置」归一到本枚举，
 * 状态机不读触摸坐标与视图对象；两端手柄在越过彼此时自动交换归属，见 [SelectionHandleMachine]。
 */
enum class SelectionHandle {

    /** 起点柄：对应半开区间 [start, end) 的下界侧。 */
    START,

    /** 终点柄：对应半开区间 [start, end) 的上界侧。 */
    END,
}

/** 手柄调整被拒绝的原因；每个分支对应一类显式边界，禁 null、禁静默降级兜底。 */
enum class HandleRejectReason {

    /** 拖动位置或选区端点为负偏移；负下标在正文下标体系内不存在。 */
    NEGATIVE_POSITION,

    /** 拖动位置或选区端点超出本章正文长度；上界不得越过 [textLength]。 */
    POSITION_OUT_OF_RANGE,

    /** 选区长度为 0（起 == 止）；空选区无法落档，最小长度口径见 [SelectionHandleMachine.MIN_SELECTION_LENGTH]。 */
    ZERO_LENGTH_SELECTION,
}

/** 钳回归类：触文本首边界、触文本尾边界，或被最小长度限制挡回。 */
enum class ClampKind {

    /** 起点柄被钳回文本首边界（下标 0），不能再向左出界。 */
    HEAD,

    /** 终点柄被钳回文本尾边界（下标等于正文长度），不能再向右出界。 */
    TAIL,

    /** 选区被最小长度 1 码元限制挡回，避免缩成空选区。 */
    MIN_LENGTH,
}

/**
 * 选区模型：半开区间 [start, end)，字符偏移 0 起始；[textLength] 为本章正文长度。
 *
 * 为什么存在：起止偏移与正文长度必须钉在同一不可变结构上传递，避免长度散落在 ViewModel
 * 字段里、拖动中被改出一致；本结构只描述坐标，不含档位、文本片段与视图渲染决策。
 *
 * @property start 区间下界（含），字符偏移。
 * @property end 区间上界（不含），半开区间。
 * @property textLength 本章正文长度；合法区间满足 0 ≤ start < end ≤ textLength。
 */
data class SelectionRange(
    val start: Int,
    val end: Int,
    val textLength: Int,
)

/**
 * 手柄调整状态机的输入事件；手势层把指针按下、移动、抬手归一成事件后交给机器收敛，
 * 机器本身不监听触摸事件、不持有可变状态。
 */
sealed interface HandleEvent {

    /** 按下某只手柄并落到起点位置；机器据此进入拖动中态。 */
    data class DragStart(
        /** 被按下的手柄。 */
        val handle: SelectionHandle,
        /** 本次落点偏移；越界由机器拒绝或钳回。 */
        val position: Int,
    ) : HandleEvent

    /** 拖动中移动某只手柄到新位置；位置在当前选区上连续累积。 */
    data class DragMove(
        /** 被移动的手柄。 */
        val handle: SelectionHandle,
        /** 新落点偏移。 */
        val position: Int,
    ) : HandleEvent

    /** 抬手结束拖动；机器把当前区间收敛回静止态。 */
    object DragEnd : HandleEvent
}

/**
 * 高亮选区两端手柄调整状态机的全部状态；消费方必须穷尽分支，禁漏分支后回退默认值。
 *
 * 生命周期：[Idle] →（[HandleEvent.DragStart] / [HandleEvent.DragMove]）→ [Dragging] /
 * [Swapped] / [ClampedBack] →（[HandleEvent.DragEnd]）→ [Idle]；任一非法输入落 [Rejected]，
 * 不改变既有选区坐标。
 */
sealed interface HandleState {

    /** 静止：未在拖动，选区为合法半开区间 [start, end)。 */
    data class Idle(
        /** 区间下界（含）。 */
        val start: Int,
        /** 区间上界（不含）。 */
        val end: Int,
        /** 本章正文长度。 */
        val textLength: Int,
    ) : HandleState

    /** 拖动中：某只手柄正被拖到 [draftPosition]，选区其余端点保持不动。 */
    data class Dragging(
        /** 正在被拖动的手柄。 */
        val handle: SelectionHandle,
        /** 当前区间下界（含）。 */
        val start: Int,
        /** 当前区间上界（不含）。 */
        val end: Int,
        /** 本次拖动落点偏移。 */
        val draftPosition: Int,
        /** 本章正文长度。 */
        val textLength: Int,
    ) : HandleState

    /** 已交换：被拖手柄越过另一端，起止已自动换位；[activeHandle] 记录原本被拖的手柄。 */
    data class Swapped(
        /** 交换后区间下界（含）。 */
        val start: Int,
        /** 交换后区间上界（不含）。 */
        val end: Int,
        /** 本章正文长度。 */
        val textLength: Int,
        /** 触发交换的手柄；交换后它落在对侧。 */
        val activeHandle: SelectionHandle,
    ) : HandleState

    /** 触边界钳回：手柄被文本首 / 尾边界或最小长度限制挡回，携带钳后位置与原始请求位置。 */
    data class ClampedBack(
        /** 当前区间下界（含）。 */
        val start: Int,
        /** 当前区间上界（不含）。 */
        val end: Int,
        /** 本章正文长度。 */
        val textLength: Int,
        /** 被钳回的手柄。 */
        val clampedHandle: SelectionHandle,
        /** 钳回归类：首边界 / 尾边界 / 最小长度。 */
        val kind: ClampKind,
        /** 钳回前请求的原始落点。 */
        val requestedPosition: Int,
        /** 钳回后的实际落点。 */
        val clampedPosition: Int,
    ) : HandleState

    /** 拒绝：位置或选区边界异常，带原因与人读明细；既有选区不被改写，不回退默认区间。 */
    data class Rejected(
        /** 失败归类。 */
        val reason: HandleRejectReason,
        /** 人读明细，记录失败时的具体取值，供提示与日志。 */
        val detail: String,
    ) : HandleState
}
