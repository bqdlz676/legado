package io.legado.app.ui.association

/**
 * 关系图节点半径档位与标签贴圆几何 · 状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：节点视觉半径由连接度数换算并夹进上下限，标签框相对节点圆的候选方位与留白偏移需要一个
 * 可穷尽的出口形状。若用可空半径加可空降级串，「度数为负 / 节点数为零 / 半径为负 / 上下限倒挂 /
 * 标签宽超直径 / 度数超上限」六类边界会藏进默认值；本件把每条出口钉成 sealed 分支，已拟合态携带半径
 * 快照与饱和留痕，拒绝态携带原因码、说明与肇事节点 id，消费方按态穷尽，禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只算节点几何（度数 → 半径 → 夹取）与标签相对节点圆的候选锚点；标签框与标签框之间的
 * 相交试位与隐藏降级归 [NodeLabelPlacer]，节点圆与连线线段的重叠检测归 [AssociationOverlapResolver]，
 * 类型勾选可见集归 [AssociationFilterPlanner]，本件不碰筛选、不碰重叠检测、不做文字测量。
 */

// ─────────────────────────── 输入与快照模型 ───────────────────────────

/**
 * 待拟合节点：身份 [id] + 连接度数 [degree]（直连边条数；入边出边合并口径由上层统计后传入）+
 * 标签估算宽高 ([labelWidth], [labelHeight]) + 标签原文回显 [text]；本件不做文字实测宽度。
 */
data class NodeRadiusInput(
    val id: String,
    val degree: Int,
    val labelWidth: Double,
    val labelHeight: Double,
    val text: String,
)

/**
 * 标签贴圆锚点（不可变快照）：标签框左上角相对节点圆心的偏移 ([offsetX], [offsetY])，
 * [direction] 留痕候选方位，供上层在画布坐标上回算标签框与引线；绝对坐标换算归布局层。
 */
data class NodeRadiusLabelAnchor(
    val direction: LabelDirection,
    val offsetX: Double,
    val offsetY: Double,
)

/**
 * 单节点半径拟合结果（不可变快照）：[degree] 为传入原度数，[effectiveDegree] 为夹进
 * [NodeRadiusConfig.degreeCap] 后的有效度数；[radius] 为夹进上下限后的半径，[diameter] 为其直径。
 * [saturation] 留痕本次是否被下限 / 上限 / 度数上限夹过；[labelAnchor] 为标签贴圆候选锚点。
 */
data class NodeRadiusFit(
    val id: String,
    val degree: Int,
    val effectiveDegree: Int,
    val radius: Double,
    val diameter: Double,
    val labelWidth: Double,
    val labelHeight: Double,
    val saturation: RadiusSaturation,
    val labelAnchor: NodeRadiusLabelAnchor,
)

// ─────────────────────────── 饱和留痕 ───────────────────────────

/** 半径 / 度数夹取留痕：标记本次拟合是否触及任一档位边界，供上层判断帧密度与档位拥挤度。 */
enum class RadiusSaturation {
    /** 度数、原始半径均落在档位区间内，未被任何上限 / 下限夹过。 */
    NORMAL,

    /** 原始半径低于下限，被夹到 [NodeRadiusConfig.minRadius]。 */
    FLOOR_CLAMPED,

    /** 原始半径高于上限，被夹到 [NodeRadiusConfig.maxRadius]。 */
    CEIL_CLAMPED,

    /** 度数高于度数上限，有效度数被夹到 [NodeRadiusConfig.degreeCap]；半径未触半径边界。 */
    DEGREE_CAPPED,
}

// ─────────────────────────── 原因码 ───────────────────────────

/** 入口拒绝原因码：与状态机拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class NodeRadiusRejectReason {
    /** 节点清单为空（节点数为零），无半径可算。 */
    EMPTY_NODES,

    /** 节点连接度数为负；度数口径为条数，负数属输入硬伤，不静默归零。 */
    NEGATIVE_DEGREE,

    /** 半径配置非正：基线半径 / 上下限半径 ≤ 0，或每度增量为负。 */
    RADIUS_NON_POSITIVE,

    /** 半径上下限倒挂：下限大于上限，夹取区间为空。 */
    INVERTED_BOUNDS,

    /** 标签估算宽度超过节点直径；标签无法贴在节点圆标准方位内，需缩标签或放大节点。 */
    LABEL_WIDER_THAN_DIAMETER,

    /** 标签宽高含 NaN 或 ±Infinity；几何比较方向不可信，入口即拒。 */
    NON_FINITE_VALUE,

    /** 标签估算宽或高 ≤ 0，矩形无内缩口径。 */
    SIZE_NON_POSITIVE,

    /** 节点 id 重复，身份消歧失败，半径快照会错位。 */
    DUPLICATE_ID,

    /** 配置非法：度数上限 < 0，或标签留白间距 < 0。 */
    INVALID_CONFIG,

    /** 已复位：等待新的拟合请求，不携带任何半径快照。 */
    NOT_STARTED,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 半径档位集中阈值：魔法数只在此处出现一次，改口径只改本对象，拟合器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object NodeRadiusLimits {

    /**
     * 基线半径（dp 口径，绘制侧统一转 px）。锚 `app/src/main/java/io/legado/app/ui/components/graph/ForceGraphModel.kt:288`
     * `NODE_RADIUS_BASE = 9f`；本件几何量沿用同一基线数值。
     */
    const val DEFAULT_BASE_RADIUS: Double = 9.0

    /**
     * 每度半径增量（dp/度）。锚 `app/src/main/java/io/legado/app/ui/components/graph/ForceGraphModel.kt:291`
     * `NODE_RADIUS_PER_COUNT = 0.6f`。
     */
    const val DEFAULT_PER_DEGREE: Double = 0.6

    /**
     * 半径下限（dp）。兜底：规格未给独立下限条目；取基线半径同值，保证孤立节点不缩成点。
     * 参考基线锚 `ForceGraphModel.kt:288`。
     */
    const val DEFAULT_MIN_RADIUS: Double = 9.0

    /**
     * 半径上限（dp）。锚 `app/src/main/java/io/legado/app/ui/components/graph/ForceGraphModel.kt:38`
     * KDoc「基线 9dp，count 每档 +0.6dp，封顶 15dp」；超出部分夹回 15dp，不随度数无界放大。
     */
    const val DEFAULT_MAX_RADIUS: Double = 15.0

    /**
     * 度数上限（直连条数）。锚 `app/src/main/java/io/legado/app/ui/components/graph/ForceGraphModel.kt:40`
     * `min(count, 30)`；超上限的度数在有效度数口径上夹回 30，并留痕 [RadiusSaturation.DEGREE_CAPPED]。
     */
    const val DEFAULT_DEGREE_CAP: Int = 30

    /**
     * 标签框到节点圆轮廓的最小留白（px）。锚同包 `NodeLabelLayoutState.kt:137`
     * `LabelLayoutLimits.DEFAULT_GAP_PX = 6.0`，与标签避让间距取同一留白量级。
     */
    const val DEFAULT_LABEL_CLEARANCE: Double = 6.0
}

