package io.legado.app.base.adapter

import android.content.Context
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.viewbinding.ViewBinding

/**
 * 纯 Compose 行的 RecyclerView 承接件（过渡桥件）。
 *
 * 用途：尚未迁往 LazyColumn 的旧页面，先把 Compose 行挂进真实 RecyclerView；行内容由宿主
 * 以 [content] 传入。item 模型与 Diff 相等性仍走 [diffItemCallback]，与旧通道共用同一套
 * DiffUtil，不另立比较规则。
 *
 * 长按通道：旧 VB 通道的 `registerListener` 可在行 ViewHolder 上挂长按；Compose 通道没有对应
 * 注册口，故这里补一个可选 [onLongClick]，绑定到承载行的 [ComposeViewHolder.itemView]，
 * 返回 true 表示已消费。回调签名与旧 `setOnItemLongClickListener` 口径一致。
 *
 * 退役口径：页面迁往 LazyColumn 后本件不再被引用，随旧地基（[DiffRecyclerAdapter] /
 * [ComposeViewHolder]）一并删除，不长期保留双轨。
 */
abstract class ComposeRowAdapter<ITEM>(
    context: Context,
    private val content: @Composable (item: ITEM, position: Int) -> Unit,
    private val onLongClick: ((item: ITEM, position: Int) -> Boolean)? = null,
) : DiffRecyclerAdapter<ITEM, ViewBinding>(context) {

    final override fun getItemKind(item: ITEM, position: Int) = ItemKind.COMPOSE

    final override fun composeContent(holder: ComposeViewHolder, item: ITEM) {
        holder.itemView.setOnLongClickListener {
            val current = getItem(holder.layoutPosition) ?: return@setOnLongClickListener false
            onLongClick?.invoke(current, holder.layoutPosition) ?: false
        }
        holder.setContent { content(item, holder.layoutPosition) }
    }

    // 以下旧 ViewBinding 通道在本类永不命中；给空实现占位，避免抽象外溢到宿主。

    final override fun getViewBinding(parent: ViewGroup): ViewBinding =
        throw UnsupportedOperationException("ComposeRowAdapter 仅走 Compose 通道")

    final override fun registerListener(holder: ItemViewHolder, binding: ViewBinding) = Unit

    final override fun convert(
        holder: ItemViewHolder,
        binding: ViewBinding,
        item: ITEM,
        payloads: MutableList<Any>
    ) = Unit
}
