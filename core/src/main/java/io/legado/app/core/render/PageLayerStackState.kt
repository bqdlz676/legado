package io.legado.app.core.render

/**
 * 阅读页内容元素层栈 · 封闭状态模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工划界〕本件只描述「一次阅读页绘制请求里，各内容元素（纸底 / 页眉页脚 / 正文 /
 * 行内图 / 浮动绕排 / 首字下沉 / 批注注音 / 进度线）按固定自下而上序叠放，预算跳过哪些
 * 非必需层，重复角色 / 不透明度越界如何拒绝」的决策模型与状态 / 事件序列；不读字形度量、
 * 不分配列宽、不绘像素、不持有平台 Paint / Layer。纸墨材质五层（绢帛 / 纸纹 / 墨迹 /
 * 阴影 / 辉光）的混合参数归 [MaterialCompositeContract]，本栈不管材质混合；地图 / 沙盘
 * 球面十二层栈归 `core/layers/PlanetLayerStackArbiter`，与本阅读页内容栈互不越界。
 *
 * 〔层序·冻结〕[ContentLayerRole.zOrder] 自下而上是层序唯一事实源，不允许由入参顺序改底上位置；
 * 输出层表恒按 zOrder 升序，跳层只出现在跳过清单里，不重排保留层。
 *
 * 〔单位口径〕不绑定 px / dp / sp；不透明度为闭区间 [0,1] 的纯比例。决策数据不可变，
 * 拒绝一律携带原因码与实测取值，不静默丢层、不静默降级、不空白态。无法合法落位走封闭
 * sealed 分支，禁 `null` 兜底。
 *
 * 〔阈值集中〕不透明度上下界、角色总数集中在 [PageLayerStackThresholds]，分支内不散落
 * 魔法数。
 */
object PageLayerStackThresholds {

    /** 不透明度下限：闭区间 [0,1] 的 0；低于此值视为越界，不在内核里猜透明兜底值。 */
    const val OPACITY_MIN: Float = 0f

    /** 不透明度上限：闭区间 [0,1] 的 1；高于此值视为越界。 */
    const val OPACITY_MAX: Float = 1f

    /**
     * 内容角色总数：固定八层；请求集与跳过集合计触及未知角色（枚举外扩展）时走拒绝分支。
     * 锚点：阅读页元素条目见 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`（正文 / 页眉 /
     * 进度线）、`:24`（对照书双列批注位）。
     */
    const val ROLE_COUNT: Int = 8
}

/**
 * 阅读页内容元素角色；[zOrder] 自下而上即叠放次序，是层序唯一事实源。
 *
 * 〔次序依据〕纸底最先铺；页眉页脚随版心边框；正文主体压在纸底上；行内图落在正文行内；
 * 浮动绕排与首字下沉骑压在正文周边；批注 / 注音 / 对照书列浮于正文之上；进度线恒居最顶
 * 右缘，不被其他元素覆盖。
 */
enum class ContentLayerRole(
    val zOrder: Int,
    val title: String,
) {
    /** 纸底位：宣纸底色与纸纹落点；材质噪点参数归 [MaterialCompositeContract]。 */
    PAPER_BASE(0, "纸底"),

    /** 页眉页脚位：章节标题 / 页码落点；产物归 [PageHeaderPlanner] 与 [PageNumberComposer]。 */
    HEADER_FOOTER(1, "页眉页脚"),

    /** 正文位：竖排正文主体，行内图与绕排均围绕本层落位。 */
    BODY_TEXT(2, "正文"),

    /** 行内图位：行内图片占位与落格；产物归 [InlineImagePlacer]。 */
    INLINE_IMAGE(3, "行内图"),

    /** 浮动绕排位：图文绕排带；产物归 [FloatWrapPlanner]。 */
    FLOAT_WRAP(4, "浮动绕排"),

    /** 首字下沉位：段首大字下沉；产物归 [DropCapPlanner]。 */
    DROP_CAP(5, "首字下沉"),

    /** 批注位：注音 / 批注 / 对照书列；对照书双列见切片-09:24。 */
    ANNOTATION(6, "批注注音"),

    /** 进度线位：页面最右缘竖线，已读朱砂 / 未读云灰；恒居最顶，不被覆盖。 */
    PROGRESS_LINE(7, "进度线"),
}

