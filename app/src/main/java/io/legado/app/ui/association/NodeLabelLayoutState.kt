package io.legado.app.ui.association

/**
 * 人物关系图节点标签避让排布 · 状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：关系图节点标签在「全部落位 → 部分标签隐藏降级 → 输入非法拒绝」之间有三条出口。
 * 若用一个可变 loading 布尔加可空 error 串，边界会藏进可空字段；本件把每条出口钉成 sealed
 * 分支，已排布态携带标签框集与遮挡计数，已降级态携带被隐藏节点 id 集，拒绝态携带原因码与说明，
 * 消费方按态穷尽分支，禁 null 兜底、禁静默丢弃。
 *
 * 〔分工〕本件只定义节点/标签框模型、六方位枚举、三态、事件与集中阈值；候选位试位、矩形相交
 * 判定与降级规则见 [NodeLabelPlacer]。文字实测宽度、画布描字、引线绘制归视觉层另单，本件只出
 * 矩形快照与不可变结果。
 */

// ─────────────────────────── 输入与快照模型 ───────────────────────────

/**
 * 待排布节点：身份 [id] + 节点圆心坐标 ([centerX], [centerY]) + 标签文本估算宽高
 * ([labelWidth], [labelHeight])；[text] 为标签原文回显，本件不做文字测量。
 */
data class LabelNodeInput(
    val id: String,
    val centerX: Double,
    val centerY: Double,
    val labelWidth: Double,
    val labelHeight: Double,
    val text: String,
)

/**
 * 已落位标签框（不可变快照）：左上角 ([x0], [y0]) + 宽 [width] / 高 [height]，
 * [direction] 留痕标签落在节点的哪个候选方位，供上层回算引线与命中热区。
 */
data class LabelBox(
    val id: String,
    val x0: Double,
    val y0: Double,
    val width: Double,
    val height: Double,
    val direction: LabelDirection,
) {
    /** 矩形右边界；相交判定用。 */
    val x1: Double get() = x0 + width

    /** 矩形下边界；相交判定用。 */
    val y1: Double get() = y0 + height

    /**
     * 含间距相交判定：两框各自外扩 [gapPx] 后做轴对齐矩形相交；严格不等式，
     * 间距正好等于 [gapPx] 不算碰撞（贴边放行）。
     */
    fun overlaps(other: LabelBox, gapPx: Double): Boolean =
        x0 - gapPx < other.x1 && x1 + gapPx > other.x0 &&
            y0 - gapPx < other.y1 && y1 + gapPx > other.y0
}

// ─────────────────────────── 候选方位 ───────────────────────────

/**
 * 标签候选方位枚举：右 / 左 / 上 / 下 / 右上 / 右下。[dx] / [dy] 为相对节点圆心的
 * 方位分量：-1 = 负向，0 = 居中，1 = 正向；试位次序见 [DIRECTION_ORDER]。
 */
enum class LabelDirection(
    /** 水平方位分量：-1 左，0 居中，1 右。 */
    val dx: Double,
    /** 垂直方位分量：-1 上，0 居中，1 下。 */
    val dy: Double,
) {
    RIGHT(1.0, 0.0),
    LEFT(-1.0, 0.0),
    TOP(0.0, -1.0),
    BOTTOM(0.0, 1.0),
    TOP_RIGHT(1.0, -1.0),
    BOTTOM_RIGHT(1.0, 1.0),
}

/**
 * 候选方位固定试位次序：右侧为阅读首见位（单节点默认落右），其次左、上、下，最后两个斜角；
 * 次序写死，不依赖 hash 序，同输入两次运行逐位一致。
 */
val DIRECTION_ORDER: List<LabelDirection> = listOf(
    LabelDirection.RIGHT,
    LabelDirection.LEFT,
    LabelDirection.TOP,
    LabelDirection.BOTTOM,
    LabelDirection.TOP_RIGHT,
    LabelDirection.BOTTOM_RIGHT,
)

// ─────────────────────────── 原因码 ───────────────────────────

/** 入口拒绝原因码：与状态机拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class LabelRejectReason {
    /** 节点列表为空，无标签可布。 */
    EMPTY_INPUT,

    /** 配置非法：避让间距为负，或遮挡计数预算 ≤0。 */
    INVALID_CONFIG,

    /** 节点圆心坐标含 NaN 或 ±Infinity。 */
    NON_FINITE_COORD,

    /** 标签估算宽或高 ≤0，矩形无内缩口径。 */
    SIZE_NON_POSITIVE,

    /** 节点 id 重复，身份消歧失败。 */
    DUPLICATE_ID,

    /** 已复位：等待新的排布请求，不携带任何标签快照。 */
    NOT_STARTED,
}

