package io.legado.app.ui.book.read

import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import io.legado.app.R
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.InkView
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.utils.dpToPx
import io.legado.app.utils.toastOnUi
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/**
 * 墨笔工具条与辉光控制器：手写批注模式进出、四色 / 线宽滑杆 / 橡皮撤销完成按钮、
 * 退出瞬时光与批注笔迹落盘收口在此。纯搬移自 [ReadBookActivity]，外观参数与动画
 * 数值逐字保留；宿主视图经 [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class InkToolbarController(private val activity: ReadBookActivity) {

    internal var isInkMode: Boolean = false
    // 最近一次请求加载的页 key；主线程读写，后台回灌时据此丢弃过期结果
    private var inkLoadedKey: String? = null
    // 视图里墨迹实际所属的页 key；仅主线程在回灌成功后回填，供落盘时对口径
    private var viewKey: String? = null
    // 页面已销毁收口标记：在途读盘回灌据此丢弃，不再触碰已销毁视图
    private var closed = false

    // 复用仓内既有单线程执行器：写盘/读盘按提交顺序串行排队，杜绝并发覆盖与乱序回灌
    private val ioExecutor: ExecutorService get() = ReadBook.executor
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var inkDotRed: View
    private lateinit var inkDotBlue: View
    private lateinit var inkDotYellow: View
    private lateinit var inkDotGray: View
    private lateinit var inkWidthPreview: View
    private lateinit var inkWidthLine: View
    private lateinit var inkBtnEraser: TextView
    private lateinit var inkBtnUndo: TextView
    private lateinit var inkBtnDone: TextView

    val toolbar: LinearLayout by lazy { buildInkToolbar() }

    /**
     * 手写批注：在书页上直接写，不跳转
     */
    fun startHandAnnotation() {
        if (isInkMode) {
            exitInkMode()
            return
        }
        if (ReadBook.book == null) return
        activity.inkView.visibility = View.VISIBLE
        toolbar.visibility = View.VISIBLE
        activity.inkView.inputEnabled = true
        activity.readView.translationY = 4f * activity.resources.displayMetrics.density
        isInkMode = true
        bindInkToolbar()
        loadInk()
        activity.toastOnUi("手写批注已开启，再点菜单退出")
    }

    /**
     * 重建原 ink_toolbar 工具条：四色墨点 + 线宽滑杆 + 橡皮 / 撤销 / 完成。
     * 懒持有首次装配时创建，子项字段回填给 [bindInkToolbar] 接事件；外观参数对照旧 XML 逐项复原。
     */
    private fun buildInkToolbar(): LinearLayout {
        fun inkDot(color: Int, marginEndDp: Int): View = View(activity).apply {
            background = activity.resources.getDrawable(R.drawable.ink_dot, activity.theme).mutate()
            backgroundTintList = ColorStateList.valueOf(color)
            layoutParams = LinearLayout.LayoutParams(18.dpToPx(), 18.dpToPx()).apply {
                marginEnd = marginEndDp.dpToPx()
            }
        }
        inkDotRed = inkDot(InkView.INK_RED, 8)
        inkDotBlue = inkDot(InkView.INK_BLUE, 8)
        inkDotYellow = inkDot(InkView.INK_YELLOW, 8)
        inkDotGray = inkDot(InkView.INK_GRAY, 12)

        inkWidthPreview = View(activity).apply {
            setBackgroundColor(ComponentTokens.inkPreviewTrack.toArgb())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, 3.dpToPx(), Gravity.TOP or Gravity.CENTER_HORIZONTAL
            )
        }
        inkWidthLine = View(activity).apply {
            // 保持旧壳原值 0x5C4F3A（alpha=0 的透明线）：调色板无等值透明槽，换色会改变观感，故不 token 化。
            setBackgroundColor(0x5C4F3A)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, 1.dpToPx(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            )
        }
        val widthBox = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(104.dpToPx(), 30.dpToPx()).apply {
                marginEnd = 8.dpToPx()
            }
            addView(inkWidthPreview)
            addView(inkWidthLine)
        }

        fun toolButton(text: String): TextView = TextView(activity).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = INK_TOOL_BUTTON_TEXT_SIZE_SP
            setTextColor(activity.resources.getColor(R.color.ink_text_primary, activity.theme))
            setPadding(10.dpToPx(), 6.dpToPx(), 10.dpToPx(), 6.dpToPx())
        }
        inkBtnEraser = toolButton("橡")
        inkBtnUndo = toolButton("撤")
        inkBtnDone = toolButton("✓")

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = activity.resources.getDrawable(R.drawable.bg_ink_bar, activity.theme)
            setPadding(10.dpToPx(), 6.dpToPx(), 6.dpToPx(), 6.dpToPx())
            visibility = View.GONE
            addView(inkDotRed)
            addView(inkDotBlue)
            addView(inkDotYellow)
            addView(inkDotGray)
            addView(widthBox)
            addView(inkBtnEraser)
            addView(inkBtnUndo)
            addView(inkBtnDone)
        }
    }

    private fun bindInkToolbar() = run {
        // 四色圆点内联，不弹 ColorPicker
        listOf(
            inkDotRed to InkView.INK_RED,
            inkDotBlue to InkView.INK_BLUE,
            inkDotYellow to InkView.INK_YELLOW,
            inkDotGray to InkView.INK_GRAY
        ).forEach { (dot, color) ->
            dot.setOnClickListener {
                activity.inkView.eraser = false
                activity.inkView.brushColor = color
            }
        }

        inkBtnEraser.setOnClickListener {
            activity.inkView.eraser = !activity.inkView.eraser
        }
        inkBtnUndo.setOnClickListener { activity.inkView.undo() }
        inkBtnDone.setOnClickListener { exitInkMode() }

        // 线宽不是 SeekBar：一根淡墨横线，手指在线上滑，线上方预览同宽笔画段
        val density = activity.resources.displayMetrics.density
        inkWidthLine.setOnTouchListener { v, e ->
            val wpx = v.width.toFloat().coerceAtLeast(1f)
            val ratio = (e.x / wpx).coerceIn(0f, 1f)
            val dp = INK_BRUSH_MIN_DP + INK_BRUSH_RANGE_DP * ratio
            val px = dp * density
            activity.inkView.brushWidth = px
            val lp = inkWidthPreview.layoutParams
            lp.height = px.toInt().coerceAtLeast(1)
            inkWidthPreview.layoutParams = lp
            true
        }
    }

    private fun exitInkMode() {
        if (!isInkMode) return
        isInkMode = false
        activity.inkView.inputEnabled = false
        saveInk()
        flashGold()
        activity.inkView.visibility = View.GONE
        toolbar.visibility = View.GONE
        activity.readView.translationY = 0f
    }

    /** 完成退出那一瞬：最外圈闪一圈弱金光，表示已写进本地 */
    private fun flashGold() {
        val box = activity.window.decorView as? ViewGroup ?: return
        val glow = View(activity)
        glow.setBackgroundColor(ComponentPalette.BRAND_GOLD.toInt())
        glow.alpha = 0f
        box.addView(glow, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        glow.animate().alpha(GLOW_PEAK_ALPHA).setDuration(GLOW_FADE_IN_DURATION_MS).withEndAction {
            glow.animate().alpha(0f).setDuration(GLOW_FADE_OUT_DURATION_MS).withEndAction {
                box.removeView(glow)
            }
        }
    }

    private fun inkKey(): String {
        val book = ReadBook.book ?: return "unknown"
        return "${book.bookUrl.hashCode()}_${ReadBook.durChapterIndex}_${ReadBook.durPageIndex}"
    }

    fun loadInk() {
        val key = inkKey()
        inkLoadedKey = key
        ioExecutor.execute {
            val dir = File(activity.filesDir, "ink").apply { mkdirs() }
            val f = File(dir, "$key.json")
            val json = if (f.exists()) f.readText() else null
            // 反序列化也放后台：主线程只做灌视图，翻页热路径不再解析 JSON
            val parsed = activity.inkView.parseStrokes(json)
            mainHandler.post {
                // 已销毁、已退出墨笔模式，或快速翻页/章节切换后 key 已变：丢弃过期回灌，防止错页串墨
                if (closed || !isInkMode || inkLoadedKey != key) return@post
                activity.inkView.applyStrokes(parsed)
                viewKey = key
            }
        }
    }

    fun saveInk() {
        submitSave()
    }

    /** 提交一次后台落盘；返回 Future 供销毁路径 join 最末次写，不丢墨迹 */
    private fun submitSave(): Future<*>? {
        val key = viewKey ?: inkLoadedKey ?: return null
        // 主线程只取有无墨迹标记与笔画深快照；序列化与磁盘 IO 均在后台串行队列完成
        val hasInk = activity.inkView.hasInk()
        val snapshot = if (hasInk) activity.inkView.snapshotStrokes() else null
        // 视图尚未回灌到本页时（加载在途）不动旧文件，避免空屏误删上一页已落盘墨迹
        val viewReady = viewKey != null
        return ioExecutor.submit(Callable<Unit> {
            val dir = File(activity.filesDir, "ink").apply { mkdirs() }
            val f = File(dir, "$key.json")
            if (hasInk && snapshot != null) {
                f.writeText(activity.inkView.strokesToJson(snapshot))
            } else if (viewReady && f.exists()) {
                f.delete()
            }
        })
    }

    /**
     * 退出页面收口：提交最末次落盘并短等其完成；只等本次写，不把读盘反序列化压回主线程。
     * 等待预算收紧到覆盖「线程空闲时的一次落盘 + 队首一条短解析」，超时即放行，任务仍在后台跑完。
     */
    fun close() {
        closed = true
        if (isInkMode) {
            val future = submitSave()
            try {
                future?.get(CLOSE_FLUSH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (_: Exception) {
                // 销毁路径不长等：超时或中断即放弃等待，队列任务仍在后台跑完
            }
        }
        mainHandler.removeCallbacksAndMessages(null)
    }

    private companion object {
        // 墨笔工具条：按钮字号（sp）与滑杆线宽公式（基准 dp + 量程 dp × 比例），与旧壳直写数值逐字等价。
        const val INK_TOOL_BUTTON_TEXT_SIZE_SP = 13f
        const val INK_BRUSH_MIN_DP = 1.5f
        const val INK_BRUSH_RANGE_DP = 6.5f

        // 退出墨笔辉光：淡入/淡出时长（ms）与峰值透明度；与旧壳动画数值逐字等价。
        const val GLOW_FADE_IN_DURATION_MS = 90L
        const val GLOW_FADE_OUT_DURATION_MS = 120L
        const val GLOW_PEAK_ALPHA = 0.16f

        // 销毁收口短等最末次落盘的预算（ms）：快照已在提交前取好，后台只剩写盘；300ms 覆盖空闲线程的
        // 一次落盘与队首短解析，超时即放弃等待，防止主线程销毁路径被排队拥堵长时间拖住；任务仍在后台跑完。
        const val CLOSE_FLUSH_TIMEOUT_MS = 300L
    }
}
