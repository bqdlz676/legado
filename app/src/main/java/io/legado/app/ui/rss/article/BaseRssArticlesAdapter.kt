package io.legado.app.ui.rss.article

import android.content.Context
import android.widget.ImageView
import androidx.recyclerview.widget.DiffUtil
import androidx.viewbinding.ViewBinding
import com.bumptech.glide.Glide
import io.legado.app.base.adapter.RecyclerAdapter
import io.legado.app.data.entities.RssArticle

abstract class BaseRssArticlesAdapter<VB : ViewBinding>(context: Context, val callBack: CallBack) :
    RecyclerAdapter<RssArticle, VB>(context) {
    protected fun clearImage(imageView: ImageView) {
        Glide.with(context).clear(imageView)
        imageView.setImageDrawable(null)
    }

    /**
     * 文章列表差异化更新回调（旧 `RssArticlesFragment` 内联 `DiffUtil.ItemCallback` 随碎片下线后，
     * 契约收口到适配器层）：条目同键按 `link` 判定；图片变化整行重建，已读变化走 `"read"` 轻量载荷，
     * 标题变化走 `"title"` 载荷。
     */
    val diffCallback: DiffUtil.ItemCallback<RssArticle> = object : DiffUtil.ItemCallback<RssArticle>() {
        override fun areItemsTheSame(oldItem: RssArticle, newItem: RssArticle): Boolean =
            oldItem.link == newItem.link

        override fun areContentsTheSame(oldItem: RssArticle, newItem: RssArticle): Boolean =
            oldItem.title == newItem.title && oldItem.image == newItem.image && oldItem.read == newItem.read

        override fun getChangePayload(oldItem: RssArticle, newItem: RssArticle): Any? =
            if (oldItem.image != newItem.image) null
            else if (oldItem.read != newItem.read) "read"
            else if (oldItem.title != newItem.title) "title" else null
    }

    interface CallBack {
        val isGridLayout: Boolean
        fun readRss(rssArticle: RssArticle)
    }
}
