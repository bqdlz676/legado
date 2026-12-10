package io.legado.app.core.port

import io.legado.app.core.a11y.FocusItem
import io.legado.app.core.a11y.FocusOrder

/**
 * 阅读页无障碍焦点投递端口（副作用端口，实现可换）。
 *
 * 为什么需要它：[ReadingFocusOrder] 只产出「读屏按什么顺序逐项朗读、每项报什么语义角色」
 * 的决策数据；真正把焦点顺序与朗读文本交给 TalkBack / Compose 语义树属于平台副作用。
 * 功能编排一旦直调平台无障碍事件通道，纯 JVM 测试无法断言「焦点树是否投递、当前项是哪条、
 * 离开页面是否清树」。本端口把「提交整页焦点序 / 清除焦点树 / 上报当前聚焦项」抽象出去：
 * 生产实现接 Compose 语义树与无障碍事件通道，测试实现落内存表。
 *
 * 谁消费它：阅读页编排器官在一页排版落定后提交焦点序；读屏焦点移动 / 手势落点经本端口
 * 上报当前项；章节切换、页面离开、重排前经本端口清树。消费方只传内核产出的不可变领域
 * 类型，不持有 TalkBack 服务句柄、语义节点 id 等平台装配常量。
 *
 * 边界：只承载焦点顺序、当前项与朗读文本的投递，不承载语音合成、手势落点判定、视觉高亮；
 * 顺序以最近一次 [submitFocusOrder] 为准，重复提交为整表覆盖；投递失败由实现层策略收口，
 * 不抛异常穿透。零平台包依赖（接口签名不引用任何 `android.*` / Compose 类型，仅引用同 core
 * 的纯 JVM 领域类型 [FocusOrder] / [FocusItem]）。
 */
interface ReadingFocusPort {

    /**
     * 提交一页规划好的焦点顺序与朗读文本，投递给无障碍读屏；重复提交为整表覆盖。
     *
     * @param order 内核 [ReadingFocusOrder.plan] 的三态结果；[FocusOrder.EmptyInput] /
     *   [FocusOrder.AllDecorative] 态表示本页无可读焦点，实现层应清掉旧焦点树而不是保留残序。
     */
    fun submitFocusOrder(order: FocusOrder)

    /**
     * 清除当前投递的焦点顺序与当前项；页面离开、章节切换、重排前调用，避免旧焦点树残留到
     * 下一页。无现存焦点树时为静默空操作。
     */
    fun clearFocusOrder()

    /**
     * 上报当前聚焦项；读屏焦点移动 / 手势落点命中一项时调用。
     *
     * @param index 当前项在已提交朗读顺序中的 0 起下标；越界（`< 0` 或 ≥ 顺序长度）时实现层
     *   不得投递非法项、不得抛异常，按「无聚焦项」静默收口。
     * @param item 当前聚焦项；`null` 表示当前无聚焦项（如焦点离开阅读页）。
     */
    fun setCurrentFocus(index: Int, item: FocusItem?)
}

/**
 * 内存假实现：最近一次焦点序、当前聚焦项与清除标记落内存，供 core 单测注入断言。
 *
 * 为什么暴露只读快照而不是内部表：测试只经端口方法增删状态，断言时读不可变视图，避免绕过
 * 投递语义直接改表。越界下标在 [setCurrentFocus] 内拒绝写入，当前项回退为无聚焦态。
 */
class FakeReadingFocusPort : ReadingFocusPort {

    private var lastOrder: FocusOrder? = null
    private var currentIndex: Int = -1
    private var currentItem: FocusItem? = null
    private var cleared: Boolean = false

    override fun submitFocusOrder(order: FocusOrder) {
        lastOrder = order
        cleared = false
        // 提交新整表后旧当前项不再属于新序，回退为无聚焦项，避免悬挂到旧条目。
        currentIndex = -1
        currentItem = null
    }

    override fun clearFocusOrder() {
        lastOrder = null
        currentIndex = -1
        currentItem = null
        cleared = true
    }

    override fun setCurrentFocus(index: Int, item: FocusItem?) {
        if (index < 0) {
            // 越界负下标：按无聚焦项收口，不保留旧当前项。
            currentIndex = -1
            currentItem = null
            return
        }
        val bound = focusBound()
        if (bound >= 0 && index >= bound) {
            // 下标超出已提交顺序长度：不投递非法项，回退无聚焦态。
            currentIndex = -1
            currentItem = null
            return
        }
        currentIndex = index
        currentItem = item
    }

    /** 当前已提交顺序可容纳的下标上界；无已提交序返回 -1（不做上界校验）。 */
    private fun focusBound(): Int {
        val order = lastOrder ?: return -1
        return when (order) {
            is FocusOrder.Ready -> order.mainFlow.size + order.floating.size
            is FocusOrder.EmptyInput, is FocusOrder.AllDecorative -> 0
        }
    }

    /** 最近一次提交的焦点序快照；未提交或已清除返回 `null`。 */
    fun snapshotOrder(): FocusOrder? = lastOrder

    /** 当前聚焦项下标；无聚焦项返回 -1。 */
    fun snapshotCurrentIndex(): Int = currentIndex

    /** 当前聚焦项快照；无聚焦项返回 `null`。 */
    fun snapshotCurrentItem(): FocusItem? = currentItem

    /** 最近一次清树是否生效过；供断言「离开页面已清树」。 */
    fun snapshotCleared(): Boolean = cleared
}
