package io.legado.app.ui.screenshot

/**
 * 长截图分段拼接的段模型、拒绝原因码、集中阈值与 sealed 裁决出口
 * （纯 Kotlin，不碰平台、视图类型、位图与 IO）。
 *
 * 为什么存在：长截图由多次滚动截得的若干段上下叠接而成，接线前必须先回答「这些段
 * 能不能拼成一张长图、按什么顺序拼、拼完有效高度是多少」。若用可空列表加布尔标志
 * 承载，空段表、负重叠、重叠吃光段高、序号跳号 / 重号、段高不齐、高度溢出这些边界
 * 会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态穷尽，不读成 `null`
 * 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、原因码、阈值与出口类型；段表 × 重叠像素 → 拼接顺序与
 * 有效高度合计的裁决规则见 [ScreenshotStitchPlanner]。本件不读图片、不解码位图、
 * 不做像素比对；实际叠图绘制与落盘由后置接线层完成。
 */

/**
 * 单个截图段：只带序号与段高，不携带位图句柄与滚动坐标。
 *
 * @property order 段序号；合法序列须为从 0 起连续不重号的整数
 * @property height 段高（像素，Int，必须为正）
 */
data class ScreenshotSegment(
    val order: Int,
    val height: Int,
)

/**
 * 拼接拒绝原因码：与 [ScreenshotStitchDecision.Rejected] 分支一一对应，
 * 供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class StitchRejectReason {

    /** 段列表为空：段数为 0，无段可拼，拒绝拼接。 */
    EMPTY_SEGMENTS,

    /** 重叠像素为负：叠接回退量不能小于 0。 */
    NEGATIVE_OVERLAP,

    /** 段高非正：段高必须为正像素，0 与负值不是合法段口径。 */
    INVALID_SEGMENT_HEIGHT,

    /** 序号跳号 / 重号：排序后序号不等于 0,1,…,n-1，缺段或同号重复，拒绝拼接。 */
    GAPPED_SEQUENCE,

    /** 段高不一致：各段段高不齐，无法按统一重叠量叠接。 */
    UNIFORM_HEIGHT_MISMATCH,

    /** 重叠达到 / 超过段高：下一段贡献不出新像素，叠接口径不成立。 */
    OVERLAP_EXCEEDS_HEIGHT,

    /** 有效高度合计溢出：累计高度超出预算上限（或 Long 承载上限），不截断不静默降级。 */
    TOTAL_HEIGHT_OVERFLOW,
}

/**
 * 长截图拼接集中阈值：高度预算上限只在此处出现一次，改口径只改本对象，
 * 不在规划器与调用方散落魔法数。
 */
object ScreenshotStitchLimits {

    /**
     * 有效高度合计预算上限（像素，Long）。
     *
     * 兜底口径：规格切片与既有截图基建件均无长截图总高上限条文（已 grep
     * 「长截图 / 拼接 / 重叠像素 / 分段序号」规格目录，无命中）；取 1,000,000 像素
     * （约千屏量级），作为溢出护栏，防止累计高度在极端输入下逼近 Long 承载上限。
     * 真实长截图高度上限待接线层 / 规格单回填此处并改单测夹具。
     */
    const val MAX_EFFECTIVE_HEIGHT: Long = 1_000_000L
}

/**
 * 拼接裁决状态机全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface ScreenshotStitchDecision {

    /**
     * 可拼接：段表连续、段高一致、重叠量合法且合计高度在预算内，给出拼接顺序与有效高度。
     *
     * @property segmentCount 段数（原样回带）
     * @property segmentHeight 统一段高（像素，Int）
     * @property overlap 相邻两段忽略的重叠像素（Int，原样回带）
     * @property orderedOrders 按序号升序的段序号序列，即拼接自上而下的顺序
     * @property totalEffectiveHeight 有效高度合计（Long，首段全高，其后每段扣除重叠量）
     */
    data class Accepted(
        val segmentCount: Int,
        val segmentHeight: Int,
        val overlap: Int,
        val orderedOrders: List<Int>,
        val totalEffectiveHeight: Long,
    ) : ScreenshotStitchDecision

    /**
     * 拒绝：输入校验未过，不进入任何拼接分支；裁决层不改动入参段表。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中哪一道闸与口径
     */
    data class Rejected(
        val reason: StitchRejectReason,
        val message: String,
    ) : ScreenshotStitchDecision
}
