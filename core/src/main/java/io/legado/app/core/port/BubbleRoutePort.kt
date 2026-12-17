package io.legado.app.core.port

/**
 * 气泡点按路由端口（FU-104，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕气泡命中后的落点分三类：半屏详情 Sheet / 页内浮层 / 外部页面。
 * 既有接线把动作 → Activity 的 Intent 装配与拉起收口在
 * `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:116`
 * `dispatch(action, context, anchor)`，`:119` 是该层唯一 `startActivity` 出口；
 * 气泡 chip 点击经 `InkBubble.kt:337` `onAction(action)` 回调进同一通道。本端口把
 * 「命中 → 路由结果三选一」收口到可换接缝：View / 视觉侧只消费 [BubbleTarget]，
 * 不在自己手里直接 `startActivity`；外部拉起仍归 Host 出口。
 *
 * 〔职责边界〕
 * - 本件：[BubbleHit] 命中快照 + 封闭路由结果 [BubbleTarget] 三分支 + 内存假件；
 *   不装配 Intent、不持 Context、不解析跳转失败兜底。
 * - 对照组：`app/src/main/java/io/legado/app/help/bubble/BubbleResolver.kt:275`
 *   `object BubbleResolver` 是识别（段落 + 位置 → 气泡内容）冻结契约，sealed Action
 *   五子类签名不许改；本端口只做识别之后的路由包装，不改 Resolver 任何签名。
 *   `InkActionDispatcher.kt:160` `sealed interface InkRoute` 是既有动作 → Activity
 *   路由模型（不同型、不同域），不并入本件。
 *
 * 〔查重留痕〕全仓无既有 `*BubbleRoutePort` / `*RoutePort`；测试件
 * `app/src/test/java/io/legado/app/ui/book/read/ink/InkBubbleRouteResolverTest.kt:31`
 * 验收的是既有 `InkActionDispatcher.route` 归类，非本端口实现。按 R5 不挂 2 后缀。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface BubbleRoutePort {

    /**
     * 点按一次命中气泡，给出封闭路由结果。
     *
     * @param hit 命中快照（词 / 段落 / 字位 / 动作标识）；实现只据此归类，不做副作用。
     * @return 三选一落点；不在本方法内拉起任何平台页。
     */
    fun onTap(hit: BubbleHit): BubbleTarget
}

/**
 * 气泡命中快照（纯数据，不携平台句柄）。
 *
 * @param token 命中词 / 单字原文；空白串属坏入参，由实现拒收留痕。
 * @param paragraphText 命中所在段落原文。
 * @param pos 命中字位（段落内下标，0 起）。
 * @param actionTag 冻结动作标识（OpenMap / OpenPerson / OpenRelation / OpenTimeline /
 *   OpenArtifact 之一的标签）；`null` = 未带动作。
 */
data class BubbleHit(
    val token: String,
    val paragraphText: String,
    val pos: Int,
    val actionTag: String?,
)

/** 路由结果封闭集合：Sheet / 页内 / 外部三选一，禁视觉侧另造第四类落点。 */
sealed interface BubbleTarget {

    /**
     * 半屏详情 Sheet：在阅读页内弹出详情层，不跳独立 Activity。
     *
     * @param detailKind 详情类别标识（人物 / 地名 / 典故 / 名物 / 纪年等）。
     * @param title Sheet 标题；`null` = 由消费方按 token 兜底。
     */
    data class Sheet(val detailKind: String, val title: String?) : BubbleTarget

    /**
     * 页内浮层：同页内嵌展开（气泡内联 / 页内卡片），不离开当前阅读页。
     *
     * @param ref 页内引用标识（锚点 / 条目键）；实现原样透传，不解释语义。
     */
    data class Inline(val ref: String) : BubbleTarget

    /**
     * 外部页面：交 Host 出口拉起；端口与 Adapter 都不直接 `startActivity`。
     *
     * @param url 外部目标地址；空白串属坏入参。
     * @param label 展示标签；`null` = 不展示副标。
     */
    data class External(val url: String, val label: String?) : BubbleTarget
}

/**
 * 内存假件：路由归类按注入的纯函数推演；非生产实现。
 *
 * @param resolver 命中 → 路由结果推演；缺省归 [BubbleTarget.Inline]。
 */
class FakeBubbleRoutePort(
    private val resolver: (BubbleHit) -> BubbleTarget = { BubbleTarget.Inline(it.token) },
) : BubbleRoutePort {

    private val recorded: MutableList<BubbleHit> = mutableListOf()

    override fun onTap(hit: BubbleHit): BubbleTarget {
        if (hit.token.isBlank()) {
            // 坏入参：空白词拒收，留痕占位，不进业务路由队列。
            recorded += hit.copy(token = "<rejected-blank-token>")
            return BubbleTarget.Inline("<rejected-blank-token>")
        }
        recorded += hit
        return resolver(hit)
    }

    /** 已登记命中快照（发生序，只读副本）。 */
    fun recordedHits(): List<BubbleHit> = recorded.toList()
}