/** 降级原因码：六方位全撞隐藏，或累计碰撞试次耗尽预算阀门。 */
enum class LabelDegradeReason {
    /** 六个候选方位全部与已落位标签框相撞，本节点标签隐藏进降级集。 */
    SLOTS_EXHAUSTED,

    /** 累计遮挡计数达到配置预算，后续节点不再试位，一并隐藏进降级集。 */
    OCCLUSION_BUDGET_EXHAUSTED,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 标签避让集中阈值：魔法数只在此处出现一次，改口径只改本对象，排布器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object LabelLayoutLimits {

    /**
     * 标签框之间的最小避让间距（px）。兜底：D15 路线与规格切片未给关系图标签间距条目；
     * 对齐既有关系图投影留白 `core/src/main/java/io/legado/app/core/globe/RelationGraphProjection.kt`
     * 的 `DEFAULT_LABEL_PAD = 6.0` 与舆图注记留白 `core/src/main/java/io/legado/app/core/globe/MapLabelLayout.kt:32`
     * 的 `DEFAULT_GAP_PX = 6.0`，取同一 6.0 px 参考量级。
     */
    const val DEFAULT_GAP_PX: Double = 6.0

    /**
     * 累计遮挡计数预算（碰撞试次上限）。兜底：规格未给遮挡预算口径；取 200 作为病理堆叠帧的
     * 安全阀，超过即把后续节点隐藏进降级集，避免在 O(n²) 碰撞试次上无界耗散。
     */
    const val DEFAULT_MAX_OCCLUSIONS: Int = 200
}

/**
 * 排布集中配置：避让间距与遮挡预算全部钉在这一处，函数体不散落魔法数；调参走 [copy]。
 *
 * @property gapPx 相邻标签框之间的最小留白（px）；<0 走 [LabelRejectReason.INVALID_CONFIG]。
 * @property maxOcclusionCount 累计遮挡计数预算；≤0 走 [LabelRejectReason.INVALID_CONFIG]。
 */
data class LabelLayoutConfig(
    val gapPx: Double = LabelLayoutLimits.DEFAULT_GAP_PX,
    val maxOcclusionCount: Int = LabelLayoutLimits.DEFAULT_MAX_OCCLUSIONS,
) {
    companion object {
        /** 默认配置实例；单测可 copy 后覆盖单项。 */
        val Default: LabelLayoutConfig = LabelLayoutConfig()
    }
}

// ─────────────────────────── 三态 ───────────────────────────

/** 标签排布状态机三态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。 */
sealed interface LabelLayoutState {

    /**
     * 已排布：全部节点标签落位。[boxes] 为标签框集，[occlusionCount] 为本帧累计遮挡计数
     * （试位时与已落位框相撞的试次总数），供上层判断帧密度。
     */
    data class Placed(
        val boxes: List<LabelBox>,
        val occlusionCount: Int,
    ) : LabelLayoutState

    /**
     * 已降级：部分节点标签六方位全撞（或预算耗尽）被隐藏。[hiddenIds] 为被隐藏节点 id 集，
     * [boxes] 为仍落位的标签框，[reason] 说明降级类别；隐藏节点必须进降级集回报，禁静默丢弃。
     */
    data class Degraded(
        val hiddenIds: Set<String>,
        val boxes: List<LabelBox>,
        val occlusionCount: Int,
        val reason: LabelDegradeReason,
    ) : LabelLayoutState

    /**
     * 拒绝：输入或配置硬伤，未产出有效标签快照。[reason] 带回分支枚举，[detail] 带回中文理由。
     */
    data class Rejected(
        val reason: LabelRejectReason,
        val detail: String,
    ) : LabelLayoutState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 标签排布状态机事件：提交排布请求、复位两类。 */
sealed interface LabelLayoutEvent {

    /**
     * 排布请求：提交节点清单与集中配置；每次调用重新跑一轮纯函数排布，旧帧快照不回带。
     *
     * @property nodes 节点清单（id、圆心坐标、标签估算宽高、原文回显）。
     * @property config 避让间距与遮挡预算配置。
     */
    data class Layout(
        val nodes: List<LabelNodeInput>,
        val config: LabelLayoutConfig = LabelLayoutConfig.Default,
    ) : LabelLayoutEvent

    /** 复位：回到未起步态，清空标签框集与降级集。 */
    data object Reset : LabelLayoutEvent
}
