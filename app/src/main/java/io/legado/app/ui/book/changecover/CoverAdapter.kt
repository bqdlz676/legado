package io.legado.app.ui.book.changecover

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.base.adapter.ComposeRowAdapter
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.components.list.CoverCell
import io.legado.app.ui.components.list.CoverCellVariant

/**
 * 换封面候选网格适配器（Compose 通道）。
 *
 * 迁移前：`DiffRecyclerAdapter<SearchBook, ItemCoverBinding>`，行绑 `item_cover.xml`。
 * 迁移后：[ComposeRowAdapter] 挂 F8 [CoverCell]（COVER_BANNER 横幅封面变体）。
 * 交互原样保留：整格点击 → [CallBack.changeTo]，回传候选封面 URL（空串兜底同旧逻辑）。
 *
 * 封面图片：旧 Glide 加载在本批暂以组件占位底衬承接（画笔为 null），真实封面解码随图片
 * 承载阶段统一接回；行结构 / 名称 / 点击行为不退化。
 */
class CoverAdapter(context: Context, val callBack: CallBack) :
    ComposeRowAdapter<SearchBook>(
        context = context,
        content = { item, _ ->
            CoverCell(
                title = item.originName,
                variant = CoverCellVariant.COVER_BANNER,
                modifier = Modifier.fillMaxWidth(),
                onRow = { callBack.changeTo(item.coverUrl ?: "") },
            )
        },
    ) {

    override val diffItemCallback: DiffUtil.ItemCallback<SearchBook> =
        object : DiffUtil.ItemCallback<SearchBook>() {
            override fun areItemsTheSame(oldItem: SearchBook, newItem: SearchBook): Boolean =
                oldItem.bookUrl == newItem.bookUrl

            override fun areContentsTheSame(oldItem: SearchBook, newItem: SearchBook): Boolean =
                oldItem.originName == newItem.originName && oldItem.coverUrl == newItem.coverUrl
        }

    interface CallBack {
        fun changeTo(coverUrl: String)
    }
}
