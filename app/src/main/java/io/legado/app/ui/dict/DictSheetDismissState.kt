package io.legado.app.ui.dict

/**
 * 词典查词面板下拉手势关闭 / 回弹判决的输入快照、sealed 状态、事件与集中阈值
 * （纯 Kotlin，不碰 MotionEvent、Compose 与任何平台视图类型）。
 *
 * 为什么存在：查词面板跟手下拉时，松手一刻要在「关闭 / 回弹到顶 / 回弹到中间高度」之间给出
 * 确定判决；面板高度非正、位移越界、速度非法、中间高度越界、位移与速度方向冲突双低这些
 * 边界若用布尔加可空字段承载，会藏进默认值兜底。本件把每个出口钉成 sealed 分支，消费方
 * 按态穷尽分支，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义输入、状态、事件与阈值；判决规则见 [DictSheetDismissDecider]。
 * 手势采样（位移累加、速度计算）归上层宿主层，本件不读取 [android.view.MotionEvent]。
 */

/**
 * 上一次定格位置：面板弹起后的停靠档；回弹目标按本档回到对应锚点。
 */
enum class DictSheetDismissAnchor {
    /** 顶档：面板完全展开，回弹目标为面板满高。 */
    TOP,

    /** 中间档：面板停靠在中间高度，回弹目标为中间高度。 */
    MIDDLE,
}

/**
 * 判决出口类别：关闭或回弹到哪一档；只描述去向，不携带动画参数。
 */
enum class DictSheetDismissVerdict {
    /** 关闭：面板落下离场，目标位置 0。 */
    CLOSE,

    /** 回弹到顶档：面板回到满高。 */
    SNAP_TOP,

    /** 回弹到中间档：面板回到中间高度。 */
    SNAP_MIDDLE,
}

/**
 * 拒绝原因码：与 [DictSheetDismissState.Rejected] 分支一一对应，供上层按码分支提示，
 * 不靠匹配字符串猜状态。
 */
enum class DictSheetDismissReasonCode {
    /** 面板高度非正：高度 ≤ 0，无法换算位移比例，显式拒绝。 */
    HEIGHT_NON_POSITIVE,

    /** 位移超面板高度：累计下拉位移 > 面板高度，属采样越界，显式拒绝。 */
    DISPLACEMENT_OUT_OF_RANGE,

    /** 速度为负：速度域约定向下为正，负值属方向非法，显式拒绝。 */
    VELOCITY_NEGATIVE,

    /** 速度超上限：速度高于 [DictSheetDismissPolicy.VELOCITY_UPPER_PX_PER_SEC]，按读数饱和 / 非法拒绝。 */
    VELOCITY_OUT_OF_RANGE,

    /** 中间高度越界：中间高度不在 (0, 面板高度) 合法开区间内，显式拒绝。 */
    MIDDLE_HEIGHT_OUT_OF_RANGE,

    /** 方向冲突且双低：位移与速度异号，且位移比例、速度均低于阈值；携两个度量留痕。 */
    DIRECTION_CONFLICT_LOW_BOTH,
}

/**
 * 松手一刻的输入快照：只携判决所需纯数值，不挂事件对象、视图对象或词典源引用。
 *
 * @property displacementPx 累计下拉位移（px）；下拉关闭方向为正，反向拖拽为负
 * @property liftVelocityPxPerSec 抬手速度（px/s）；正值向下，速度域约定 [0, 上限]
 * @property panelHeightPx 面板当前满高（px）；位移比例以它为分母
 * @property pinnedAnchor 上一次定格位置；回弹目标按本档选取
 * @property middleHeightPx 中间档停靠高度（px）；供合法区间校验与回弹目标取值
 */
data class DictSheetDismissGesture(
    val displacementPx: Double,
    val liftVelocityPxPerSec: Double,
    val panelHeightPx: Double,
    val pinnedAnchor: DictSheetDismissAnchor,
    val middleHeightPx: Double,
)

/**
 * 手势关闭判决集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object DictSheetDismissPolicy {

    /**
     * 位移阈值比例：累计位移 / 面板高度 ≥ 本比例，慢推判定关闭。
     * 锚 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
     * `Contract.DISMISS_THRESHOLD = 0.15f`；该常量组件侧语义为「剩余高度比例」，本件为
     * 位移侧镜像同值，避免关闭比例在词典面板域另造第二套口径（W22 分域见交接报告）。
     */
    const val DISMISS_RATIO: Double = 0.15

    /**
     * 速度下限（px/s）：抬手速度严格大于本值即视为快甩，位移不足也关闭（速度优先于位移）。
     * 锚 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:98`
     * `Contract.DISMISS_VELOCITY_PX_PER_SEC = 600f`；判据沿用严格 `>` 口径，恰等于下限
     * 不算快甩（Q-755 M-2 补明：等于阈值不达标）。
     */
    const val VELOCITY_LOWER_PX_PER_SEC: Double = 600.0

    /**
     * 速度上限（px/s）：超过本值按速度计饱和 / 非法读数显式拒绝，不据此关闭也不回弹。
     * 兜底取值：`docs/落文-规格切片/切片-15-全局动效铁律.md:7` 仅给动效时长（点触反馈
     * 120ms、遮罩淡入淡出 200ms、Sheet 弹起 250ms），`docs/落文-设计规格.md` 与 core
     * 契约均无速度上限条文；取 6000 px/s 一档——常见触摸轨迹速度计饱和读数通常在数千
     * px/s，超此数多为采样异常，B 段按真机样本复核后回改本常量。
     */
    const val VELOCITY_UPPER_PX_PER_SEC: Double = 6000.0
}

/**
 * 手势判决状态（sealed 二态：已判决 / 拒绝；调用方按分支穷尽，禁 `null` 兜底）。
 */
sealed interface DictSheetDismissState {

    /** 触发本次判决的输入快照；拒绝态同样原样回带，供留痕与复算。 */
    val gesture: DictSheetDismissGesture

    /**
     * 已判决：输入合法且通过各闸，给出去向类别与目标位置（px）。
     *
     * @property gesture 输入快照
     * @property verdict 判决去向
     * @property targetPositionPx 回弹 / 关闭目标位置；关闭为 0，回弹为对应锚点高度
     */
    data class Decided(
        override val gesture: DictSheetDismissGesture,
        val verdict: DictSheetDismissVerdict,
        val targetPositionPx: Double,
    ) : DictSheetDismissState

    /**
     * 拒绝：输入非法或方向冲突双低；不显式判回弹、不静默关闭，原因码与两个度量原样回带。
     *
     * @property gesture 输入快照（位移与速度两度量随快照留痕）
     * @property reasonCode 拒绝类别
     * @property reason 可展示的拒绝说明，带上触发数值与阈值口径
     */
    data class Rejected(
        override val gesture: DictSheetDismissGesture,
        val reasonCode: DictSheetDismissReasonCode,
        val reason: String,
    ) : DictSheetDismissState
}

/**
 * 手势判决事件（sealed 一类：松手判决）；状态机只消费这一封闭集合，复位由宿主层另管。
 */
sealed interface DictSheetDismissEvent {

    /**
     * 松手判决：携带松手一刻输入快照，交 [DictSheetDismissDecider] 产出判决状态。
     *
     * @property gesture 输入快照
     */
    data class ReleaseGesture(val gesture: DictSheetDismissGesture) : DictSheetDismissEvent
}
