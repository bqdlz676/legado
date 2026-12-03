package io.legado.app.ui.main

/**
 * WB98 · 阅读进度条拖拽定位与吸附状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「拖动进度条 → 把总比例换算成章节下标 + 章内比例 → 松手按
 * 章节首尾吸附容差贴近边界」的生命周期快照与事件；拖拽中允许短暂越界，但越界值不
 * 写入阅读位置（写入归阅读页宿主）。不碰书架列表滚动锚点（归 WB36 ScrollAnchor*）、
 * 不裁多端进度冲突（归 core/shelf/ProgressArbiter），不画 Compose、不取平台时钟。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM
 * 单测内直接构造与断言。
 */

/**
 * 章节模型：下标、章名、占比权重。
 *
 * 权重为该章在全书长度中的相对占比（如字符码元数），非负；归一化由归约器完成，
 * 本件不做除零假设。章名仅作展示留痕，不参与换算与比较。
 *
 * @property index 章节下标（0-based，与章节表顺序一致）
 * @property title 章名（展示用，不参与定位比较）
 * @property weight 章节占比权重（≥ 0；整表权重全为 0 时归约器显式拒绝）
 */
data class SeekChapter(
    val index: Int,
    val title: String,
    val weight: Double,
)

/**
 * 吸附边界方向：松手落点贴近章节首或章节尾。
 */
enum class SnapBoundary {

    /** 贴近章节首（章内比例 ≈ 0）。 */
    HEAD,

    /** 贴近章节尾（章内比例 ≈ 1）。 */
    TAIL,
}

/**
 * 夹取方向：总比例越界时先夹到 [0, 1] 并回报，禁静默夹取。
 */
enum class SeekClampReason {

    /** 未越界：原值即落在 [0, 1] 内。 */
    NONE,

    /** 原值小于 0：夹到下界 0。 */
    BELOW_ZERO,

    /** 原值大于 1：夹到上界 1。 */
    ABOVE_ONE,
}

/**
 * 夹取回报：越界原值、夹取后值与方向；未越界方向为 [SeekClampReason.NONE]。
 *
 * 夹取不许静默：每条收敛分支都落到本回报的一个取值，供宿主落日志与回退展示。
 *
 * @property original 夹取前的原始总比例（越界值原样留痕）
 * @property clamped 夹取后总比例，落在 [0, 1] 内
 * @property reason 夹取方向码
 */
data class SeekClampReport(
    val original: Double,
    val clamped: Double,
    val reason: SeekClampReason,
)

/**
 * 拒绝原因：每条边界分支显式登记，禁 null 兜底、禁静默吞事件。
 *
 * 被拒绝的事件不写入定位快照；拒绝前状态随 [SeekDragState.Rejected] 原样保留。
 */
enum class SeekRejectReason {

    /** 总章节数为 0：没有可定位的章节。 */
    CHAPTER_COUNT_ZERO,

    /** 章节权重全为 0：无法按权重划分总比例区间。 */
    ALL_WEIGHTS_ZERO,

    /** 拖动比例非有限值（NaN / ±Inf）：无法夹取到 [0, 1]，不落定位态。 */
    RATIO_NOT_FINITE,
}

/**
 * 拖拽定位快照（sealed 五态）。
 *
 * 态族：无在拖 [Idle] → 拖拽中 [Dragging]（只携带总比例，不写阅读位置）→
 * 松手定位 [Located]（章节下标 + 章内比例）/ 边界吸附 [Snapped]；非法输入落
 * [Rejected] 并携带原因码与拒绝前快照。
 */
sealed class SeekDragState {

    /** 无在拖：初始态 / 拖拽取消后；不携带任何位置字段。 */
    object Idle : SeekDragState()

    /**
     * 拖拽中：手指按住进度条滑动的过渡态；只登记总比例，区间外的值原样留痕，
     * 夹取在松手定位时执行，拖拽中不写入阅读位置。
     *
     * @property totalRatio 拖拽总比例（归一化区间外的值原样留痕）
     */
    data class Dragging(val totalRatio: Double) : SeekDragState()

