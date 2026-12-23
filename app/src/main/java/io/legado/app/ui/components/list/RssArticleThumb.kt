package io.legado.app.ui.components.list

import android.widget.ImageView
import androidx.appcompat.widget.AppCompatImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.transition.DrawableCrossFadeFactory
import io.legado.app.R
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.motion.rememberReduceMotion
import io.legado.app.utils.isAbsUrl

/**
 * RSS 文章列表缩略图 · Glide 互操作薄桥。
 *
 * 同形成例 [MangaGlideImage]：`AndroidView` 包 `AppCompatImageView`，走仓内既有 Glide
 * 单一管线（[ImageLoader] / [OkHttpModelLoader]），不另起解码器或缓存策略；本件只承担
 * 列表小图的绑定与回收清理，不带漫画页的长按保存、双击缩放等能力。
 *
 * 尺寸与降采样：槽位固定 [width]×[height]dp（默认对齐旧列表 `item_rss_article` 的
 * 110×68），请求经 [RequestOptions.override] 按槽位像素降采样解码，禁止整图进内存。
 * 加载中落列表占位图 [R.drawable.image_rss_article]，失败落内嵌破图占位
 * [R.drawable.image_loading_error]；槽位尺寸不变，列表不跳动、不出黑块；空地址直接短路，不发请求。
 *
 * 成图淡入：成功图到达走 [ComponentPalette.DURATION_IMAGE_FADE] 档交叉淡入，不硬切；
 * 减少动效档（[rememberReduceMotion]）下不挂过渡，位图直出。
 *
 * 内存口径：位图只在绑定本 View 时由 Glide 解码到 override 尺寸；列表滚出时
 * `onRelease` 清 Glide 请求，桥件不持有任何 Bitmap 列表。
 */
@Composable
fun RssArticleThumb(
    imageUrl: String,
    /** RSS 源标识：网络图相对 / 带 Cookie 取图时回源旧适配器的 sourceOrigin 选项口径。 */
    origin: String,
    modifier: Modifier = Modifier,
    width: Dp = 110.dp,
    height: Dp = 68.dp,
) {
    // 组合层先取减少动效档；update 回调非 @Composable，不能内联读 CompositionLocal。
    val reduceMotion = rememberReduceMotion()
    AndroidView(
        factory = { ctx ->
            AppCompatImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
        },
        update = { iv ->
            bindRssThumb(
                iv = iv,
                url = imageUrl,
                origin = origin,
                width = width,
                height = height,
                reduceMotion = reduceMotion,
            )
        },
        onRelease = { iv ->
            // 回收口径对齐 BaseRssArticlesAdapter.clearImage：清请求，释放位图引用。
            Glide.with(iv.context).clear(iv)
        },
        modifier = modifier,
    )
}

private fun bindRssThumb(
    iv: AppCompatImageView,
    url: String,
    origin: String,
    width: Dp,
    height: Dp,
    reduceMotion: Boolean,
) {
    // 空地址短路：不发请求、不崩；槽位仍由外层底衬占住（对齐 MangaGlideImage 空地址口径）。
    if (url.isBlank()) {
        iv.setImageDrawable(null)
        return
    }
    val density = iv.context.resources.displayMetrics.density
    val pxW = (width.value * density).toInt().coerceAtLeast(1)
    val pxH = (height.value * density).toInt().coerceAtLeast(1)

    val options = RequestOptions()
        // 降采样：解码到槽位像素，列表一次滚过几十条也不整图进内存。
        .override(pxW, pxH)
        .centerCrop()
        .placeholder(R.drawable.image_rss_article)
        // 失败态与加载中分图：失败走内嵌破图占位，槽位底衬保留不塌陷、列表不跳行。
        .error(R.drawable.image_loading_error)

    // 回源旧 RssArticlesAdapter L67-72：网络图挂 sourceOrigin，供 OkHttp 取图解析相对地址 / 头。
    if (origin.isNotBlank() && url.isAbsUrl()) {
        options.set(OkHttpModelLoader.sourceOriginOption, origin)
    }

    val request = ImageLoader.load(iv.context, url).apply(options)
    // 减少动效档直出；常规档成图 200ms 交叉淡入（占位 → 成图），不另造解码节奏。
    if (!reduceMotion) {
        val fadeFactory = DrawableCrossFadeFactory.Builder(ComponentPalette.DURATION_IMAGE_FADE)
            .setCrossFadeEnabled(true)
            .build()
        request.transition(DrawableTransitionOptions.with(fadeFactory))
    }
    request.into(iv)
}
