package io.legado.app.ui2.shelfpage.state

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ShelfParams
import kotlin.math.roundToInt

/**
 * 落文 · 书脊视觉 token 单源（ui2 书架页书脊分支独占）。
 *
 * 〔为什么单源〕
 * 书脊的字号 / 字重 / 线宽 / 高度占比 / 金点尺寸 / 颜色全部收口在本件，渲染层与单测只许引用
 * 这里的常量与纯函数，禁止在 Composable 内联 hex / dp / sp 字面量。颜色真值转发既有
 * [ComponentPalette]（朱砂 TEXT_ACCENT、暖金 BRAND_GOLD、云灰 TEXT_TERTIARY、墨色 TEXT_PRIMARY），
 * 不在本件新造色值；书名 22sp / 加粗 / 线宽 2dp 转发 components 层 [ShelfParams] 既有档位，
 * 不抄第二份字面量副本。
 *
 * 〔为什么纯 JVM〕
 * 本件只持有 Double / Float / Int / Long 与纯函数，不引用 Compose / Android 类型；
 * sp ↔ dp ↔ px 换算留给渲染层，普通 JVM 单测可直接对确定输入断言确定输出。
 *
 * 〔规格出处〕
 *  - 书名竖排 22sp 墨色 Bold：切片-10:8、切片-25:19；
 *  - 书脊高 = 屏高 × 0.42：切片-25:20「宽=屏宽×0.28，高=屏高×0.42」；
 *  - 朱砂进度竖线 2dp（已读朱砂 / 未读云灰轨道）：切片-25:19；
 *  - 金点 6dp：切片-25:19「右下角落文金点 6dp」；本分支按已确认条款改为书脊上下各一枚。
 */
object ShelfSpineTokens {

    // ── 字号 / 字重 / 线宽（转发 components 既有档位，不留第二份副本） ──

    /** 竖排书名 22sp（转发 [ShelfParams.TITLE_SP_TWO_COL]）。 */
    val TITLE_SP: Double = ShelfParams.TITLE_SP_TWO_COL

    /** 书名字重加粗（转发 [ShelfParams.TITLE_BOLD]）。 */
    val TITLE_BOLD: Boolean = ShelfParams.TITLE_BOLD

    /** 书名行高（sp）：字号 + 2sp 行距，与书架主卡片竖排行高口径一致。 */
    val TITLE_LINE_HEIGHT_SP: Double = TITLE_SP + 2.0

    /** 朱砂进度竖线宽 2dp（转发 [ShelfParams.PROGRESS_LINE_WIDTH_DP]）。 */
    val PROGRESS_LINE_WIDTH_DP: Double = ShelfParams.PROGRESS_LINE_WIDTH_DP

    // ── 书脊几何（本分支专属；规格占比 / 尺寸） ──

    /** 书脊高度占屏高比例：0.42（切片-25:20）。 */
    const val SPINE_HEIGHT_SCREEN_RATIO: Float = 0.42f

    /** 书脊宽度占屏宽比例：0.28（切片-25:20「宽=屏宽×0.28」）。 */
    const val SPINE_WIDTH_SCREEN_RATIO: Float = 0.28f

    /** 书脊宽度下限 24dp：低于此值竖排书名不可读；屏宽缺失 / 异常时回落到本档。 */
    const val MIN_SPINE_WIDTH_DP: Float = 24f

    /** 上下金点直径 6dp（切片-25:19 金点 6dp）。 */
    const val GOLD_DOT_DIAMETER_DP: Float = 6f

    /** 金点距书脊上下 / 左右内缘的留白 4dp。 */
    const val GOLD_DOT_MARGIN_DP: Float = 4f

    /** 竖排书名字数上限兜底档：屏高极大时也不超出本档，避免单脊挤进过长书名。 */
    const val TITLE_MAX_CHARS: Int = 12

    /** 两枚金点 + 上下各一档边距占去的竖向预算（dp）：书名列只在剩余高度内排字。 */
    private const val DOT_RESERVE_DP: Float = 2f * GOLD_DOT_DIAMETER_DP + 2f * GOLD_DOT_MARGIN_DP

    // ── 颜色（Long ARGB，转发既有调色板；渲染层包 Color()） ──

    /** 书名墨色：转发 [ComponentPalette.TEXT_PRIMARY]。 */
    val titleColor: Long = ComponentPalette.TEXT_PRIMARY

    /** 进度已读朱砂：转发 [ComponentPalette.TEXT_ACCENT]。 */
    val progressColor: Long = ComponentPalette.TEXT_ACCENT

    /** 进度未读轨道云灰 #9B9687：转发 [ComponentPalette.TEXT_TERTIARY]。 */
    val trackColor: Long = ComponentPalette.TEXT_TERTIARY

