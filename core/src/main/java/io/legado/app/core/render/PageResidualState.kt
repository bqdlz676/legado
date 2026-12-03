package io.legado.app.core.render

/**
 * 分页剩余高度与尾页判定 · 封闭状态模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「给定页高与若干块高序列，逐块贪心累加填页，出每页填充量、
 * 每页剩余高度，并对末页是否仍有可用余量下判定」的决策模型与状态 / 事件序列；不管分页
 * 窗口索引与预取区间（归 `core/index/IndexPageWindow`），不管多列块归属与列高拉平
 * （归 `core/compute/ColumnFlowBalance`），不管表格表头重复断行（归 [TablePageSplitter]），
 * 不管半屏开合交互阈值（归 `core/host/SheetHostContract`）。块内行数估算、字形度量、
 * 皮肤字号归上游断行 / 度量端口，本件只做高度累加与尾页判定。
 *
 * 〔单位口径〕格（一字身 = 1 格），与同域排版件同口径，不做 px / dp / sp 换算；块高由
 * 上游度量端口回填，本件不读字形。决策数据不可变，换页与拒绝均如实回报已落页与线索，
 * 不静默丢块、不静默降级。无法合法落位走封闭 sealed 分支，禁 `null` 兜底、禁默认值
 * 静默降级、禁空白态。
 *
 * 〔阈值集中〕块数上限、尾页可用余量比例、浮点容差全部收在 [PageResidualThresholds]，
 * 分支内不散落魔法数；取值依据见各常量 KDoc。
 */
object PageResidualThresholds {

    /**
     * 块数上限：一次度量的块序列超过此数视为规格越界，须上层拆章 / 放宽上限，不在内核
     * 静默裁块。
     *
     * 锚点：同域分页窗口件条目上沿 `core/src/main/java/io/legado/app/core/index/
     * IndexPageWindowState.kt:38` `PAGE_SIZE_MAX = 200`；块序列上沿对齐该口径，
     * 保持分页族规模档一致。
     */
    const val MAX_BLOCKS: Int = 200

    /**
     * 尾页可用余量下限比例：末页剩余高度 ≥ 页高 × 此比例判 [TailVerdict.TailWithMargin]，
     * 低于此比例判 [TailVerdict.TailExhausted]（尾页已无可用余量）。
     *
     * 锚点：半屏低段阈值 `core/src/main/java/io/legado/app/core/host/
     * SheetHostContract.kt:94` `DISMISS_THRESHOLD = 0.15f`；本件借用同一 0.15 比例
     * 作为「余量是否还能再容纳一个续排块 / 装饰位」的经验下沿，不另立比例档。
     */
    const val MIN_TAIL_MARGIN_FRACTION: Float = 0.15f

    /**
     * 浮点比较容差：块高累计误差约 1e-6，留此容差避免「恰好装满」被误判为超页。
     *
     * 锚点：同域表格分页件 `core/src/main/java/io/legado/app/core/render/
     * TablePageState.kt:46` `HEIGHT_EPSILON = 1e-6f`，容差口径对齐。
     */
    const val HEIGHT_EPSILON: Float = 1e-6f
}

/**
 * 已落位块记录（不可变纯数据；判定器只读它，不就地改字段）。
 *
 * @property blockIndex 块下标，与输入序列一致，从 0 起。
 * @property heightCells 块高（格，上游度量端口回填）。
 */
data class ResidualBlock(
    val blockIndex: Int,
    val heightCells: Float,
)

/**
 * 单页填充量与剩余高度记录（不可变）。
 *
 * @property pageIndex 页序号，从 0 起；换页依次递增。
 * @property blockIndices 本页落位块下标（升序，与输入序一致；不漏不重）。
 * @property occupiedCells 本页已占高（格，= 本页各块高之和）。
 * @property residualCells 本页剩余可装高（格，= 页高 − 已占高；成功路径非负）。
 */
data class PageResidualEntry(
    val pageIndex: Int,
    val blockIndices: List<Int>,
    val occupiedCells: Float,
    val residualCells: Float,
)

/** 拒绝原因码：输入几何 / 规模非法，或内部不变量被打破；不补默认块高、不补默认块数、不静默裁块。 */
enum class ResidualRejectReason {
    /** 页面可用高非正（≤ 0）：无版心高可排，属几何非法而非可回退项。 */
    PAGE_HEIGHT_NOT_POSITIVE,

    /** 块序列为空：无段落 / 表 / 图可度量，须上层先补章节正文后再排。 */
    EMPTY_BLOCKS,

    /** 单块高超过整页高：任一块高 > 整页可用高，单页容不下，须上层拆块 / 放宽版心。 */
    BLOCK_TALLER_THAN_PAGE,

    /** 块高非正（≤ 0）：占高测量口径非法，须上层回传 > 0 的块高。 */
    BLOCK_HEIGHT_NOT_POSITIVE,

    /** 块数超上限：块数 > [PageResidualThresholds.MAX_BLOCKS]，须上层拆章或放宽上限。 */
    BLOCK_LIMIT_EXCEEDED,

    /** 剩余高度为负：成功路径任一剩余高 < −容差，属内部累加不变量被打破，须上层复核度量口径。 */
    RESIDUAL_NEGATIVE,
}

/**
 * 尾页余量判定（封闭序）：末页是否还留有可用余量。
 *
 * 本判定只看剩余高度与下限比例，不决定是否换页；续排内容落新页还是挤在尾页归上层
 * 排版决策，本件只如实回报尾页余量状态。
 */
sealed class TailVerdict {

    /** 尾页仍有可用余量：剩余高度 ≥ 页高 × 下限比例，可再容纳续排块 / 装饰位。 */
    data object TailWithMargin : TailVerdict()

    /**
     * 尾页已无可用余量：剩余高度低于下限比例；上层不得再向尾页塞块，续排内容须起新页。
     *
     * @property residualCells 尾页实测剩余高度（格，非负）。
     */
    data class TailExhausted(val residualCells: Float) : TailVerdict()
}

/**
 * 分页剩余高度判定封闭状态集：度量完成 / 拒绝 两态互斥，覆盖「逐页累加 + 尾页判定」
 * 全部出口，禁 `null`。
 */
sealed class PageResidualState {

    /**
     * 度量完成：逐页填充量 / 剩余高度 + 尾页判定。
     *
     * @property pages 逐页记录，按页序排列；区间下标均回指输入块序。
     * @property tail 末页余量判定。
     * @property totalBlocks 输入总块数（原样带回）。
     */
    data class Measured(
        val pages: List<PageResidualEntry>,
        val tail: TailVerdict,
        val totalBlocks: Int,
    ) : PageResidualState()

    /**
     * 拒绝：输入非法或内部不变量被打破，携带原因码与实测取值；不补默认块高、不补默认
     * 块数、不静默降级。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值；含处置方向）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: ResidualRejectReason,
    ) : PageResidualState()
}

/** 状态机事件序列：按填页顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。 */
sealed class PageResidualEvent {

    /** 收到一次分页剩余高度度量请求。 */
    data class BlocksReceived(
        val blockHeights: List<Float>,
        val pageHeightCells: Float,
    ) : PageResidualEvent()

    /** 输入已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法维度说明。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : PageResidualEvent()

    /** 一页装定：记录页序号、本页块区间与已占 / 剩余高。 */
    data class PageFilled(val entry: PageResidualEntry) : PageResidualEvent()

    /** 尾页余量判定落定，携带判定结论。 */
    data class TailAssessed(val verdict: TailVerdict) : PageResidualEvent()

    /** 度量结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: PageResidualState) : PageResidualEvent()
}
