package io.legado.app.core.host.spinecurve

/**
 * 弧形书架排布规格（纯整数几何，不做渲染）。
 *
 * 为什么半径与角度分开收：弧半径决定书架进深，起始角与展角决定书本沿弧的
 * 落点；缩放千分比由角度衰减得出，呈现层不反推几何。
 *
 * @param bookCount 沿弧陈列本数；合法 >=1
 * @param radius 弧半径整数像素；合法 >=1
 * @param startDeg 起始角整数度；越界由 Host 钳到 [-90, 90]
 * @param spreadDeg 整段弧展开角整数度；负值钳到 0
 */
data class SpinecurveSpec(
    val bookCount: Int,
    val radius: Int,
    val startDeg: Int,
    val spreadDeg: Int,
)

/**
 * 弧上单本落点只读快照。
 *
 * @param index 书序序号（0 起）
 * @param angleDeg 本槽相对弧心的角度整数度，钳在 [-90, 90]
 * @param scalePermille 缩放千分比，0..1000；正中为 1000，越偏越小
 * @param dx 相对弧心的水平偏移整数像素（整数三角近似表换算）
 * @param dy 相对弧心的竖直偏移整数像素（整数三角近似表换算）
 */
data class SpinecurveSlot(
    val index: Int,
    val angleDeg: Int,
    val scalePermille: Int,
    val dx: Int,
    val dy: Int,
)

/**
 * 弧形排布只读快照。
 *
 * @param bookCount 实际参与排布的本数
 * @param radius 弧半径整数像素
 * @param startDeg 实际采用的起始角
 * @param slots 逐本落点序列，顺序与书序一致
 * @param reason 判定说明；正常通过为空串，不用 null 兜底
 */
data class SpinecurveState(
    val bookCount: Int,
    val radius: Int,
    val startDeg: Int,
    val slots: List<SpinecurveSlot>,
    val reason: String,
)

/**
 * 弧形排布事件封闭集合。
 *
 * 呈现层只把「进入弧架 / 复位」翻译成这些事件；角度、缩放与偏移
 * 口径全部收口在 [SpinecurveHost]，外部不得就地改快照。
 */
sealed interface SpinecurveEvent {

    /** 按规格沿弧排布一次；nowMs 为注入的时间戳，Host 不读系统钟。 */
    data class Layout(
        val bookCount: Int,
        val radius: Int,
        val startDeg: Int,
        val spreadDeg: Int,
        val nowMs: Long,
    ) : SpinecurveEvent

    /** 复位：清空排布结果；累计统计不清零。 */
    data object Reset : SpinecurveEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class SpinecurveMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SpinecurveStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
