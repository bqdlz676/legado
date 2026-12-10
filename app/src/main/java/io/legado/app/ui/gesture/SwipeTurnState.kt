package io.legado.app.ui.gesture

/**
 * 阅读页滑动翻页方向判定状态契约（纯 Kotlin，零 android / androidx 依赖）。
 *
 * 为什么存在：阅读页 Compose / View 手势层各自算一遍起终点与速度，阈值口径会散落在视觉
 * 代码里；本件把「一次单指按下到抬起的两端点 + 时长 + 注入阈值」收口为一层纯判定类型面，
 * 裁决器 [SwipeTurnJudger] 只消费本件类型。类型面先钉死，后续接手势采集层或换阈值口径都
 * 不动结论族。本件不做 IO、不读时钟、不就地改写入参。
 *
 * 边界口径（六类，全部在类型层显式表达，禁 `null`、禁静默降级、禁空白态）：
 * 1. 位移为 0 / 起终点相同：起终点距离为零、坐标逐分量相等 →
 *    [SwipeTurnOutcome.CoincidentEndpoints]，不定向（两类几何上等价，同一静止态收口）；
 * 2. 位移为负：横向净位移为负属确定序方向（左滑），落 [SwipeTurnOutcome.ForwardTurn]，
 *    不作拒绝；符号口径见 [SwipeTurnDirection]；
 * 3. 持续时间为 0：时长毫秒等于 0 → [SwipeTurnOutcome.ZeroDuration]，先于速度折算拒入；
 * 4. 速度不可算：时长为负或坐标非有限，速度无法成立 → [SwipeTurnOutcome.VelocityUnavailable]；
 * 5. 起终点相同：并入第 1 类静止态，逐分量相等即命中；
 * 6. 阈值非法：距离 / 速度阈值非有限或取负值 → [SwipeTurnOutcome.InvalidThreshold]，
 *    原值保留备查，不静默改默认阈值。
 *
 * 方向为中性符号：横排 / 竖排左右镜像归接线层解释，本件不把左右写死。
 */

/**
 * 滑动主轴；NONE 用于静止 / 位移为零的未定向拖拽。
 */
enum class SwipeAxis {

    /** 横向主轴：|dx| ≥ |dy| 且位移非零。 */
    HORIZONTAL,

    /** 纵向主轴：|dy| > |dx| 且位移非零。 */
    VERTICAL,

    /** 位移为零，无主轴。 */
    NONE,
}

/**
 * 翻页方向中性符号；横排 / 竖排镜像归接线层解释。
 */
enum class SwipeTurnDirection {

    /** 前向：下一页。 */
    FORWARD,

    /** 后向：上一页。 */
    BACKWARD,

    /** 未定：位移 / 速度不足以定向。 */
    NEUTRAL,
}

/**
 * 单指端点采样（不可变纯数据；裁决器只读它，不就地改字段）。
 *
 * @param x 端点横坐标（视口像素，须有限；NaN / 无穷由拒入分支接住）
 * @param y 端点纵坐标（视口像素，须有限）
 */
data class SwipePoint(
    val x: Double,
    val y: Double,
)

/**
 * 滑动判定阈值（不可变；由接线层按版面注入，本件不内置平台尺寸口径）。
 *
 * @param distancePx 起终点直线距离达到此值才构成可翻页滑动（像素，须有限且 > 0）
 * @param velocityPerMs 距离不足距离阈值但平均速度达到此值仍构成滑动（px/ms，须有限且 ≥ 0）
 */
data class SwipeThreshold(
    val distancePx: Double,
    val velocityPerMs: Double,
)

