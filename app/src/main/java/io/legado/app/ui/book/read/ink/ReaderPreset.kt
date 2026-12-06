package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.vertical.VerticalTokens

/**
 * D20 ① 阅读排版脚本方向（问题清单.md:154 第一项 / 路线-D20 §3.1）。
 * 切换是预设快照整组替换 + 方向重映射，不是切引擎；本枚举只描述壳层取用哪套预设。
 */
enum class ReaderScript {

    /** 古籍竖排：从右往左分列，列内自上而下；翻页＝掀角。 */
    ClassicalVertical,

    /** 现代横排：从左往右走行，行自上而下；翻页＝滑动。 */
    ModernHorizontal,
}

/** 翻页手势映射（P-14）：竖排＝掀角，横排＝滑动；与书类型无关，由壳层方向决定。 */
enum class PageTurnStyle {
    Peel,
    Slide,
}

/**
 * D20 ① 两套排版预设快照（数值逐字照问题清单.md:154，路线-D20 §3.1）。
 *
 * 不变式（归位口径，B4-05）：
 *  - 纯数据 + 纯派生：无 Activity / Context / View 持有，不 import `page.delegate.*` 引擎类，
 *    不改 PageDelegate / 引擎核心签名；本件只提供壳层取用的追加参数；
 *  - 古籍竖排数值委托 [VerticalTokens] 单源，不在此另立字号 / 行距 / 列距数值；
 *  - F-73 缺规格项（横排行宽、页边距、横排段距像素值）留可空位，不自拟数值、不拿竖排常量顶替；
 *  - 现代横排追加参数仅限锚点卡三项：首行缩进 2 字、横排段距、底部横线进度条。
 */
data class ReaderPreset(
    val script: ReaderScript,
    /** 正文字号 sp。 */
    val fontSizeSp: Float,
    /** 行距倍数（行距 = 字号 × 系数）。 */
    val lineHeightRatio: Float,
    /** 段距 / 列距倍数：竖排列距倍数 2.5x，现代横排段距倍数 1.0x。 */
    val gapRatio: Float,
    /** 首行缩进字数；0 = 无缩进；现代横排 = 2 字（两个全角空格或等价 2 字宽）。 */
    val paragraphIndentChars: Int,
    /** 翻页手势映射：竖排掀角 / 横排滑动。 */
    val turnStyle: PageTurnStyle,
    /** 底部横线进度条：壳层 footer 渲染，不回写分页核心（追加参数第三项）。 */
    val footerProgressLine: Boolean,
    /**
     * 横排段距像素值（dp）：F-73 无规格项，留空待 N-009 原始附件补规格后回填；
     * 禁拿竖排列距 / 段距常量顶替。
     */
    val paragraphGapDp: Float? = null,
) {

    val isHorizontal: Boolean get() = script == ReaderScript.ModernHorizontal

    /** 首行缩进是否开启；无缩进时缩进字数回落 0。 */
    val hasParagraphIndent: Boolean get() = paragraphIndentChars > 0
}

/** 两套冻结预设的唯一取用处；壳层「古/今」按钮整组替换，不拆字段散装拼。 */
object ReaderPresets {

    /** 古籍竖排：18sp / 行距 1.8x / 列距 2.5x / 无缩进；数值委托竖排单源 [VerticalTokens]。 */
    val CLASSICAL_VERTICAL: ReaderPreset = ReaderPreset(
        script = ReaderScript.ClassicalVertical,
        fontSizeSp = VerticalTokens.BODY_SP,
        lineHeightRatio = VerticalTokens.LINE_HEIGHT_RATIO,
        gapRatio = VerticalTokens.COLUMN_GAP_RATIO,
        paragraphIndentChars = 0,
        turnStyle = PageTurnStyle.Peel,
        footerProgressLine = false,
    )

    /** 现代横排：16sp / 行距 1.5x / 段距 1.0x / 首行缩进 2 字 / 底部横线进度条。 */
    val MODERN_HORIZONTAL: ReaderPreset = ReaderPreset(
        script = ReaderScript.ModernHorizontal,
        fontSizeSp = 16f,
        lineHeightRatio = 1.5f,
        gapRatio = 1.0f,
        paragraphIndentChars = 2,
        turnStyle = PageTurnStyle.Slide,
        footerProgressLine = true,
        paragraphGapDp = null,
    )

    /** 按脚本方向取预设；未知方向回落古籍竖排（既有基线），不在此抛异常。 */
    fun byScript(script: ReaderScript): ReaderPreset =
        if (script == ReaderScript.ModernHorizontal) MODERN_HORIZONTAL else CLASSICAL_VERTICAL
}
