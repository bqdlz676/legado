package io.legado.app.help

import io.legado.app.core.a11y.FocusItem
import io.legado.app.core.a11y.FocusOrder
import io.legado.app.core.port.ReadingFocusPort

/**
 * [ReadingFocusPort] 的生产侧接线适配器：把内核焦点序落到无障碍投递通道。
 *
 * 位置约定：对齐 [SystemClockPort]——core 纯度口径要求 core 不直调平台无障碍 API，平台
 * 副作用实现落 app 侧 `help` 目录，core 只依赖端口接口。
 *
 * 两层投递：
 * 1. 状态层（供 Compose 语义树读取）：最近一次焦点序与当前聚焦项存内存，阅读页 Composable
 *    经 [currentOrder] / [currentFocus] 读取后挂 `Modifier.semantics { contentDescription = ... }`，
 *    把语义角色与朗读文本声明进 Compose 语义树。
 * 2. 事件层（无障碍播报）：当前项变化且非空时经 [announcer] 投递无障碍事件；生产接线注入
 *    `view::announceForAccessibility`。默认空回调即只更新状态、不发系统播报，便于在未挂
 *    宿主 View 的环境先构造竖切骨架。
 *
 * 边界：越界下标 / 空序 / 全装饰按端口契约收口，不崩、不投递非法项；本适配器不做 TTS、
 * 手势落点判定、视觉高亮，那些归阅读页编排与皮肤层。
 */
class AndroidReadingFocusAdapter(
    private val announcer: (CharSequence) -> Unit = {},
) : ReadingFocusPort {

    private var lastOrder: FocusOrder? = null
    private var currentItem: FocusItem? = null

    override fun submitFocusOrder(order: FocusOrder) {
        lastOrder = order
        // 整表覆盖后旧当前项不属于新序，回退无聚焦态，避免悬挂到上一页条目。
        currentItem = null
    }

    override fun clearFocusOrder() {
        lastOrder = null
        currentItem = null
    }

    override fun setCurrentFocus(index: Int, item: FocusItem?) {
        val bound = focusBound()
        val outOfBound = index < 0 || (bound >= 0 && index >= bound)
        if (outOfBound) {
            // 越界下标：不投递非法项，回退无聚焦态，不播报。
            currentItem = null
            return
        }
        currentItem = item
        if (item != null) {
            announcer(item.readableText)
        }
    }

    /** 当前已提交顺序的下标上界；无已提交序返回 -1（不做上界校验）。 */
    private fun focusBound(): Int {
        val order = lastOrder ?: return -1
        return when (order) {
            is FocusOrder.Ready -> order.mainFlow.size + order.floating.size
            is FocusOrder.EmptyInput, is FocusOrder.AllDecorative -> 0
        }
    }

    /** 供 Compose 语义树读取的最近焦点序；未提交 / 已清除返回 `null`。 */
    fun currentOrder(): FocusOrder? = lastOrder

    /** 供 Compose 语义树读取的当前聚焦项；无聚焦项返回 `null`。 */
    fun currentFocus(): FocusItem? = currentItem
}
