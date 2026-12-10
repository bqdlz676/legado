package io.legado.app.core.render

/**
 * 块级元素垂直外边距合并（塌陷）状态机阈值集中处；合并器与单测只引用本对象，分支内不散落魔法数。
 *
 * 〔回源〕基准间距取自 `docs/落文-规格切片/切片-25-卡片设计规格.md:16`「间距 | 卡片之间 12dp」；
 * 负外边距容差、空块串上限、单对间距上限在 `docs/落文-设计规格.md` 与切片-25 全篇均无条目，
 * 三项均为兜底，取值理由见各常量 KDoc；B 段接线若规格补段落间距口径，只改本对象一处。
 */
object MarginCollapseThresholds {

    /**
     * 基准块间距（抽象布局单位；dp / px 换算归接线层）。
     *
     * 锚点：`docs/落文-规格切片/切片-25-卡片设计规格.md:16`「间距 | 卡片之间 12dp」；
     * 本件只持 12 这个间距口径，不做密度换算。
     */
    const val REFERENCE_SPACING: Float = 12f

    /**
     * 负外边距容差：外边距 ≥ -[NEGATIVE_MARGIN_TOLERANCE] 视为可接受的收紧，小于此值即拒绝，
     * 不在内核静默归零、不夹到 0。
     *
     * 兜底理由：规格无负边距条目；取基准间距的 1/4（12 ÷ 4 = 3）为可收紧下沿——超过 1/4 基准
     * 间距的负外边距会把两块压成重叠，属上游排版错误，须回传而不是内核吞掉。
     */
    const val NEGATIVE_MARGIN_TOLERANCE: Float = 3f

    /**
     * 连续空块串上限：相邻空块数超过本值即判排版异常串并拒绝，不把长串静默塌成零高。
     *
     * 兜底理由：规格无空块条目；参照同域 [FloatWrapThresholds.MAX_SPAN_LINES] 三行上沿，
     * 三空块以内可视作段落间留白，四空块以上通常是解析残留，回上游处理。
     */
    const val EMPTY_RUN_MAX: Int = 3

    /**
     * 单对合并后间距上限：任一相邻对合并间距超过本值即拒绝，不按比例压缩放行。
     *
     * 兜底理由：规格无块间距上限条目；取基准间距的 4 倍（12 × 4 = 48）为单对间距上沿，
     * 超过四倍基准间距的块隙会在版心上形成空洞，须上游收窄外边距。
     */
    const val PAIR_SPACING_LIMIT: Float = REFERENCE_SPACING * 4f
}

/** 相邻两块外边距合并所采用的规则码。 */
enum class MarginCollapseRule {

    /** 取大：两个非空普通块外边距塌陷，间距取两者较大值，不累加。 */
    TAKE_MAX,

    /** 相加：一正一负在容差内时，正边取大、负边取小后代数合并；纯正边不走本规则。 */
    ADD_SUM,

    /** 不合并：浮动 / 贴边块不参与塌陷，两侧外边距直加，间距互不吸收。 */
    NO_MERGE,
}

/** 拒绝原因码：输入无法合法落出合并结果，不补默认间距、不静默归零。 */
enum class MarginCollapseRejectReason {

    /** 块列表为空：没有可判决的相邻对。 */
    BLOCK_LIST_EMPTY,

    /** 块键重复：同一键出现两次，相邻对无法按键稳定对齐。 */
    DUPLICATE_KEY,

    /** 外边距为负且超容差：边距 < -[MarginCollapseThresholds.NEGATIVE_MARGIN_TOLERANCE]。 */
    NEGATIVE_EXCEEDS_TOLERANCE,

    /** 空块连成串超上限：连续空块数 > [MarginCollapseThresholds.EMPTY_RUN_MAX]。 */
    EMPTY_RUN_EXCEEDS_MAX,

    /** 单对间距超上限：合并后间距 > [MarginCollapseThresholds.PAIR_SPACING_LIMIT]。 */
    PAIR_SPACING_EXCEEDS_LIMIT,
}

/**
 * 待判决块元素输入模型：稳定键、上下外边距、是否空块、是否浮动 / 贴边。
 *
 * @property key 块稳定标识；输出相邻对与排序均按本键，不依赖哈希序。
 * @property marginTop 块上外边距（抽象布局单位；可为容差内的负值）。
 * @property marginBottom 块下外边距（抽象布局单位；可为容差内的负值）。
 * @property empty 是否空块：无正文体量的占位块，参与空块串塌陷判定。
 * @property sideTacked 是否浮动 / 贴边块：true 时不参与外边距合并，相邻对按不合并直加。
 */
data class MarginCollapseBlock(
    val key: String,
    val marginTop: Float,
    val marginBottom: Float,
    val empty: Boolean,
    val sideTacked: Boolean,
)

/**
 * 一对相邻块的判决结果：上下块键、合并后间距、采用规则。
 *
 * @property upperKey 上行块键。
 * @property lowerKey 下行块键。
 * @property collapsedSpacing 合并后垂直间距（抽象布局单位；不合并时为两侧直加值）。
 * @property rule 本对采用的合并规则，回源到 [MarginCollapseRule]。
 */
data class MarginCollapsePair(
    val upperKey: String,
    val lowerKey: String,
    val collapsedSpacing: Float,
    val rule: MarginCollapseRule,
)

/**
 * 块级外边距合并的封闭状态集：已判决 / 拒绝两态互斥，覆盖全部出口。
 */
sealed class MarginCollapseState {

    /**
     * 已判决：携带每对合并后间距（按块键稳定序）与整串堆叠总高。
     *
     * @property pairs 相邻对判决表；按上行键、下行键升序排列，重复判决结果逐项相等。
     * @property totalStackHeight 整串垂直堆叠总高 = 首块上外边距 + 各对合并间距 + 末块下外边距；
     * 块自身正文高度归上游分页件，本件只算外边距与间距口径。
     */
    data class Decided(
        val pairs: List<MarginCollapsePair>,
        val totalStackHeight: Float,
    ) : MarginCollapseState()

    /**
     * 拒绝：输入无法合法落出合并结果，携带原因、原因码与涉事块键；不补默认间距、不静默降级。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值）。
     * @property reasonCode 拒绝原因码。
     * @property offendingKey 涉事块键；块列表为空时为空串。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: MarginCollapseRejectReason,
        val offendingKey: String,
    ) : MarginCollapseState()
}

/**
 * 状态机事件序列：按判决顺序记录观测与落定节点，供接线层追溯「为什么落这个态」，不参与算术。
 */
sealed class MarginCollapseEvent {

    /** 收到块列表输入。 */
    data class BlocksReceived(val blocks: List<MarginCollapseBlock>) : MarginCollapseEvent()

    /** 一对相邻块已判决，携带间距与规则。 */
    data class PairEvaluated(val pair: MarginCollapsePair) : MarginCollapseEvent()

    /** 一段连续空块整体塌陷，携带串内块键与串内最大外边距。 */
    data class EmptyRunCollapsed(val keys: List<String>, val runMax: Float) : MarginCollapseEvent()

    /** 一对相邻块因浮动 / 贴边被隔离，按不合并直加。 */
    data class IsolatedPairBypassed(val upperKey: String, val lowerKey: String) : MarginCollapseEvent()

    /** 判决结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: MarginCollapseState) : MarginCollapseEvent()
}