/**
 * 半径档位集中配置：基线 / 增量 / 上下限 / 度数上限 / 标签留白全部钉在这一处，函数体不散落魔法数；
 * 调参走 [copy]。
 *
 * @property baseRadius 度数为 0 时的基线半径（dp）；≤0 走 [NodeRadiusRejectReason.RADIUS_NON_POSITIVE]。
 * @property perDegree 每度半径增量（dp/度）；<0 走 [NodeRadiusRejectReason.RADIUS_NON_POSITIVE]。
 * @property minRadius 半径下限（dp）；≤0 走 [NodeRadiusRejectReason.RADIUS_NON_POSITIVE]，
 *   大于 [maxRadius] 走 [NodeRadiusRejectReason.INVERTED_BOUNDS]。
 * @property maxRadius 半径上限（dp）；≤0 走 [NodeRadiusRejectReason.RADIUS_NON_POSITIVE]。
 * @property degreeCap 度数上限（条）；<0 走 [NodeRadiusRejectReason.INVALID_CONFIG]。
 * @property labelClearance 标签框到节点圆轮廓的留白（px）；<0 走 [NodeRadiusRejectReason.INVALID_CONFIG]。
 */
data class NodeRadiusConfig(
    val baseRadius: Double = NodeRadiusLimits.DEFAULT_BASE_RADIUS,
    val perDegree: Double = NodeRadiusLimits.DEFAULT_PER_DEGREE,
    val minRadius: Double = NodeRadiusLimits.DEFAULT_MIN_RADIUS,
    val maxRadius: Double = NodeRadiusLimits.DEFAULT_MAX_RADIUS,
    val degreeCap: Int = NodeRadiusLimits.DEFAULT_DEGREE_CAP,
    val labelClearance: Double = NodeRadiusLimits.DEFAULT_LABEL_CLEARANCE,
) {
    companion object {
        /** 默认配置实例；单测可 copy 后覆盖单项。 */
        val Default: NodeRadiusConfig = NodeRadiusConfig()
    }
}

// ─────────────────────────── 两态 ───────────────────────────

/** 半径拟合状态机两态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。 */
sealed interface NodeRadiusState {

    /**
     * 已拟合：全部节点半径与标签锚点落定。[fits] 为按节点 id 字典序固定的半径快照集；
     * [saturatedCount] 为触及任一夹取边界的节点数（[RadiusSaturation.NORMAL] 之外的条数）。
     */
    data class Fitted(
        val fits: List<NodeRadiusFit>,
        val saturatedCount: Int,
    ) : NodeRadiusState

    /**
     * 拒绝：输入或配置硬伤，未产出有效半径快照。[reason] 带回分支枚举，[detail] 带回中文理由，
     * [offenderId] 带回肇事节点（配置级拒绝为 null）；改输入后可直接重试。
     */
    data class Rejected(
        val reason: NodeRadiusRejectReason,
        val detail: String,
        val offenderId: String? = null,
    ) : NodeRadiusState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 半径拟合状态机事件：提交拟合请求、复位两类。 */
sealed interface NodeRadiusEvent {

    /**
     * 拟合请求：提交节点清单与集中配置；每次调用重新跑一轮纯函数拟合，旧帧快照不回带。
     *
     * @property nodes 节点清单（id、度数、标签估算宽高、原文回显）。
     * @property config 半径档位与留白配置。
     */
    data class Fit(
        val nodes: List<NodeRadiusInput>,
        val config: NodeRadiusConfig = NodeRadiusConfig.Default,
    ) : NodeRadiusEvent

    /** 复位：回到未起步态，清空半径快照集与饱和计数。 */
    data object Reset : NodeRadiusEvent
}
