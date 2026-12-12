package io.legado.app.ui.book.read.page.entities.column

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.Keep
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.help.book.BookHelp
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.paramPattern
import io.legado.app.model.ImageProvider
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextLine.Companion.emptyTextLine
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.book.read.page.provider.EpubDataUriImage
import io.legado.app.utils.GSON
import io.legado.app.utils.dpToPx
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx

/**
 * 图片列
 *
 * X92：解码失败不再落旧错误位图，改画与索引占位同视觉的可读占位带；
 * `data:` 内嵌 URI 直接按 base64 真解码（限尺寸降采样），不走包内资源流。
 * 占位文案只上屏绘制，不携带 charData、不进朗读 / 检索文本流。
 */
@Keep
data class ImageColumn(
    override var start: Float,
    override var end: Float,
    var src: String,
    var click: String? = null
) : BaseColumn {

    override var textLine: TextLine = emptyTextLine
    override val positionLength: Int = 1

    /** 与 ImageProvider 共享的错误兜底图同资源，用于识别解码失败回退位图。 */
    private val errorFallback: Bitmap by lazy {
        BitmapFactory.decodeResource(appCtx.resources, R.drawable.image_loading_error)
    }

    private val reviewColumn = parseImageReviewOption(src, click)?.let { (count, resolvedClick) ->
        click = resolvedClick
        ReviewColumn(start, end, count)
    }

    override fun draw(view: ContentTextView, canvas: Canvas) {
        reviewColumn?.takeUnless { textLine.isImage }?.let {
            val height = ChapterProvider.getReviewHeight(textLine.isTitle)
            val width = ChapterProvider.getReviewWidth(textLine.isTitle)
            if (height <= 0f || width <= 0f) return
            val scale = minOf(1f, (end - start) / width)
            val drawWidth = width * scale
            it.start = start + (end - start - drawWidth) / 2
            it.end = it.start + drawWidth
            it.drawToCanvas(
                canvas,
                textLine.lineBase - textLine.lineTop,
                height * scale,
                containerHeight = textLine.height,
            )
            return
        }
        val book = ReadBook.book ?: return

        val height = textLine.height
        val bitmap = resolveBitmap(book, src, (end - start).toInt(), height.toInt())
        if (bitmap == null || bitmap.isRecycled) {
            drawFailureBand(canvas, height)
            return
        }

        val rectF = if (textLine.isImage) {
            RectF(start, 0f, end, height)
        } else {
            /*以宽度为基准保持图片的原始比例叠加，当div为负数时，允许高度比字符更高*/
            val h = (end - start) / bitmap.width * bitmap.height
            val div = (height - h) / 2
            RectF(start, div, end, height - div)
        }
        kotlin.runCatching {
            canvas.drawBitmap(bitmap, null, rectF, view.imagePaint)
        }.onFailure { e ->
            appCtx.toastOnUi(e.localizedMessage)
        }
    }

    /**
     * 取解码位图。
     *  - `data:` 内嵌 URI：先查 LRU（key 用 src），未命中走 [EpubDataUriImage] 限尺寸解码；
     *  - 包内 / 外链：缓存文件不存在或解码失败（回退共享 errorBitmap）返回 null，交占位带；
     * 任何异常收口 null，不向上抛。
     */
    private fun resolveBitmap(book: Book, src: String, width: Int, height: Int): Bitmap? {
        if (EpubDataUriImage.isDataUri(src)) {
            ImageProvider.get(src)?.takeIf { !it.isRecycled }?.let { return it }
            val decoded = EpubDataUriImage.decode(src) ?: return null
            val sampled = EpubDataUriImage.decodeSampled(decoded, width, height) ?: return null
            ImageProvider.put(src, sampled)
            return sampled
        }
        val vFile = BookHelp.getImage(book, src)
        if (!vFile.exists()) return null
        val cached = runCatching {
            ImageProvider.getImage(book, src, width, height)
        }.getOrNull() ?: return null
        if (cached.isRecycled) return null
        val fallback = errorFallback
        if (fallback != null && !fallback.isRecycled && cached.sameAs(fallback)) return null
        return cached
    }

    /** 解码失败可读占位带：磨砂底 + 虚线框 + 居中短文案，视觉与索引占位行对齐；不留空白块。 */
    private fun drawFailureBand(canvas: Canvas, height: Float) {
        if (height <= 0f) return
        val band = RectF(start, 0f, end, height)
        val corner = height * 0.18f

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ReadBookConfig.textColor
            alpha = 18
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(band, corner, corner, fill)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ReadBookConfig.textColor
            alpha = 70
            style = Paint.Style.STROKE
            strokeWidth = 1f.dpToPx()
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f.dpToPx(), 4f.dpToPx()), 0f)
        }
        canvas.drawRoundRect(band, corner, corner, border)

        val label = "插图加载失败"
        val textPaint = Paint(ChapterProvider.contentPaint).apply {
            color = ReadBookConfig.textColor
            alpha = 150
            textAlign = Paint.Align.CENTER
            textSize = ChapterProvider.contentPaint.textSize.coerceAtMost(height * 0.5f)
        }
        val maxWidth = (end - start) * 0.8f
        if (textPaint.measureText(label) > maxWidth) return
        val baseline = textLine.lineBase - textLine.lineTop
        canvas.drawText(label, (start + end) / 2f, baseline, textPaint)
    }

    override fun isTouch(x: Float): Boolean {
        return x > start && x < end + 20.dpToPx()
    }

}

internal fun parseImageReviewOption(src: String, click: String?): Pair<Int, String>? {
    val matcher = paramPattern.matcher(src)
    if (!matcher.find()) return null
    val option = GSON.fromJsonObject<Map<String, String>>(
        src.substring(matcher.end())
    ).getOrNull() ?: return null
    when (option["style"]) {
        "text", "TEXT" -> Unit
        else -> return null
    }
    val count = option["reviewCount"]?.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val resolvedClick = click?.takeIf { it.isNotBlank() }
        ?: option["click"]?.takeIf { it.isNotBlank() }
        ?: return null
    return count to resolvedClick
}
