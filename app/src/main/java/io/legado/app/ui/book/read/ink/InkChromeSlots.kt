package io.legado.app.ui.book.read.ink

/**
 * 落文 · 页眉页脚槽位模型（纯 JVM，可离线单测）。
 *
 * 对齐旧 TipConfigDialog / ReadTipConfig / ReaderInfoTemplate（基线 a9cae579d）：
 *
 *  - 页眉三槽（左 / 中 / 右）+ 页脚三槽（左 / 中 / 右），内容来源两种口径叠加：
 *    ① 旧版槽位类型编号（ReadTipConfig.none/chapterTitle/time/battery/...）；
 *    ② 用户自定义模板串（tip*Template，优先于类型编号）；
 *  - 模板占位符与渲染继续复用 core 保留件 [ReaderInfoTemplate]，ink 不另造占位符表；
 *  - 页眉 / 页脚显示模式复用 ReadTipConfig.getHeaderModes / getFooterModes 口径：
 *    页眉 0=状态栏显示时隐藏 / 1=始终显示 / 2=始终隐藏；页脚 0=显示 / 1=隐藏。
 *
 * 不变式：本文件只做槽位归属、模板选取与可见性派生；不持有 View / Context，模板文本渲染走保留件 parse。
 */

import io.legado.app.help.config.ReaderInfoTemplate

/** 页眉 / 页脚区域。 */
enum class ChromeRegion { Header, Footer }

/** 槽位横向位置。 */
enum class ChromeSlot { Left, Middle, Right }

/**
 * 单个槽位绑定：旧类型编号 + 可选自定义模板。
 *
 * @param legacyType ReadTipConfig 槽位类型编号；0 = 无内容。
 * @param customTemplate 用户模板串；null = 回落到 [legacyType] 对应的保留件模板。
 */
data class ChromeBinding(
    val region: ChromeRegion,
    val slot: ChromeSlot,
    val legacyType: Int,
    val customTemplate: String? = null,
)

/** 页眉显示模式（对齐 ReadTipConfig.getHeaderModes）。 */
object HeaderMode {
    /** 状态栏显示时隐藏页眉。 */
    const val FOLLOW_STATUS_BAR = 0

    /** 始终显示页眉。 */
    const val SHOW = 1

    /** 始终隐藏页眉。 */
    const val HIDE = 2
}

/** 页脚显示模式（对齐 ReadTipConfig.getFooterModes）。 */
object FooterMode {
    /** 显示页脚。 */
    const val SHOW = 0

    /** 隐藏页脚。 */
    const val HIDE = 1
}

/** 页眉页脚派生口径（无状态纯函数）。 */
object InkChrome {

    /**
     * 取槽位最终模板串：自定义模板非 null 即原样采用；仅 `null`（缺省）才回落到
     * 旧类型编号对应的保留件模板。对齐 ReadTipConfig.effectiveTemplate（ReadTipConfig.kt:107-108）：
     * 空串 / 纯空白模板不视为缺省，按原文保留。
     */
    fun templateFor(binding: ChromeBinding): String =
        binding.customTemplate ?: ReaderInfoTemplate.fromLegacy(binding.legacyType)

    /**
     * 页眉可见性。
     * @param mode 页眉模式（[HeaderMode]）。
     * @param statusBarVisible 当前状态栏是否显示（系统 inset / 主题态灌入）。
     */
    fun headerVisible(mode: Int, statusBarVisible: Boolean): Boolean = when (mode) {
        HeaderMode.SHOW -> true
        HeaderMode.HIDE -> false
        else -> !statusBarVisible
    }

    /** 页脚可见性。 */
    fun footerVisible(mode: Int): Boolean = mode != FooterMode.HIDE

    /**
     * 槽位边距回保留件字段名（口径对照用；实际 px 读取仍由保留件 Config 承担）。
     * 对齐 PaddingConfigDialog.getPadding（PaddingConfigDialog.kt:402-423）：
     * 页眉 headerPadding*、正文 padding*、页脚 footerPadding*。
     */
    fun paddingField(region: ChromeRegion, side: PaddingSide): String = when (region) {
        ChromeRegion.Header -> "headerPadding${side.label}"
        ChromeRegion.Footer -> "footerPadding${side.label}"
    }

    /** 边距方向。 */
    enum class PaddingSide(val label: String) {
        TOP("Top"), BOTTOM("Bottom"), LEFT("Left"), RIGHT("Right")
    }
}
