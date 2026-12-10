package io.legado.app.port

import io.legado.app.core.port.BubbleAnchor
import io.legado.app.core.port.BubbleOverflow
import io.legado.app.core.port.BubbleRenderPort
import io.legado.app.core.port.BubbleRenderState

/**
 * [BubbleRenderPort] 的 app 侧桥接实现：把端口渲染快照接到既有 InkBubble 视觉件。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt:79-87` 主重载：
 *   content / anchor / onAction / onCandidateSelected / onDismiss / modifier / onFallback 入参；
 * - `InkBubble.kt:102-114` 定位调用：`BubblePlacer.place(anchor, bubbleW, bubbleH, viewW, viewH, ...)`；
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/BubblePlacement.kt:13-21` `BubblePlacement`
 *   数据类（above / x / y / arrowX）；`:40-50` `place()` 入参表；
 * - `app/src/main/java/io/legado/app/ui/book/read/ink/InkModels.kt:43-54` `BubbleAnchor` 字段
 *   （centerX / topY / bottomY / lineTopY / lineBottomY）。
 *
 * 〔接线口径〕本 Adapter 只做端口快照 ↔ InkBubble 入参映射；回调里不写跳转 / 存盘 / 联网等
 * 业务。Compose 绑定点（把映射结果喂给 InkBubble 调用点）留待调用方改造单按 R3 处理；
 * 本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有 InkBubble 内部经 BubblePlacer 自裁上下翻转（InkBubble.kt:102 起），
 * 端口侧「翻转决策在 Host」的回调槽尚未暴露；[BubbleRenderState.overflow] 暂只经 [overflow]
 * 透出，宿主换向接线留 TODO(R3)；不在 Adapter 内自绘定位 / 自造色值 / 文案。
 */
class BubbleRenderPortAdapter : BubbleRenderPort {

    private var state: BubbleRenderState = BubbleRenderState(
        text = "",
        anchor = BubbleAnchor(centerX = 0f, lineTopY = 0f, lineBottomY = 0f),
        overflow = BubbleOverflow.AboveFits,
    )

    override fun snapshot(): BubbleRenderState = state

    override fun submit(state: BubbleRenderState) {
        // 映射只留存快照；定位换算与换向裁决在上游 Host，Adapter 不执行。
        this.state = state
    }

    /** 映射到 InkBubble 锚点：原样转发 centerX 与句行边界，Adapter 不折算坐标。 */
    fun mappedAnchor(): BubbleAnchor = state.anchor

    /** 溢出口径透出；Host 换向决策接线前不并入视觉换向。 */
    fun overflow(): BubbleOverflow = state.overflow
}