/**
 * 判定留痕几何量：识别态与多数拒入态一律携带，接线层回放轨迹与单测断言位移 / 速度都靠它。
 *
 * @param start 起点（首个按下端点）
 * @param end 终点（抬起端点）
 * @param displacementX 横向净位移 = end.x - start.x，左滑为负
 * @param displacementY 纵向净位移 = end.y - start.y
 * @param distance 起终点直线距离（像素）
 * @param durationMillis 持续时长（毫秒）= 终点时刻 - 起点时刻；本件由入参显式传入
 * @param velocityPerMs 平均速度（px/ms）= distance / 时长；速度不可算时记 0.0，不除零
 * @param velocityComputable 速度是否可算；false 时 [velocityPerMs] 为占位 0.0，不得参与比较
 * @param axis 位移主轴，供接线层区分横向翻页与纵向拖拽
 * @param direction 中性翻页方向；未定向时为 [SwipeTurnDirection.NEUTRAL]
 */
data class SwipeResidue(
    val start: SwipePoint,
    val end: SwipePoint,
    val displacementX: Double,
    val displacementY: Double,
    val distance: Double,
    val durationMillis: Long,
    val velocityPerMs: Double,
    val velocityComputable: Boolean,
    val axis: SwipeAxis,
    val direction: SwipeTurnDirection,
)

/**
 * 滑动翻页封闭结论族：识别态 / 未过阈 / 纵向拖拽 / 六类边界态互斥；
 * 任何分支都不许返回 `null`，禁裸抛运行时异常。
 */
sealed interface SwipeTurnOutcome {

    /**
     * 翻下一页：横向左滑（dx < 0）且达滑动阈值；方向中性，镜像归接线层解释。
     *
     * @param residue 本次判定留痕几何量
     */
    data class ForwardTurn(val residue: SwipeResidue) : SwipeTurnOutcome

    /**
     * 翻上一页：横向右滑（dx > 0）且达滑动阈值。
     *
     * @param residue 本次判定留痕几何量
     */
    data class BackwardTurn(val residue: SwipeResidue) : SwipeTurnOutcome

    /**
     * 拖拽未过阈：距离与速度均未达阈值；确定序停留原页，不出翻页意图。
     *
     * @param residue 本次判定留痕几何量
     */
    data class BelowThreshold(val residue: SwipeResidue) : SwipeTurnOutcome

    /**
     * 纵向拖拽：主轴为纵向，本件不判卷轴滚动也不翻页，交接线层解释纵向通道。
     *
     * @param residue 本次判定留痕几何量
     */
    data class VerticalDrag(val residue: SwipeResidue) : SwipeTurnOutcome

    /**
     * 阈值非法：距离阈值 ≤ 0 / 非有限，或速度阈值 < 0 / 非有限；原值保留备查，不猜默认阈值。
     *
     * @param threshold 入参阈值原值（即便非法也整体带回，不置 `null`）
     * @param reason 非法原因短句，可直接展示给上层核对
     */
    data class InvalidThreshold(val threshold: SwipeThreshold, val reason: String) : SwipeTurnOutcome

    /**
     * 持续时间为 0：时长毫秒等于 0，速度折算无分母；先于几何方向判定拒入。
     *
     * @param durationMillis 入参时长原值（毫秒）
     * @param reason 非法原因短句
     */
    data class ZeroDuration(val durationMillis: Long, val reason: String) : SwipeTurnOutcome

    /**
     * 速度不可算：时长为负（时序倒流）或端点坐标非有限，平均速度无法成立；
     * 留痕内速度记占位 0.0 且 [SwipeResidue.velocityComputable] 为 false。
     *
     * @param reason 不可算原因短句
     * @param residue 已采到的几何留痕；不可算分量按占位口径回填
     */
    data class VelocityUnavailable(val reason: String, val residue: SwipeResidue) : SwipeTurnOutcome

    /**
     * 起终点相同（位移为 0）：起点与终点坐标逐分量相等，距离为零；属静止落点，
     * 不定向、不构成滑动，按未过阈停留处置。
     *
     * @param residue 本次判定留痕几何量
     */
    data class CoincidentEndpoints(val residue: SwipeResidue) : SwipeTurnOutcome
}