    /** 上下金点暖金：转发 [ComponentPalette.BRAND_GOLD]。 */
    val goldDotColor: Long = ComponentPalette.BRAND_GOLD

    // ── 纯函数（无 Android / Compose 依赖，单测直断言） ──

    /**
     * 书脊高度（dp，取整）= 屏高 × [SPINE_HEIGHT_SCREEN_RATIO]，四舍五入。
     * 屏高 ≤ 0（配置缺失 / 异常）回落 0，不抛异常、不产生负高。
     */
    fun spineHeightDp(screenHeightDp: Int): Int {
        if (screenHeightDp <= 0) return 0
        return (SPINE_HEIGHT_SCREEN_RATIO * screenHeightDp).roundToInt()
    }

    /**
     * 书脊宽度（dp，取整）= 屏宽 × [SPINE_WIDTH_SCREEN_RATIO]，四舍五入。
     *
     * 边界兜底：
     *  - 屏宽 ≤ 0（配置缺失 / 异常 / 负值）回落 [MIN_SPINE_WIDTH_DP]，不出负宽、不出 0 宽；
     *  - 上限夹紧到屏宽本身：脊宽永远不超过一屏；下限与上限倒挂时取下限，不抛异常。
     */
    fun spineWidthDp(screenWidthDp: Int): Int {
        if (screenWidthDp <= 0) return MIN_SPINE_WIDTH_DP.toInt()
        val raw = (SPINE_WIDTH_SCREEN_RATIO * screenWidthDp).roundToInt()
        val upper = screenWidthDp.coerceAtLeast(MIN_SPINE_WIDTH_DP.toInt())
        return raw.coerceIn(MIN_SPINE_WIDTH_DP.toInt(), upper)
    }

    /**
     * 竖排书名每列字数上限：按书脊可用高度 ÷ 单行行高（含字号缩放）向下取整。
     *
     * 预算口径与主卡片 [ShelfTitleFit.maxVerticalLines] 一致：行高 = 字号 + 2sp，再乘系统字体缩放；
     * 竖向先扣除两枚金点与上下边距的占位。兜底：
     *  - 脊高 ≤ 0、行高 ≤ 0、字号缩放 NaN / 非正 → 至少保留 1 字档；
     *  - 字数上限夹在 [1, TITLE_MAX_CHARS]；脊高增大时结果单调不减。
     */
    fun maxTitleChars(spineHeightDp: Int, fontScale: Float = 1f): Int {
        if (spineHeightDp <= 0) return 1
        val scale = when {
            fontScale.isNaN() || fontScale <= 0f -> 1f
            else -> fontScale
        }
        val perChar = TITLE_LINE_HEIGHT_SP * scale
        if (perChar <= 0.0) return 1
        val budget = (spineHeightDp - DOT_RESERVE_DP).coerceAtLeast(1f)
        val byHeight = (budget / perChar).toInt()
        return byHeight.coerceIn(1, TITLE_MAX_CHARS)
    }

    /**
     * 进度竖线已读段长度（dp）= 夹紧后的进度 × 书脊内高 dp。
     *
     * 边界兜底：progress 为 NaN / 负 / 大于 1 一律夹到 [0,1]；内高 ≤ 0 时线长记 0。
     * 本函数只用 Double / Float，不含任何 Android 或 Compose 类型。
     */
    fun progressLineDp(progress: Float, spineHeightDp: Double): Double {
        val clamped = when {
            progress.isNaN() -> 0.0f
            progress < 0f -> 0f
            progress > 1f -> 1f
            else -> progress
        }
        val safeHeight = if (spineHeightDp > 0.0) spineHeightDp else 0.0
        return clamped.toDouble() * safeHeight
    }

    /**
     * 长书名截断：字数 ≤ [maxChars] 原样返回；超出取前 `maxChars - 1` 字并在末位补省略号「…」。
     * 预算仅 1 字时保留首字 + 省略号（与主卡片 [ShelfTitleFit.fitVertical] 同兜底口径，
     * 极矮脊上也能看出书名起头，不空挂、不硬裁）；空串原样返回。不抛异常。
     */
    fun truncateTitle(title: String, maxChars: Int = TITLE_MAX_CHARS): String {
        if (title.isEmpty()) return title
        val limit = maxChars.coerceAtLeast(1)
        if (title.length <= limit) return title
        return if (limit == 1) title.first().toString() + ELLIPSIS
        else title.substring(0, limit - 1) + ELLIPSIS
    }

    /** 省略号字符（竖排末位占位，不内联 Unicode 字面量于渲染层）。 */
    private const val ELLIPSIS: String = "…"
}