/**
 * 单层绘制请求（不可变纯数据；接线层只回传角色与不透明度，不回传平台图层类型）。
 *
 * @property role 内容元素角色；角色即层位。
 * @property opacity 本层不透明度，闭区间 [0,1]；越界由规划器拒绝。
 */
data class ContentLayerRequest(
    val role: ContentLayerRole,
    val opacity: Float,
)

/**
 * 保留层记录（不可变）；[zOrder] 回指 [ContentLayerRole.zOrder]，输出表按它升序。
 *
 * @property role 角色。
 * @property zOrder 固定层序（自下而上）。
 * @property opacity 生效不透明度（请求原值，未在本件内夹取）。
 */
data class ContentStackLayer(
    val role: ContentLayerRole,
    val zOrder: Int,
    val opacity: Float,
)

/** 拒绝原因码：输入集合 / 几何非法，或内部不变量被打破；不补默认层、不静默丢请求层。 */
enum class StackRejectReason {
    /** 请求集为空：无任何内容元素可叠放，须上层先回传页内元素。 */
    REQUEST_EMPTY,

    /** 同一角色在请求集内重复出现：层位冲突，须上层去重后再提交。 */
    DUPLICATE_ROLE,

    /** 不透明度越出闭区间 [0,1]，或为 NaN / ±Infinity：混合比例非法。 */
    OPACITY_INVALID,

    /** 跳过清单引用了未登记角色：枚举外扩展，内核不就近猜一个层位。 */
    UNKNOWN_ROLE,
}

/**
 * 内容层栈判定封闭状态集：装配完成 / 拒绝 两态互斥，覆盖「固定层序 + 预算跳层」全部出口，
 * 禁 `null`。
 */
sealed class PageLayerStackState {

    /**
     * 装配完成：保留层按固定 zOrder 升序；[skipped] 为预算跳过的非必需层，保留层次序
     * 不因跳层改变。
     *
     * @property layers 保留层表，zOrder 严格升序、角色不重。
     * @property skipped 被跳过角色，按 zOrder 升序记录。
     * @property retainedCount 保留层数（= [layers] 大小）。
     */
    data class Assembled(
        val layers: List<ContentStackLayer>,
        val skipped: List<ContentLayerRole>,
        val retainedCount: Int,
    ) : PageLayerStackState()

    /**
     * 拒绝：输入非法或内部不变量被打破，携带原因码与实测取值。
     *
     * @property reason 拒绝原因（非空，回源到非法维度与实测取值；含处置方向）。
     * @property reasonCode 拒绝原因码。
     */
    data class Rejected(
        val reason: String,
        val reasonCode: StackRejectReason,
    ) : PageLayerStackState()
}

/** 状态机事件序列：按装配顺序记录观测与落定节点，供接线层追溯「为什么落这个态」。 */
sealed class PageLayerStackEvent {

    /** 收到一次内容层栈装配请求。 */
    data class RequestsReceived(
        val requests: List<ContentLayerRequest>,
        val skipRoles: List<ContentLayerRole>,
    ) : PageLayerStackEvent()

    /** 输入已检视；[valid] 为 false 时随后落拒绝分支，[reason] 带回非法维度说明。 */
    data class ValidityChecked(val valid: Boolean, val reason: String?) : PageLayerStackEvent()

    /** 保留层表装配落定，携带有序层表与跳过清单。 */
    data class OrderAssembled(val layers: List<ContentStackLayer>, val skipped: List<ContentLayerRole>) :
        PageLayerStackEvent()

    /** 装配结论落定，携带最终状态。 */
    data class DecisionRecorded(val state: PageLayerStackState) : PageLayerStackEvent()
}