    /**
     * 已定位：松手后按章节权重换算出章节下标与章内比例，未贴近首尾吸附容差。
     *
     * @property chapterIndex 命中章节下标
     * @property chapterRatio 章内比例，落在 [0, 1] 内
     * @property totalRatio 用于定位的总比例（夹取后口径）
     * @property clamp 越界夹取回报；未越界方向为 [SeekClampReason.NONE]
     */
    data class Located(
        val chapterIndex: Int,
        val chapterRatio: Double,
        val totalRatio: Double,
        val clamp: SeekClampReport,
    ) : SeekDragState()

    /**
     * 已吸附章节边界：落点落在章节首 / 尾吸附容差内，松手贴近该边界。
     *
     * @property chapterIndex 吸附命中章节下标
     * @property boundary 吸附方向（章节首 / 章节尾）
     * @property totalRatio 用于定位的总比例（夹取后口径）
     * @property clamp 越界夹取回报；未越界方向为 [SeekClampReason.NONE]
     */
    data class Snapped(
        val chapterIndex: Int,
        val boundary: SnapBoundary,
        val totalRatio: Double,
        val clamp: SeekClampReport,
    ) : SeekDragState()

    /**
     * 拒绝：事件未通过校验，未写入定位快照。
     *
     * @property reason 拒绝原因码
     * @property stateBefore 拒绝前快照原样保留，便于改输入后直接重试
     */
    data class Rejected(
        val reason: SeekRejectReason,
        val stateBefore: SeekDragState,
    ) : SeekDragState()

    companion object {

        /**
         * 章节首尾吸附容差：章内比例距 0 或 1 不超过该值时，松手吸附到对应边界。
         *
         * 兜底取值（W21）：`docs/落文-规格切片/切片-09-阅读页竖排.md:7` 只给边缘
         * 朱砂进度线外观，未给拖拽吸附容差；`docs/落文-规格切片/切片-27-国学宇宙观层.md:205`
         * 节气盘「松手吸附最近节气刻度」亦无数字条目。取 0.02（全书长度的 2%）：
         * 过小易在边缘抖动回跳，过大把章内近处误吸到边界。
         */
        const val SNAP_TOLERANCE: Double = 0.02

        /**
         * 最小拖动步长：相邻两次上报总比例之差小于该值时，防抖保持上一状态，不刷新定位。
         *
         * 兜底取值（W21）：规格切片未给进度条拖拽步长 / 灵敏度条目；取 0.005
         * （全书长度的 0.5%），对齐触屏防抖动量级。临界相等（差 == 步长）放行，
         * 不算微抖。
         */
        const val MIN_DRAG_STEP: Double = 0.005

        /** 初始态：无在拖。 */
        val Initial: SeekDragState = Idle
    }
}

/**
 * 拖拽定位事件：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [SeekDragState]；事件分按下、滑动更新、松手定位、
 * 取消四组。归约规则见 [SeekDragMachine]，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface SeekDragEvent {

    /**
     * 按下开始拖拽：登记起始总比例，进拖拽中态。
     *
     * @param totalRatio 按下位置总比例
     * @param chapters 当前章节表（下标即章节下标；权重口径见 [SeekChapter.weight]）
     */
    data class DragStart(
        val totalRatio: Double,
        val chapters: List<SeekChapter>,
    ) : SeekDragEvent

    /**
     * 滑动更新：拖拽中连续上报总比例；步长小于 [SeekDragState.MIN_DRAG_STEP] 时
     * 防抖保持上一态，不刷新拖拽位置。
     *
     * @param totalRatio 最新总比例
     * @param chapters 当前章节表
     */
    data class DragUpdate(
        val totalRatio: Double,
        val chapters: List<SeekChapter>,
    ) : SeekDragEvent

    /**
     * 松手定位：按权重换算章节下标与章内比例；越界先夹到 [0, 1] 并回报；
     * 章内比例落在首尾吸附容差内时进吸附态。
     *
     * @param totalRatio 松手位置总比例
     * @param chapters 当前章节表
     */
    data class DragRelease(
        val totalRatio: Double,
        val chapters: List<SeekChapter>,
    ) : SeekDragEvent

    /** 拖拽取消：回到无在拖态，不产生定位结果。 */
    object DragCancel : SeekDragEvent
}
