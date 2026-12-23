package io.legado.app.ui.components.list

import android.content.Context
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.Drawable
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.widget.AppCompatImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import io.legado.app.help.book.BookHelp
import io.legado.app.help.glide.progress.ProgressManager
import io.legado.app.model.BookCover
import io.legado.app.model.ReadManga
import io.legado.app.utils.printOnDebug

/**
 * 漫画页图 · Glide 互操作桥件。
 *
 * 口径回源旧链 `recyclerview/MangaVH.kt#loadImageWithRetry`（L61-146）与
 * `recyclerview/MangaAdapter.kt`（L84-129）：URL → 本地缓存文件解析 →
 * [BookCover.loadManga] 请求 → 成功 / 失败回调闭环；缩放类型、色彩矩阵、变换
 * 逐条对齐旧 VH，不在桥件内新造解码器或缓存策略。
 *
 * 能力保留：
 *  - 长按保存：旧链挂在 `WebtoonRecyclerView.longTapListener`（ReadMangaActivity L83-95），
 *    本桥件把触摸长按落到图片 View 上，回调 [onLongPressSave] 回传当前页 URL；
 *    是否允许长按保存的开关口径仍由宿主（旧链为 `AppConfig.mangaLongClickSaveImage`）裁决。
 *  - 双击缩放：旧链双击确认 / 缩放算法在 `WebtoonRecyclerView`（L237-365），
 *    本桥件只把双击事件经 [onDoubleTap] 上抛，缩放控制器由宿主列表挂载；
 *    桥件不复制 RV 的缩放 / 平移算法。
 *
 * 内存口径：位图只在绑定到本 View 时由 Glide 解码；桥件不批量解码整章图片，
 * 不持有全章 Bitmap 列表。预加载沿用旧链 `RecyclerViewPreloader` 的磁盘预热口径，
 * 不在此件内放大窗口。
 */
@Composable
fun MangaGlideImage(
    imageUrl: String,
    /** 重试序号：宿主点重试后自增，驱动本件重新发起请求；不参与请求构造。 */
    retryNonce: Int,
    transformation: BitmapTransformation?,
    colorFilter: ColorMatrixColorFilter?,
    isHorizontal: Boolean,
    isLastImage: Boolean,
    onOutcome: (isError: Boolean, progress: Int) -> Unit,
    onLongPressSave: (String) -> Unit,
    onDoubleTap: (MotionEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 持有触摸回调，避免每次重组重建 GestureDetector；URL 与回调在 update 块内刷新。
    val gesture = remember { MangaGesture() }

    AndroidView(
        factory = { ctx ->
            AppCompatImageView(ctx).apply {
                adjustViewBounds = true
                gesture.attach(this)
            }
        },
        update = { iv ->
            gesture.url = imageUrl
            gesture.longPressSave = onLongPressSave
            gesture.doubleTap = onDoubleTap
            // retryNonce 变化触发重组后进入本块：重新走一遍绑定请求，等价旧链重试按钮
            // 回调里再次调用 loadImageWithRetry（MangaAdapter L95-103）。
            bindMangaImage(
                iv = iv,
                url = imageUrl,
                transformation = transformation,
                colorFilter = colorFilter,
                isHorizontal = isHorizontal,
                isLastImage = isLastImage,
                onOutcome = onOutcome,
            )
        },
        onRelease = { iv ->
            // 回收口径对齐旧链 onViewRecycled（MangaAdapter L180-193）：清 Glide 请求、摘进度监听。
            (iv.tag as? String)?.let { ProgressManager.removeListener(it) }
            Glide.with(iv.context).clear(iv)
        },
        modifier = modifier,
    )
}

/** 触摸状态持有者：长按 / 双击回调可在重组间刷新，检测器只建一次。 */
private class MangaGesture {
    var url: String = ""
    var longPressSave: (String) -> Unit = {}
    var doubleTap: (MotionEvent) -> Unit = {}

    fun attach(iv: AppCompatImageView) {
        val detector = GestureDetector(iv.context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(e: MotionEvent) {
                longPressSave(url)
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                doubleTap(e)
                return true
            }
        })
        iv.setOnTouchListener { _, e -> detector.onTouchEvent(e); false }
    }
}

