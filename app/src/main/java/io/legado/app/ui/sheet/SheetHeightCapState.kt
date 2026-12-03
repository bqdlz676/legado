package io.legado.app.ui.sheet

/**
 * 落文 · 底部面板高度上限夹取与键盘避让 —— 纯 JVM 状态面（无平台 / 视图依赖，可直接跑单测）。
 *
 * 〔职责边界〕本件只回答三件事：
 *  1. 面板最大高度是否被「视口比例上限」夹住；
 *  2. 键盘顶起后，可用高度（视口高 − 键盘高）是否需要重算、避让偏移是多少；
 *  3. 内容不足时面板是否贴合内容高贴底，内容超出上限时是否压在上限内滚动。
 *
 * 本件不算面板开合 / 拖拽阈值（归 `core/host/SheetHostContract.kt` 与其 Reducer），不算表头吸顶
 * （归 [StickyHeaderJudger] / [StickyHeaderState]），不算卡片层级叠算（归 `core/host/card/`），
 * 不算页签居中（归 `ui/components/TabStripCenterResolver.kt`）；本件不碰这些域。
 *
 * 〔纯度口径〕视口高、内容高、键盘高全部由入参显式传入；本件不读 `WindowInsets`、不调平台 API，
 * 同一输入两次判定结论逐字段一致。非法输入一律落在封闭 [SheetHeightCapOutcome.Rejected] 分支，
 * 禁 `null` 返回、禁默认值兜底、禁静默降级。
 */

/** 状态机相位：尚未判定 → 判定中 → 已出合法结论 / 已拒绝。拒绝帧保留上一合法相位口径见 Fitter。 */
enum class SheetHeightCapPhase {

    /** 尚无一次判定。 */
    IDLE,

    /** 判定进行中（纯函数内同步完成，相位仅作状态面标记）。 */
    VALIDATING,

    /** 已出合法 [SheetHeightCapOutcome.Fitted] 结论。 */
    FITTED,

    /** 输入非法，走 [SheetHeightCapOutcome.Rejected]，未给降级高度。 */
    REJECTED,
}

/**
 * 拒绝原因码：六类边界各走封闭分支，不补默认高度、不补默认偏移、不静默降级。
 */
enum class SheetHeightCapRejectReason {

    /** 视口高为零 / 非正 / 非有限：没有可夹取的几何基准，属几何非法。 */
    VIEWPORT_HEIGHT_INVALID,

    /** 比例上限越界：不在 (0, 1] 内（含 NaN）；上限比例必须可乘出非零高度。 */
    CAP_FRACTION_OUT_OF_RANGE,

    /** 键盘高为负（或非有限）：键盘遮挡高度不可能小于 0。 */
    KEYBOARD_HEIGHT_NEGATIVE,

    /** 键盘高于视口：可用高度被顶穿为负，无合法面板高度可算。 */
    KEYBOARD_EXCEEDS_VIEWPORT,

    /** 内容高为零 / 非正 / 非有限：无内容可贴，拒绝出高度。 */
    CONTENT_HEIGHT_INVALID,
}

/**
 * 高度裁定输入请求（不可变；全部高度单位 px，由调用方折算后传入）。
 *
 * @property viewportHeightPx 视口可用高度（px）；必须有限且 > 0，非正走
 *   [SheetHeightCapRejectReason.VIEWPORT_HEIGHT_INVALID]。
 * @property contentHeightPx 内容总高（px）；必须有限且 > 0，非正走
 *   [SheetHeightCapRejectReason.CONTENT_HEIGHT_INVALID]。
 * @property keyboardHeightPx 当前键盘遮挡高度（px）；0 表示键盘未弹出；必须有限且 ≥ 0，
 *   负值走 [SheetHeightCapRejectReason.KEYBOARD_HEIGHT_NEGATIVE]，高于视口走
 *   [SheetHeightCapRejectReason.KEYBOARD_EXCEEDS_VIEWPORT]。
 * @property capFraction 面板最大高度占可用高度的比例上限；必须在 (0, 1]，越界走
 *   [SheetHeightCapRejectReason.CAP_FRACTION_OUT_OF_RANGE]。
 */
data class SheetHeightCapRequest(
    val viewportHeightPx: Float,
    val contentHeightPx: Float,
    val keyboardHeightPx: Float,
    val capFraction: Float,
)

/**
 * 裁定结论封闭集合：合法 [Fitted] 与四类非法拒绝一一对应；禁 null、禁静默降级、禁空白态。
 */
sealed interface SheetHeightCapOutcome {

    /**
     * 合法高度结论。
     *
     * @property availableHeightPx 键盘避让后的可用高度（px）= 视口高 − 键盘高；键盘未弹出时等于视口高。
     * @property capHeightPx 比例上限夹出的最大面板高（px）= 可用高 × 比例上限。
     * @property fittedHeightPx 最终面板高度（px）：内容不足时贴合内容高贴底，超出上限时压在 [capHeightPx]。
     * @property contentHugged true = 内容高 ≤ 上限，面板贴合内容高（贴底）；false = 内容超上限，压在上限内滚动。
     * @property keyboardAvoided true = 键盘高 > 比较容差，已按避让后可用高度重算；false = 键盘未弹出。
     */
    data class Fitted(
        val availableHeightPx: Float,
        val capHeightPx: Float,
        val fittedHeightPx: Float,
        val contentHugged: Boolean,
        val keyboardAvoided: Boolean,
    ) : SheetHeightCapOutcome

    /**
     * 拒绝：输入非法，不给降级高度 / 偏移。
     *
     * @property reason 拒绝原因码。
     * @property rawViewportPx 原始视口高（留痕，供调用方定位坏帧；不参与任何夹取计算）。
     */
    data class Rejected(
        val reason: SheetHeightCapRejectReason,
        val rawViewportPx: Float,
    ) : SheetHeightCapOutcome
}

/**
 * 判定常数：阈值 / 比例 / 容差锚既有件行号，不在本件另造魔法数。
 */
object SheetHeightCapTokens {

    /**
     * 面板最大高度占可用高度比例上限 0.60f。
     * 锚 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:102`
     * （`MAX_HEIGHT_FRACTION = 0.60f`，半屏 Sheet 最大高度占屏比例）；本件沿用同一半屏上限口径，
     * 仅把基准从整屏高换成键盘避让后的可用高。同文件 `:94` 的 0.15f 为低段关闭阈值、`:98` 的
     * 600f 为下甩速度阈值，二者与高度上限无关，本件不引用。
     */
    const val MAX_HEIGHT_FRACTION: Float = 0.60f

    /**
     * 浮点比较容差 1e-6f。
     * 锚 `app/src/main/java/io/legado/app/ui/sheet/StickyHeaderState.kt:145`
     * （`GEOMETRY_EPSILON = 1e-6f`，同包几何比较同口径）；内容高恰等于上限、键盘高恰等于 0
     * 等临界帧按此容差判定，避免末位浮点抖动误判。
     */
    const val COMPARE_EPSILON: Float = 1e-6f
}
