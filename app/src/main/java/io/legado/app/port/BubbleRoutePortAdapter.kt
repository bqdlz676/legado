package io.legado.app.port

import io.legado.app.core.port.BubbleHit
import io.legado.app.core.port.BubbleRoutePort
import io.legado.app.core.port.BubbleTarget

/**
 * [BubbleRoutePort] 的 app 侧桥接实现：把端口路由结果接到既有气泡动作通道。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:54`
 *   `fun route(action: Action, anchor: ContextAnchor): InkRoute?` 动作 → 路由纯判定；
 * - `InkActionDispatcher.kt:116` `fun dispatch(action, context, anchor): Boolean`
 *   唯一拉起出口，`:119` `context.startActivity(intent)`；
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt:337`
 *   chip `onAction(action)` 点击回调；`:316` 人物摘要行复用同一 onAction 通道；
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt:299`
 *   `override fun requestBubble(hit: CharHit)` 气泡落页入口。
 *
 * 〔接线口径〕本 Adapter 委托端口完成三选一归类；视觉侧只消费 [BubbleTarget]，
 * 外部拉起仍交 Host / 既有 dispatch 出口，Adapter 内不持有 Context、不装配 Intent。
 * Compose 绑定点留待调用方改造单按 R3 处理，本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有通道未暴露「页内浮层」独立落点槽：[BubbleTarget.Inline]
 * 暂只经 [inlineRef] 透出，视觉挂载留 TODO(R3)；不在 Adapter 内自造跳转 / 色值。
 */
class BubbleRoutePortAdapter(
    private val delegate: BubbleRoutePort,
) : BubbleRoutePort by delegate {

    /** 路由一次命中并透出结果；委托端口归类，Adapter 不做业务裁决。 */
    fun route(hit: BubbleHit): BubbleTarget = delegate.onTap(hit)

    /** 页内浮层引用；非 [BubbleTarget.Inline] 时返回 `null`（既有槽位待接线，TODO R3）。 */
    fun inlineRef(target: BubbleTarget): String? =
        (target as? BubbleTarget.Inline)?.ref

    /** 外部目标地址；非 [BubbleTarget.External] 时返回 `null`，拉起交 Host 出口。 */
    fun externalUrl(target: BubbleTarget): String? =
        (target as? BubbleTarget.External)?.url
}
