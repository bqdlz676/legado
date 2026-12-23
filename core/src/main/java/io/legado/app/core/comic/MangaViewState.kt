package io.legado.app.core.comic

/**
 * READ-COMIC-01 漫画 / 长图 / 古籍插图横屏全屏与悬浮尺寸内核。
 *
 * 规格落点（§6.3 READ-COMIC-01）：横屏全屏与手势；悬浮窗尺寸可选小/中/大。断言：横屏全屏可进可退、
 * 手势恢复原页。kill switch：全屏失败回落页内显示。
 *
 * 基线差距：漫画壳 `ReadMangaActivity` 无横屏全屏开关与悬浮尺寸选择；本件把全屏态、悬浮尺寸档、
 * 退出恢复规则收口为纯内核，UI 层按状态接线。
 *
 * 二阶影响：
 *  - 退出全屏恢复原页：进入前记录页码/滚动位，退出回灌，不丢阅读位置；
 *  - 悬浮尺寸只影响浮窗比例，不改主阅读页；
 *  - 全屏进入失败：回落页内显示，不卡在空壳。
 */
enum class MangaFloatSize {

    /** 小悬浮窗。 */
    SMALL,

    /** 中悬浮窗。 */
    MEDIUM,

    /** 大悬浮窗。 */
    LARGE;

    /** 尺寸档中文名。 */
    val label: String
        get() = when (this) {
            SMALL -> "小"
            MEDIUM -> "中"
            LARGE -> "大"
        }
}

/**
 * 漫画阅读视图设置。
 *
 * @param landscapeFullscreen 是否横屏全屏。
 * @param floatSize 悬浮窗尺寸档。
 * @param restorePageOnExit 退出全屏是否恢复原页/原位。
 * @param enteredFromPage 进入全屏前的页码；-1 表示无记录。
 */
data class MangaViewSettings(
    val landscapeFullscreen: Boolean,
    val floatSize: MangaFloatSize,
    val restorePageOnExit: Boolean,
    val enteredFromPage: Int = -1,
) {

    companion object {
        /** 默认态：非全屏、中悬浮窗、退出恢复原页。 */
        val DEFAULT: MangaViewSettings = MangaViewSettings(
            landscapeFullscreen = false,
            floatSize = MangaFloatSize.MEDIUM,
            restorePageOnExit = true,
        )
    }
}

/** 全屏切换结果。 */
sealed interface MangaFullscreenResult {

    /** 已进入全屏：记录来源页供退出恢复。 */
    data class Entered(val settings: MangaViewSettings) : MangaFullscreenResult

    /** 已退出全屏：恢复到 [pageToRestore]。 */
    data class Exited(val pageToRestore: Int) : MangaFullscreenResult

    /** 进入失败：回落页内显示（kill switch）。 */
    data class FailedFallback(val reason: String) : MangaFullscreenResult
}

/**
 * 漫画视图裁决纯内核。
 */
object MangaViewKernel {

    /**
     * 请求进入横屏全屏。
     * @param current 当前设置。
     * @param currentPage 当前页码。
     * @param canEnter 宿主能力判定（如方向/窗口可用）；false 走失败回落。
     */
    fun enterFullscreen(
        current: MangaViewSettings,
        currentPage: Int,
        canEnter: Boolean,
    ): MangaFullscreenResult {
        if (!canEnter) {
            return MangaFullscreenResult.FailedFallback("当前窗口不支持横屏全屏，已保留页内显示")
        }
        val next = current.copy(
            landscapeFullscreen = true,
            enteredFromPage = currentPage,
        )
        return MangaFullscreenResult.Entered(next)
    }

    /**
     * 退出全屏：按设置恢复原页；无记录时回第 0 页。
     */
    fun exitFullscreen(current: MangaViewSettings): MangaFullscreenResult {
        val restore = if (current.restorePageOnExit && current.enteredFromPage >= 0) {
            current.enteredFromPage
        } else {
            0
        }
        return MangaFullscreenResult.Exited(restore)
    }

    /** 切换悬浮尺寸档；返回新设置。 */
    fun setFloatSize(current: MangaViewSettings, size: MangaFloatSize): MangaViewSettings =
        current.copy(floatSize = size)
}
