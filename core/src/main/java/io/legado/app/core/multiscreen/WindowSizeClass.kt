package io.legado.app.core.multiscreen

/**
 * READ-MULTISCREEN-01 窗口尺寸分级与分屏/小窗提示内核。
 *
 * 规格落点（§6.3 READ-MULTISCREEN-01）：平板/折叠屏/横竖屏/分屏布局切换；分屏或小窗不支持的功能
 * 显式说明原因与替代。断言：三种尺寸布局无溢出；分屏不支持功能有提示文案。
 * kill switch：布局异常回退单栏竖排。
 *
 * 基线差距：仓内无 widthSizeClass / 折叠屏 / 分屏适配落点；本件先把尺寸分级、分屏判定与
 * 不支持功能提示收口为纯内核，UI 层按分级选布局，异常回退单栏竖排。
 *
 * 二阶影响：
 *  - 分级只给布局档位，不锁死方向；横竖屏由 Activity configChanges 承接；
 *  - 分屏/小窗受限功能先出原因与替代，不静默隐藏入口；
 *  - 尺寸数据缺失时回落 COMPACT（单栏），保证不溢出。
 */
enum class WindowSizeClass {

    /** 窄屏（手机竖屏 / 小窗）：单栏竖排。 */
    COMPACT,

    /** 中屏（手机横屏 / 小平板 / 分屏一侧）：双栏可选。 */
    MEDIUM,

    /** 宽屏（平板 / 折叠屏展开）：多栏布局。 */
    EXPANDED,
}

/** 尺寸分级阈值（dp）：Material 基线 600 / 840。 */
object SizeThresholds {
    const val MEDIUM_WIDTH_DP = 600
    const val EXPANDED_WIDTH_DP = 840
}

/**
 * 分屏 / 小窗判定结果。
 *
 * @param isSplitOrFloating 当前窗口是否处于分屏或小窗。
 * @param reason 判定依据（提示文案用）。
 */
data class WindowShape(
    val isSplitOrFloating: Boolean,
    val reason: String,
)

/**
 * 不支持功能的提示模型：原因 + 替代方案。
 *
 * @param feature 功能名。
 * @param reason 为什么在当前窗口不支持。
 * @param alternative 替代方案（可行动文案）。
 */
data class UnsupportedFeatureNotice(
    val feature: String,
    val reason: String,
    val alternative: String,
)

/**
 * 多屏分级纯内核：不碰 Compose / Android 类，尺寸由宿主传入。
 */
object WindowSizeClassKernel {

    /**
     * 按宽度分级；宽度数据缺失（<=0）回落 [WindowSizeClass.COMPACT]。
     */
    fun classify(widthDp: Int, heightDp: Int): WindowSizeClass {
        val w = widthDp.coerceAtLeast(0)
        val h = heightDp.coerceAtLeast(0)
        val effective = if (w == 0) h else w
        return when {
            effective >= SizeThresholds.EXPANDED_WIDTH_DP -> WindowSizeClass.EXPANDED
            effective >= SizeThresholds.MEDIUM_WIDTH_DP -> WindowSizeClass.MEDIUM
            else -> WindowSizeClass.COMPACT
        }
    }

    /**
     * 分屏 / 小窗启发判定：窗口边界明显小于设备整屏，或宽度落入中屏档而设备为宽屏。
     * @param widthDp 当前窗口宽度。
     * @param heightDp 当前窗口高度。
     * @param deviceWidthDp 设备整屏宽度；未知传 0。
     * @param deviceHeightDp 设备整屏高度；未知传 0。
     */
    fun detectSplitOrFloating(
        widthDp: Int,
        heightDp: Int,
        deviceWidthDp: Int,
        deviceHeightDp: Int,
    ): WindowShape {
        if (deviceWidthDp > 0 && deviceHeightDp > 0) {
            val widthRatio = widthDp.toFloat() / deviceWidthDp
            val heightRatio = heightDp.toFloat() / deviceHeightDp
            if (widthRatio < 0.95f || heightRatio < 0.95f) {
                return WindowShape(true, "当前处于分屏或小窗，部分宽屏功能不可用")
            }
        }
        val split = widthDp in SizeThresholds.MEDIUM_WIDTH_DP until SizeThresholds.EXPANDED_WIDTH_DP
        return WindowShape(split, if (split) "分屏一侧空间有限，宽屏布局已降级" else "窗口尺寸受限")
    }

    /**
     * 受限功能提示：分屏/小窗下不可用的功能给出原因与替代。
     */
    fun noticeFor(feature: String, shape: WindowShape): UnsupportedFeatureNotice =
        UnsupportedFeatureNotice(
            feature = feature,
            reason = shape.reason,
            alternative = "可展开为全屏后使用；当前可先在单栏视图操作",
        )

    /** 异常回退布局：单栏竖排（规格 kill switch 口径）。 */
    const val FALLBACK_LAYOUT = "single-column-vertical"
}
