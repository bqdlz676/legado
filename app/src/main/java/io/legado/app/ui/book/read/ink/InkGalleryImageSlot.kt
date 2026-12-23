package io.legado.app.ui.book.read.ink

import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.request.RequestOptions
import io.legado.app.R
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isLocal
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.model.ImageProvider
import io.legado.app.model.ReadBook
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 图集浮层图片槽位：把 [InkGallerySlotCore] 裁决出的目标交到既有图片通道上屏。
 *
 * 加载通道口径回源旧面 `PhotoDialog`（`ui/widget/dialog/PhotoDialog.kt:55-79`），三段回退顺序不变：
 *  1. `ImageProvider.get(src)` LRU 缓存命中 → `setImageBitmap`；
 *  2. 当前书本地缓存文件 `BookHelp.getImage(book, src)` 存在 → Glide 加载该文件；
 *  3. 否则 Glide 按 src 加载（网络 / data: / content / 相对路径由 `ImageLoader` 内部判定）。
 *
 * 边界口径：
 *  - 不新增第三方依赖：加载器沿用既有 Glide 门面 `ImageLoader`；
 *  - 不改 `PhotoDialog` 既有行为：本件只复用其只读通道（`ImageProvider` / `BookHelp` / `ImageLoader` /
 *    `BookCover.defaultDrawable`），不动其 DialogFragment 挂载与错误占位口径；
 *  - 不新造解码器：位图解码仍在 `ImageProvider` / Glide 内部完成；
 *  - 非 Ready 态（空图集 / 越界 / 地址空白）给可见占位，不留空白浮层。
 *
 * 本件持 `AndroidView` / `ImageView` / Glide，属 Android 依赖面，**纯 JVM 不可测**；
 * 裁决口径全在 [InkGallerySlotCore]，单测见 `InkGallerySlotCoreTest`。
 */
@Composable
fun InkGalleryImageSlot(
    state: InkImageGalleryState,
    modifier: Modifier = Modifier,
) {
    val target = InkGallerySlotCore.resolve(state.refs, state.index)
    InkGalleryImageSlot(target = target, modifier = modifier)
}

/**
 * 按裁决结果出图 / 出占位。
 *
 * @param target core 裁决出的槽位目标。
 */
@Composable
fun InkGalleryImageSlot(
    target: InkGallerySlotTarget,
    modifier: Modifier = Modifier,
) {
    when (target.state) {
        InkSlotState.Empty -> SlotPlaceholder("图集暂无图片", modifier)
        InkSlotState.Out -> SlotPlaceholder("图片序号已失效", modifier)
        InkSlotState.Blank -> SlotPlaceholder("图片地址缺失", modifier)
        InkSlotState.Ready -> GalleryImage(target.src, modifier)
    }
}

/** 非 Ready 态可见占位：底色 + 居中引导文案，不允许空白浮层。 */
@Composable
private fun SlotPlaceholder(message: String, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        InkEmptyState(message = message, compact = true)
    }
}

/** Ready 态：AndroidView 挂 ImageView，经既有 Glide 通道取位图上屏。 */
@Composable
private fun GalleryImage(src: String, modifier: Modifier) {
    AndroidView(
        factory = { context ->
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        },
        update = { imageView ->
            bindGalleryImage(imageView, src)
        },
        modifier = modifier.fillMaxSize(),
    )
}

/**
 * 绑定图片请求；口径对齐旧面 `PhotoDialog.kt:55-79`。
 *
 * 失败占位统一走 `R.drawable.image_loading_error`（内嵌资源），**不用** `BookCover.defaultDrawable`
 * ——后者是 `lateinit var`，未初始化时取用会抛 `UninitializedPropertyAccessException`，
 * 违反"不崩"。
 */
private fun bindGalleryImage(imageView: ImageView, src: String) {
    // 1) LRU 缓存命中（口径同 PhotoDialog.kt:55-58）
    ImageProvider.get(src)?.let { bitmap ->
        imageView.setImageBitmap(bitmap)
        return
    }
    val context = imageView.context

    // 2) 当前书本地缓存文件（口径同 PhotoDialog.kt:60-69）
    val book = ReadBook.book
    val file = if (book != null) BookHelp.getImage(book, src) else null
    if (file?.exists() == true) {
        ImageLoader.load(context, file)
            .error(R.drawable.image_loading_error)
            .dontTransform()
            .downsample(DownsampleStrategy.NONE)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .into(imageView)
        return
    }

    // 3) 网络 / 内嵌地址（口径同 PhotoDialog.kt:70-79）
    //    sourceOrigin 取当前书源 URL：优先 ReadBook.bookSource.bookSourceUrl，回落非本地书的
    //    book.origin；经 OkHttpModelLoader.sourceOriginOption 交 OkHttpStreamFetcher →
    //    SourceHelp / AnalyzeUrl 补 Referer 等请求头。本地书 / 书源未装载时为空，请求保持
    //    原样，不塞假地址。
    val sourceOrigin = gallerySourceOrigin()
    val networkRequest = ImageLoader.load(context, src)
    if (!sourceOrigin.isNullOrBlank()) {
        networkRequest.apply(RequestOptions().set(OkHttpModelLoader.sourceOriginOption, sourceOrigin))
    }
    networkRequest
        .error(R.drawable.image_loading_error)
        .dontTransform()
        .downsample(DownsampleStrategy.NONE)
        .into(imageView)
}

/**
 * 解析当前图集图片所属书源 URL（Glide `sourceOriginOption` 入参）。
 *
 * 取数口径：`ReadBook.bookSource?.bookSourceUrl`（ReadBook.kt:187；BookSource.kt:34）→
 * 非本地书 `ReadBook.book?.origin`（Book.kt:49；本地判定 BookExtensions.kt:50-56）。
 * 两者都拿不到时回 `null`：调用侧不挂 sourceOrigin，不向源解析链路塞假地址。
 */
private fun gallerySourceOrigin(): String? {
    ReadBook.bookSource?.bookSourceUrl?.let { url ->
        if (url.isNotBlank()) return url
    }
    val book = ReadBook.book
    if (book != null && !book.isLocal) {
        book.origin.takeIf { it.isNotBlank() }?.let { return it }
    }
    return null
}
