package io.legado.app.ui.book.read.vertical

/**
 * 落文 · 分页引擎（竖排模式）—— sp/dp 名义值 → px 的纯 JVM 换算结果。
 *
 * 为什么抽出来：`android.util.TypedValue.applyDimension` 与 `Resources.getSystem()`
 * 都是 Android 绑定，纯 JVM 单测跑不了；把“选号规则 + 比例乘法”收口在本层，
 * Android 工厂只负责取系统 density / scaledDensity 注入，换算规则可在 JVM 单测覆盖。
 *
 * 与 TypedValue 口径对齐：dp → px 乘 density；sp → px 乘 scaledDensity（字号缩放）。
 */
data class VerticalEnginePxSpec(
    /** 正文字号（px）。 */
    val bodySizePx: Float,
    /** 标题字号（px，正文 + [VerticalTokens.TITLE_SIZE_OFFSET_SP] sp）。 */
    val titleSizePx: Float,
    /** 标题列与正文列横向间距（px）。 */
    val titleGapPx: Float,
)

/**
 * 字号/间距选号纯逻辑：输入名义 sp/dp 与系统乘数，输出 px 数值；不引用任何 android.* 类。
 */
object VerticalPxResolver {

    /**
     * 正文行距配置 Int（[-10, 40]）→ 行距倍率。
     * 口径对齐旧排版 ChapterProvider.upStyle：`lineSpacingExtra = config / 10f`，
     * 竖排把该倍率落在列内纵向 pitch 上，不改字号、不改列厚。
     */
    fun bodyLineMul(lineSpacingExtra: Int): Float = lineSpacingExtra / 10f

    /**
     * 标题行距配置 Int（[-20, 30]）→ 行距倍率。
     * 口径对齐 upStyle：`(100 + extra.clamp(-20,30)) / 100f`，默认 0 → 1.0。
     */
    fun titleLineMul(titleLineSpacingExtra: Int): Float =
        (100 + titleLineSpacingExtra.coerceIn(-20, 30)) / 100f

    /**
     * 竖排正文有效字号 sp 选号规则（纯 JVM，不含 android.* 绑定；D1 收口）。
     *
     * 口径：竖排规格正文默认 18sp 单源取自 [VerticalTokens.BODY_SP]（转发自组件层
     * VerticalReaderParams.BODY_FONT_SIZE_SP，切片-09:7「字号：18sp」、切片-09:12「竖排正文 18sp」）。
     * 「已自定义」判定 = 显式标志 [explicitlySet] 为真，或现值不同于 legacy 默认基线（OR，兼容旧安装）：
     * 显式改过（即便选回基线 20sp）保留用户值；标志缺失且等于基线视为未自定义，按规格默认出号；
     * 旧安装无标志、数值不同于基线仍视为已自定义，保留用户值。下限钳制 1sp，不产出非正字号。
     *
     * 为什么基线由调用方传入：legacy 20sp 默认归保留件横排口径所有，竖排层不复制该字面量，
     * 只在边界把保留件默认基线接进来；规格 18sp 只认 [VerticalTokens.BODY_SP] 单源。
     *
     * @param configuredSp 阅读配置当前正文 sp（ReadBookConfig.textSize）。
     * @param legacyDefaultSp legacy 横排保留件默认正文 sp（对齐 ReadBookConfig.Config.textSize 数据类默认）。
     * @param explicitlySet 字号是否被用户显式改过（ReadBookConfig.textSizeExplicitlySet）；默认 false 兼容旧两参调用。
     */
    fun resolveBodySp(
        configuredSp: Int,
        legacyDefaultSp: Int,
        explicitlySet: Boolean = false,
    ): Float {
        val safeConfigured = configuredSp.coerceAtLeast(1)
        val customized = explicitlySet || safeConfigured != legacyDefaultSp
        return if (customized) safeConfigured.toFloat() else VerticalTokens.BODY_SP
    }

    /**
     * @param bodySp 正文字号 sp（默认规格锁定 18sp）。
     * @param density 显示密度，dp → px 乘数（取自 DisplayMetrics.density）。
     * @param fontScale 字号缩放，sp → px 乘数（取自 DisplayMetrics.scaledDensity）。
     * @param titleGapDp 标题列与正文列间距 dp（默认规格锁定 24dp）。
     */
    fun resolve(
        bodySp: Float = VerticalTokens.BODY_SP,
        density: Float,
        fontScale: Float,
        titleGapDp: Float = VerticalTokens.TITLE_GAP_DP,
    ): VerticalEnginePxSpec {
        val bodyPx = bodySp * fontScale
        val titlePx = (bodySp + VerticalTokens.TITLE_SIZE_OFFSET_SP) * fontScale
        val titleGapPx = titleGapDp * density
        return VerticalEnginePxSpec(
            bodySizePx = bodyPx,
            titleSizePx = titlePx,
            titleGapPx = titleGapPx,
        )
    }
}
