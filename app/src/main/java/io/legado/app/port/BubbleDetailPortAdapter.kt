package io.legado.app.port

import io.legado.app.core.bubble.BubbleExtras2
import io.legado.app.core.port.BubbleDetailFormat
import io.legado.app.core.port.BubbleDetailPort
import io.legado.app.core.port.BubbleDetailView

/**
 * [BubbleDetailPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做补全结论 → 三栏文案的出口收敛，不在本类内重算同场 / 前缀 / 出场定位
 * （R3）。被调既有件锚点（开写前 grep 命中的真实件，禁止编造方法名）：
 *  - `core/src/main/java/io/legado/app/core/bubble/BubbleExtras2.kt:141`
 *    `data class BubbleExtras2` —— FU-103 补全结论；`:128` `Appearance2` 出场定位。
 *  - `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:319-320`
 *    `ComponentVisualState.EMPTY -> InkEmptyState(message = "暂无相关内容")` —— 既有整页
 *    空态兜底；`:85` KDoc 标注「气泡详情等场景宿主页在自身窗口内」。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt:337`
 *    `onClick = { onAction(action) }` chip 动作回调。
 *
 * 为什么构造注入一个格式化 lambda 而不在本类直连补全内核：保持适配器可在纯 JVM 环境装配
 * 测试；补全结论的生产来源由上层接线层喂入，lambda 内才允许调用既有补全件。三栏缺失兜底
 * 口径统一走 [BubbleDetailFormat]，适配器不另立一套「暂无」文案。
 *
 * 〔未命中显式失败〕既有半屏只在整页 EMPTY 分支出一条通用空态，三栏各自缺失的分槽渲染槽
 * 无先例：分槽接线留 TODO(R3)。槽位接通前 [slotsWired] 显式为 `false`，不冒充三栏已挂接；
 * 本类不自造半屏布局。
 */
class BubbleDetailPortAdapter(
    private val formatter: (BubbleExtras2) -> BubbleDetailView = BubbleDetailFormat::format,
) : BubbleDetailPort {

    /** 三栏分槽渲染是否已接通既有半屏组件；未接通显式为 `false`（TODO(R3)）。 */
    val slotsWired: Boolean = false

    override fun present(extras: BubbleExtras2): BubbleDetailView = formatter(extras)

    /** 同场人物栏文案透出；空清单为 "暂无"，不返空串。 */
    fun partnersOf(view: BubbleDetailView): String = view.partnersText

    /** 常见词前缀栏文案透出；空清单为 "暂无"，不返空串。 */
    fun prefixesOf(view: BubbleDetailView): String = view.prefixesText

    /** 首末次出场栏文案透出；两端均无载为 "暂无"，不返空串。 */
    fun appearanceOf(view: BubbleDetailView): String = view.appearanceText
}
