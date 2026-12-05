package io.legado.app.core.port

/**
 * 气泡渲染端口（FU-215，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕气泡的「正文 / 锚点 / 溢出」三要素若直绑既有视觉件
 * （`app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt:79-87` 主重载签名、
 * `InkBubble.kt:102-114` BubblePlacer.place 定位调用），功能编排无法在纯 JVM 单测里
 * 模拟溢出口径，也无法断言「视觉侧只按 anchor 画、不自行裁决换向」。本端口只出
 * [BubbleRenderState] 快照；生产实现桥既有 InkBubble，测试实现落内存假件。
 *
 * 〔职责边界〕
 * - 本件：渲染快照 + 锚点 + 溢出口径；不做定位换算、不裁翻转方向。
 * - Host：放不下时按 [BubbleOverflow] 裁决翻转方向，再把决策后的快照提交给端口。
 * - 视觉侧（app/ui）：按快照的 [BubbleRenderState.anchor] / [BubbleRenderState.text]
 *   画；不自行把溢出口径翻译成上下换向。
 *
 * 〔对照组·查重留痕〕同域既有件：`core/bubble/BubbleAnchorPlacer.kt:281`
 * `BubbleAnchorRect`（锚点矩形计算，非渲染态）、`core/a2/bubble2/BubbleStats.kt:4`
 * （手势分区统计，非渲染快照）；`app/help/bubble/BubbleProvider.kt` 为联网/兜底 Provider 链，
 * 非视觉渲染域。同批并行线 `core/src/main/java/io/legado/app/core/port/BubbleRoutePort.kt:29`
 * （FU-104 命中 → 路由三选一，动作路由域，非渲染快照域），型 / 责不同，按 R5 并存不判废、
 * 不挂 2 后缀。HEAD 基线无既有 `*BubbleRenderPort` / `*BubblePort`，故本件不挂 2 后缀
 * （R5：同域已有端口才并挂 2 后缀作对照组）。
 *
 * 〔纯度口径〕零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import；快照不可变，
 * 异常入参落字段约定，不抛异常穿透、不返回 `null` 快照。
 */
interface BubbleRenderPort {

    /** 当前渲染快照；不可变，视觉侧只读它画，不得就地改字段。 */
    fun snapshot(): BubbleRenderState

    /**
     * Host 提交一次渲染快照；实现只留存 / 转发，不在本方法内做定位或换向裁决。
     *
     * @param state 渲染快照；空白 text 由实现拒收并留占位项。
     */
    fun submit(state: BubbleRenderState)
}

/**
 * 气泡渲染快照（纯数据，不携平台句柄）。
 *
 * @param text 气泡正文；空白串由实现拒收，不替换当前快照。
 * @param anchor 原字锚点（水平中心 + 句行边界），视觉侧只按它定位。
 * @param overflow 溢出口径；上下是否放得下，供 Host 裁决翻转，视觉侧不据此换向。
 */
data class BubbleRenderState(
    val text: String,
    val anchor: BubbleAnchor,
    val overflow: BubbleOverflow,
)

/** 原字锚点（壳坐标 px，纯数值；端口不做坐标折算）。 */
data class BubbleAnchor(
    val centerX: Float,
    val lineTopY: Float,
    val lineBottomY: Float,
)

/** 气泡溢出口径封闭集合；翻转方向裁决归 Host，端口不替其选择。 */
sealed interface BubbleOverflow {

    /** 上方放得下（不换向）。 */
    data object AboveFits : BubbleOverflow

    /** 上方放不下、下方放得下（Host 据此翻到下方）。 */
    data object AboveOverflow : BubbleOverflow

    /** 下方放不下、上方放得下（Host 据此留在上方）。 */
    data object BelowOverflow : BubbleOverflow

    /** 上下都放不下；Host 裁决兜底方向，端口不预选方向。 */
    data object BothOverflow : BubbleOverflow
}

/**
 * 内存假件：快照可脚本提交，提交历史按发生序留痕；供纯 JVM 单测注入，不是生产实现。
 *
 * @param initial 初始渲染快照。
 */
class FakeBubbleRenderPort(initial: BubbleRenderState) : BubbleRenderPort {

    private var state: BubbleRenderState = initial
    private val submitted: MutableList<BubbleRenderState> = mutableListOf()

    override fun snapshot(): BubbleRenderState = state

    override fun submit(state: BubbleRenderState) {
        if (state.text.isBlank()) {
            // 空白正文属坏入参：以占位副本留痕，不把坏快照替换进当前态。
            submitted += state.copy(text = "<rejected-blank-text>")
            return
        }
        submitted += state
        this.state = state
    }

    /** 已提交快照列表（发生序，只读副本）。 */
    fun submittedStates(): List<BubbleRenderState> = submitted.toList()
}
