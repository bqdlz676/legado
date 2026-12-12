package io.legado.app.ui.components

import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * 浮层内容槽的判定（切片-11 B8「加载 / 空 / 离线三态」的**判定**部分，与渲染分离）。
 *
 * 〔为什么从组件里抽出来〕原来这三态是 `InkBottomSheet` 里的一段 `when (state)`，
 * 判定（该不该出空态、离线要不要给重试）和渲染（文字、按钮长什么样）搅在一起，
 * 于是"离线有回调走重试、没回调用纯提示"这条规矩只能靠读代码确认，测不了。
 * 抽成纯函数后：判定可断言，渲染只剩照槽位画。
 *
 * 〔与 core 的关系〕这里不碰状态机，只读契约枚举 [ComponentVisualState]；DISABLED 不是内容态，
 * 它照样显示内容（只是压淡），所以落到 [Content]。
 */
sealed interface SheetSlot {

    /** 正常内容（含 DISABLED：禁用只是压淡，内容还是要显示）。 */
    object Content : SheetSlot

    /** 加载：三金点。 */
    object Loading : SheetSlot

    /** 空数据：不出内容，出空态。 */
    object Empty : SheetSlot

    /**
     * 离线：有宿主重试回调就给按钮，没有就纯提示。
     *
     * @param onAction 宿主重试入口；null 表示没接，渲染侧必须走纯提示分支
     */
    data class Offline(val onAction: (() -> Unit)?) : SheetSlot

    companion object {

        /**
         * 状态 + 是否有重试回调 → 内容槽。
         *
         * 优先级：加载 > 空 > 离线 > 内容。为什么加载压过空：加载中的空数据是"还没来"，
         * 报"暂无"等于提前宣判，用户会以为真没有。
         */
        fun resolve(state: ComponentVisualState, onRetry: (() -> Unit)?): SheetSlot = when (state) {
            ComponentVisualState.LOADING -> Loading
            ComponentVisualState.EMPTY -> Empty
            ComponentVisualState.OFFLINE -> Offline(onRetry)
            else -> Content
        }
    }
}
