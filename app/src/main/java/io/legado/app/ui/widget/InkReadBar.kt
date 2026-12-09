package io.legado.app.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import android.widget.FrameLayout
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.lib.theme.secondaryTextColor

/**
 * 落文 · 阅读页顶栏
 *
 * 不是 Material AppBar，也不带 Toolbar 菜单。只是一条贴纸面的横栏：
 * 左侧章节名、右侧「书源」小字，底边一条 1px 古铜细线，左端一枚朱砂小印。
 *
 * 文字由本栏自绘（不挂 XML 子 View）：章节名 / 章节源地址都是宿主灌入的数据，
 * 取值口径——章节名取 `ReadBook.curTextChapter?.title`；源地址取
 * `TextChapter.chapter.getAbsoluteURL()`（原始地址为 `chapter.url`）。
 * 本栏不直读阅读模型单例，避免底座控件反向依赖阅读层。
 */
class InkReadBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val density = context.resources.displayMetrics.density
    private val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = density
        color = 0x2E8B6914
    }
    private val sealPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFC23B2E.toInt()
    }

    /** 章节名（左）；空串 / null 时不绘。 */
    var chapterName: CharSequence? = null

    /** 章节源地址（右，小字）；空串 / null 时不绘。 */
    var chapterUrl: CharSequence? = null

    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.SERIF
        textSize = 15f * density
    }
    private val urlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.SERIF
        textSize = 10f * density
    }

    /** 名称 / 链接着色；null 表示未被外部指定，回落到主题主 / 次文字色。 */
    private var nameColor: Int? = null
    private var urlColor: Int? = null

    init {
        setWillNotDraw(false)
        clipToPadding = false
        ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
            v.updatePadding(top = top)
            insets
        }
    }

    /** 兼容旧 TitleBar 的调用签名：整条横栏即为可点区域 */
    val toolbar: View
        get() = this

    /** 兼容旧 TitleBar 的调用签名：书名，留作后续副标题使用 */
    var title: CharSequence? = null

    /**
     * 兼容旧 TitleBar 的调用签名：给本栏章节名 / 章节源链接着色。
     *
     * 旧实现按 `R.id.tv_chapter_name` / `R.id.tv_chapter_url` 回查旧阅读菜单布局
     * （view_read_menu.xml）里的 TextView；该布局随旧横排阅读通道一并删除，对应
     * id 已不复存在。本栏文字自绘，颜色直接落在自有名 / 链接 Paint 上，不再回查 XML。
     */
    fun setTextColor(color: Int) {
        nameColor = color
        urlColor = color
        namePaint.color = color
        urlPaint.color = color
        invalidate()
    }

    /** 兼容旧 TitleBar 的调用签名（旧代码给 Toolbar 图标上色），此处无图标，忽略 */
    fun setColorFilter(color: Int) = Unit

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bottom = height.toFloat()
        val y = bottom - hairPaint.strokeWidth / 2f
        canvas.drawLine(0f, y, width.toFloat(), y, hairPaint)
        canvas.drawRect(0f, y - 5f * density, 13f * density, y, sealPaint)

        if (height <= 0) return
        val cy = paddingTop + (height - paddingTop) / 2f

        val name = chapterName?.toString().orEmpty()
        if (name.isNotEmpty()) {
            namePaint.color = nameColor ?: context.primaryTextColor
            canvas.drawText(name, 16f * density, cy + namePaint.textSize * 0.35f, namePaint)
        }

        val url = chapterUrl?.toString().orEmpty()
        if (url.isNotEmpty()) {
            urlPaint.color = urlColor ?: context.secondaryTextColor
            val urlWidth = urlPaint.measureText(url)
            canvas.drawText(
                url,
                width - 16f * density - urlWidth,
                cy + urlPaint.textSize * 0.35f,
                urlPaint,
            )
        }
    }
}