/**
 * 绑定图片请求；逐条对齐旧 `MangaVH.loadImageWithRetry`。
 *
 * 旧链步骤：L68-71 进度覆盖层显隐 → L72-76 摘 / 挂进度监听 → L78 打 tag →
 * L79-83 `BookCover.loadManga` → L84-141 成功 / 失败 RequestListener。
 */
private fun bindMangaImage(
    iv: AppCompatImageView,
    url: String,
    transformation: BitmapTransformation?,
    colorFilter: ColorMatrixColorFilter?,
    isHorizontal: Boolean,
    isLastImage: Boolean,
    onOutcome: (isError: Boolean, progress: Int) -> Unit,
) {
    // 空地址兜底：不发请求、不崩，直接落失败态由宿主画重试覆盖层。
    if (url.isBlank()) {
        onOutcome(true, 0)
        return
    }
    val context = iv.context
    iv.tag = url
    iv.colorFilter = colorFilter

    ProgressManager.removeListener(url)
    ProgressManager.addListener(url) { _, percentage, _, _ ->
        onOutcome(false, percentage)
    }

    try {
        BookCover.loadManga(
            context = context,
            path = mangaImagePath(context, url),
            sourceOrigin = ReadManga.book?.origin,
            transformation = transformation,
        ).addListener(object : RequestListener<Drawable> {
            override fun onLoadFailed(
                e: GlideException?,
                model: Any?,
                target: Target<Drawable>,
                isFirstResource: Boolean,
            ): Boolean {
                onOutcome(true, 0)
                return false
            }

            override fun onResourceReady(
                resource: Drawable,
                model: Any,
                target: Target<Drawable>?,
                dataSource: DataSource,
                isFirstResource: Boolean,
            ): Boolean {
                applyViewRules(iv, isHorizontal, isLastImage)
                onOutcome(false, 100)
                return false
            }
        }).into(iv)
    } catch (e: Exception) {
        e.printOnDebug()
        onOutcome(true, 0)
    }
}

/**
 * 缩放 / 布局规则对齐旧 `MangaVH.onResourceReady`（L109-138）：
 *  - 纵向：末张图高度 WRAP_CONTENT 且最小高度 2/3 屏高；其余 MATCH_PARENT；scaleType FIT_CENTER（W8：禁止 FIT_XY 拉伸变形）；
 *  - 横向：整页 MATCH_PARENT、居中；scaleType FIT_CENTER。
 * Compose 行件根容器承担旧链 itemView 的角色，这里只在图片 View 上落 scaleType / 最小高度 / 重力。
 */
private fun applyViewRules(iv: AppCompatImageView, isHorizontal: Boolean, isLastImage: Boolean) {
    val minHeight = iv.context.resources.displayMetrics.heightPixels * 2 / 3
    val params = iv.layoutParams as? FrameLayout.LayoutParams
    if (isHorizontal) {
        iv.minimumHeight = 0
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        params?.let {
            it.height = FrameLayout.LayoutParams.MATCH_PARENT
            it.gravity = Gravity.CENTER
        }
    } else {
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        params?.let {
            it.gravity = Gravity.NO_GRAVITY
            if (isLastImage) {
                iv.minimumHeight = minHeight
                it.height = FrameLayout.LayoutParams.WRAP_CONTENT
            } else {
                iv.minimumHeight = 0
                it.height = FrameLayout.LayoutParams.MATCH_PARENT
            }
        }
    }
}

/**
 * 本地缓存文件解析，对齐旧 `MangaVH.mangaImagePath`（L31-34）：
 * 当前书本地图片文件存在则取绝对路径，否则回原 URL（网络 / data: / content 由 ImageLoader 判定）。
 */
private fun mangaImagePath(context: Context, imageUrl: String): String {
    val book = ReadManga.book ?: return imageUrl
    return BookHelp.getImage(book, imageUrl).takeIf { it.isFile }?.absolutePath ?: imageUrl
}
