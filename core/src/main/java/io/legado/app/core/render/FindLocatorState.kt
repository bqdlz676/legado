package io.legado.app.core.render

/**
 * 页内搜索结果定位状态机模型（纯 JVM、确定性规则；零平台依赖、零绘制、零 I/O）。
 *
 * 〔职责划界〕本件只描述「把正文命中字符区间映射成行号与页内竖直偏移、上一处 / 下一处游标
 * 推进、越界环绕口径」的决策模型与状态 / 事件序列；不做高亮着色、不做文本归一、不折行、
 * 不分页、不读字形度量。检索召回与排序归 `core/search/SearchRecallRanker`，命中片段切取
 * 归 `core/search/HitSnippetCutter`，表格跨页分页归 [TablePageSplitter]，书签跨拓扑重定位归
 * `core/compute/BookmarkRelocator`；本件只在「单页内行布局上的命中游标定位」这一专题出
 * 决策数据，实际 sp→px 密度换算与上屏滚动由后置接线层另单消费。
 *
 * 〔偏移口径〕命中偏移与行偏移一律为字符偏移（0 起始，半开区间 [start, end)），与正文字符
 * 序列对齐；竖直偏移沿用请求方口径（阅读页为字号单位口径），本内核不做 px / dp / sp 换算。
 * 决策数据不可变，非法输入走封闭 sealed 分支，禁 `null` 字段、禁抛裸异常、禁静默降级。
 *
 * 〔阈值集中〕命中数上限、可视高缺省、浮点容差全部收在 [FindLocatorThresholds]，分支内不
 * 散落魔法数；取值依据见各常量 KDoc，规格未给条目的阈值在 KDoc 内写兜底理由。
 */
object FindLocatorThresholds {

    /**
     * 单批可受理命中条数上限。兜底：`docs/落文-规格切片/切片-13-搜索页与字体.md:7` 只要求
     * 「结果列表、匹配文字片段用朱砂高亮」，未给命中条数上限；`docs/规格-功能与交互底层-统一.md`
     * 亦无对应条目。取 500：本件服务单页内游标推进，超量命中由上层检索分批传入；超出按拒绝
     * 回源条数，不在内核里截断到前 N 条静默丢命中。后续规格给出条数谱系时，回本常量单源改值。
     */
    const val MAX_HITS: Int = 500

    /**
     * 可视区高度缺省值（字号单位口径）。兜底：规格切片未给页内可视高；缺省取 0 表示调用方
     * 未传可视高，定位结果按「整行布局均在可视区」口径出 [FindAnchor.inViewport] = true，
     * 不猜页面高度；接线层拿到真实版心高后应显式传入。
     */
    const val DEFAULT_VIEWPORT_HEIGHT: Float = 0f

    /** 浮点比较容差：比例折算与夹取累计误差约 1e-6，留此容差避免「恰好等于边界」被误判出界；与同域排版件同口径。 */
    const val EPSILON: Float = 1e-6f
}

/**
 * 单行行布局：正文字符区间 + 几何尺寸。
 *
 * @property startOffset 行首字符偏移（含），半开区间左端。
 * @property endOffset 行尾字符偏移（不含），半开区间右端；下一行 [startOffset] 接本行。
 * @property height 行高（请求方口径），必须 > 0，否则布局拒绝。
 * @property gap 行后间距（请求方口径），累计到下行行顶；0 表示无额外间距。
 */
data class FindLine(
    val startOffset: Int,
    val endOffset: Int,
    val height: Float,
    val gap: Float,
)

/**
 * 页内行布局：有序行序列，行序即正文折行顺序。
 *
 * @property lines 行布局列表；空列表落 [FindLocatorState.Rejected]（LAYOUT_EMPTY）。
 */
data class FindLayout(
    val lines: List<FindLine>,
)

/**
 * 一条命中项：字符区间 + 命中序号。
 *
 * @property start 命中起始字符偏移（含），≥ 0。
 * @property end 命中结束字符偏移（不含），> [start] 且 ≤ 正文总长。
 * @property index 命中序号（0 起始，按正文升序）；与列表位置一致，供游标推进回读。
 */
data class FindHit(
    val start: Int,
    val end: Int,
    val index: Int,
)

/**
 * 定位锚点：一条命中在页内的行号与竖直偏移。
 *
 * @property lineIndex 命中所在行号（0 起始，按 [FindLayout.lines] 序）。
 * @property lineTop 命中行行顶的页内竖直偏移（前序各行行高 + 行后间距累计）。
 * @property lineOffset 命中点在本行内的竖直偏移（行顶起算），夹取在 [0, 行高] 内。
 * @property verticalOffset 页内竖直偏移 = [lineTop] + [lineOffset]，供滚动锚点直接消费。
 * @property ratioInLine 命中起点在行内的字符比例（0..1），按行内字符数折算后夹取。
 * @property inViewport 命中行是否与可视区相交；未传可视高时恒为 true（见阈值 KDoc）。
 */
