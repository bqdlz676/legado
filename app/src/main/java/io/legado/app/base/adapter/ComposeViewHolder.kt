package io.legado.app.base.adapter

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.recyclerview.widget.RecyclerView

/**
 * Compose 列表行承载 ViewHolder（过渡桥件，随旧适配器基类一并退役）。
 *
 * 背景：旧地基 [DiffRecyclerAdapter] 的泛型把 ViewHolder 绑死到 ViewBinding，纯 Compose
 * 行进不了同一 RecyclerView。本类给出第二种行载体：内部持 [ComposeView]，行组合由适配器
 * 经 [setContent] 注入。
 *
 * 退役口径：界面皮全量重写后列表统一走 LazyColumn，本类删除，不长期保留双轨。
 */
class ComposeViewHolder(parent: ViewGroup) : RecyclerView.ViewHolder(ComposeView(parent.context)) {

    private val composeView = itemView as ComposeView

    /** 注入行组合内容；每次绑定时调用，行内状态由 Compose 侧自管。 */
    fun setContent(content: @Composable () -> Unit) {
        composeView.setContent(content)
    }

    /** 回收时释放组合，打断 Composition 对 item 闭包的引用，避免泄漏。 */
    fun release() {
        composeView.disposeComposition()
    }
}
