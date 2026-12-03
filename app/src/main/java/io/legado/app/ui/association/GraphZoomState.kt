package io.legado.app.ui.association

/**
 * 关系图缩放档位与标签显隐状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：关系图随视口缩放从「远观结构 → 露出节点名 → 露出关系边标签」逐级放开标签，
 * 缩放比例须先落到离散档位，再由档位决定节点标签与边标签的显隐；比例在档界附近来回抖动时，
 * 降档要越过滞后带宽才生效，避免标签一帧显一帧隐。若用一个可变档位整数加两个显隐布尔，
 * 滞后带与拒绝原因会藏进可空字段；本件把每条出口钉成 sealed 分支，已定档 / 保持态携带档序号
 * 与当前比例，拒绝态携带原因码与说明，消费方按态穷尽分支，禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义档模型、三态、事件与集中阈值；区间定档、跨档滞后与拒绝判定见
 * [GraphZoomResolver]。节点标签避让排布见 [NodeLabelPlacer]（吃本件给出的显隐布尔后做框位
 * 避让），分组着色见 [NodeColorAssigner]，两者与本件正交、互不引用。
 */

// ─────────────────────────── 档位模型 ───────────────────────────

/**
 * 一个缩放档位：档序号 [index]、比例下界 [lowerBound]、节点标签开关 [showNodeLabel]、
 * 边标签开关 [showEdgeLabel]；档表按下界严格升序登记，区间为左闭右开。
 */
data class ZoomTier(
    /** 档序号：从 0 起按档表次序递增，供状态回带与上层比对，不参与区间计算。 */
    val index: Int,
    /** 比例下界：比例 ≥ 本下界即落入本档区间；档表内各档下界必须严格升序。 */
    val lowerBound: Double,
    /** 本档是否绘制节点标签（人物名）；false 时上层跳过节点名绘制。 */
    val showNodeLabel: Boolean,
    /** 本档是否绘制边标签（关系类型词）；false 时上层跳过关系边文字绘制。 */
    val showEdgeLabel: Boolean,
)

// ─────────────────────────── 原因码 ───────────────────────────

/** 档位求解拒绝原因码：与状态机拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class ZoomRejectReason {
    /** 输入比例为零、负值或非有限（NaN / ±Infinity），无档可落，未静默改写。 */
    SCALE_NON_POSITIVE,

    /** 档表为空：没有任何档位可归属，不出默认档兜底成空白态。 */
    EMPTY_TIER_TABLE,

    /** 档表下界非严格升序：区间方向无定义，相邻档次序无法判定，入口即拒。 */
    NON_ASCENDING_TABLE,

    /** 滞后带宽非法：必须落在 [0, 1)；负值会反转滞后方向，≥1 会把整档区间吞进保持带。 */
    INVALID_BAND,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 缩放档位集中阈值：魔法数只在此处出现一次，改口径只改本对象，求解器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object GraphZoomLimits {

    /**
     * 滞后带宽（相对当前档下界的比例）：降档时比例须跌破「当前档下界 × (1 − 带宽)」才降档，
     * 带内保持当前档。兜底：`docs/路线-D15-现代小说人物关系.md:143` 只定节点 / 边视觉色，
     * `:145` 只写「两指缩放」交互，规格切片未给标签显隐档位与滞后带宽条目；取 0.15
     * （15%）落在防抖常用 10%–20% 量级，既压住档界抖动，又不至于让降档迟钝。
     */
    const val HYSTERESIS_BAND: Double = 0.15

    /**
     * 默认档表（三档）。兜底：规格未给标签显隐档位表；下界量级对齐既有视口吸附档
     * `ZoomPanLimits.SNAP_LEVELS` 的 1.0 / 2.0 参考刻度，按「远观结构 → 节点名 → 关系边标签」
     * 逐级放开：0 档只看节点与连线，1 档露出人物名，2 档再露出关系类型词。
     */
    val DEFAULT_TIERS: List<ZoomTier> = listOf(
        ZoomTier(index = 0, lowerBound = 0.0, showNodeLabel = false, showEdgeLabel = false),
        ZoomTier(index = 1, lowerBound = 1.0, showNodeLabel = true, showEdgeLabel = false),
        ZoomTier(index = 2, lowerBound = 2.0, showNodeLabel = true, showEdgeLabel = true),
    )
}

// ─────────────────────────── 三态 ───────────────────────────

/** 档位求解状态机三态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。 */
sealed interface GraphZoomState {

    /**
     * 已定档：比例落入 [tier] 区间（或越过滞后带完成升 / 降档），[scale] 为本轮原始比例。
     *
     * @property tier 落定档位（携带档序号与两项标签显隐开关）。
     * @property scale 本轮输入比例，原样回带不改写。
     */
    data class Decided(
        val tier: ZoomTier,
        val scale: Double,
    ) : GraphZoomState

    /**
     * 保持：比例已跌入更低档区间，但尚未跌破当前档的滞后带，档不变；[currentTier] 为保持中的
     * 当前档，[scale] 为本轮原始比例。保持态必须显式回报当前档，禁静默并入已定档掩盖滞后。
     *
     * @property currentTier 保持不变的当前档。
     * @property scale 本轮输入比例，原样回带。
     */
    data class Kept(
        val currentTier: ZoomTier,
        val scale: Double,
    ) : GraphZoomState

    /**
     * 拒绝：比例非法 / 档表为空 / 档表非升序 / 带宽非法，未产出有效档位快照。
     *
     * @property reason 拒绝原因码。
     * @property detail 可展示的拒绝说明，带上非法比例或档表次序信息。
     */
    data class Rejected(
        val reason: ZoomRejectReason,
        val detail: String,
    ) : GraphZoomState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 档位状态机事件：提交一轮比例观测，可带当前档供滞后判定。 */
sealed interface GraphZoomEvent {

    /**
     * 比例观测：本轮视口比例 [scale]；[current] 为上一轮落定的档位，首轮观测传 null，
     * 求解器按首观察直接定档，不设滞后。
     *
     * @property scale 本轮视口缩放比例（正比例为有效输入）。
     * @property current 上一轮档位；null 表示首轮，无滞后参照。
     */
    data class Observe(
        val scale: Double,
        val current: ZoomTier?,
    ) : GraphZoomEvent
}