data class FindAnchor(
    val lineIndex: Int,
    val lineTop: Float,
    val lineOffset: Float,
    val verticalOffset: Float,
    val ratioInLine: Float,
    val inViewport: Boolean,
)

/** 拒绝原因码：输入非法，不补默认行高、不补默认游标、不猜命中归属。 */
enum class FindRejectReason {
    /** 布局为空：无任何行，无落点可算。 */
    LAYOUT_EMPTY,

    /** 行高非正（≤ 0 或非有限值）：单行几何无定义。 */
    LINE_HEIGHT_NON_POSITIVE,

    /** 命中区间倒置：end ≤ start，半开区间不成立。 */
    HIT_INTERVAL_INVERTED,

    /** 命中越界：start < 0，或 end 超过正文总长；游标序号越界同归此码。 */
    HIT_OUT_OF_RANGE,

    /** 命中数超上限：条数超过 [FindLocatorThresholds.MAX_HITS]。 */
    HIT_LIMIT_EXCEEDED,
}

/** 环绕方向：游标越过首处向前回绕，或越过末处向后回绕。 */
enum class WrapDirection {
    /** 向前（下一处）：末处再推进回绕到首处。 */
    FORWARD,

    /** 向后（上一处）：首处再回退回绕到末处。 */
    BACKWARD,
}

/**
 * 定位封闭状态集：四态互斥，覆盖「空白 / 已定位 / 已环绕 / 拒绝」全部出口。
 */
sealed class FindLocatorState {

    /**
     * 空白：布局合法但命中列表为空，无可定位项；与「布局为空」的拒绝分支显式区分，交上层出空态提示。
     *
     * @property reason 空白成因说明（中文短句，回源到布局行数与命中数）。
     * @property totalLines 布局行数（原样带回，便于上层核对布局是否成立）。
     */
    data class Blank(
        val reason: String,
        val totalLines: Int,
    ) : FindLocatorState()

    /**
     * 已定位：命中落在合法行内，未发生环绕。
     *
     * @property anchor 定位锚点（行号 + 页内竖直偏移 + 可视区标记）。
     * @property hitIndex 当前命中序号（0 起始）。
     * @property totalHits 命中总条数（原样带回，供上层出「第 N / 共 M」）。
     */
    data class Located(
        val anchor: FindAnchor,
        val hitIndex: Int,
        val totalHits: Int,
    ) : FindLocatorState()

    /**
     * 已环绕：游标越过端点回绕到另一端；回绕前后序号与方向随态带回，不静默跳端点。
     *
     * @property anchor 回绕落点的定位锚点。
     * @property hitIndex 回绕落点序号（0 起始）。
     * @property totalHits 命中总条数。
     * @property direction 环绕方向：向前回绕到首处或向后回绕到末处。
     */
    data class Wrapped(
        val anchor: FindAnchor,
        val hitIndex: Int,
        val totalHits: Int,
        val direction: WrapDirection,
    ) : FindLocatorState()

    /**
     * 拒绝：输入非法，携带原因码与实测取值；不补默认行高、不补默认游标、不猜归属行。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: FindRejectReason,
    ) : FindLocatorState()
}

/** 定位事件序列：按判定顺序记录观测与落定节点，供接线层追溯「为什么落这个态」；事件不参与几何计算。 */
sealed class FindLocatorEvent {

    /** 收到一次定位 / 推进请求。 */
    data class RequestReceived(
        val layout: FindLayout,
        val hitCount: Int,
        val cursor: Int,
    ) : FindLocatorEvent()

    /** 布局已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法行说明。 */
    data class LayoutChecked(val valid: Boolean, val reason: String?) : FindLocatorEvent()

    /** 命中列表已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回坏区间说明。 */
    data class HitsChecked(val valid: Boolean, val reason: String?) : FindLocatorEvent()

    /** 命中已落定到一行；[anchor] 携带行号与页内偏移。 */
    data class AnchorResolved(val anchor: FindAnchor, val hitIndex: Int) : FindLocatorEvent()

    /** 游标越过端点完成环绕；[fromIndex] 为绕前序号，[toIndex] 为落点序号。 */
    data class WrapRecorded(
        val direction: WrapDirection,
        val fromIndex: Int,
        val toIndex: Int,
    ) : FindLocatorEvent()

    /** 结论落定到拒绝分支；[state] 携带原因码与说明。 */
    data class RejectionRecorded(val state: FindLocatorState.Rejected) : FindLocatorEvent()
}
