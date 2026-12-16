package io.legado.app.core.text.layout.compose

import io.legado.app.core.text.layout.floatbox.FloatRect
import io.legado.app.core.text.layout.footnote.NoteRef
import io.legado.app.core.text.layout.justify.Justifier

/**
 * 横竖排方向。
 *
 * 为什么单独立枚举：方向差异只在合成调度的「取向分支」内消化；下游分页 / 绕排 /
 * 脚注只认中间行模型，不感知横排竖排，故枚举不渗进各兄弟内核。
 */
enum class Orientation {

    /** 横排：字行从左到右，行从上到下。 */
    HORIZONTAL,

    /** 竖排：列自右向左，列内字从上到下。 */
    VERTICAL,
}

/**
 * 排版样式：纯值对象，全字段不可变，不持有字体表、不读主题、不存运行态。
 *
 * 为什么样式必须不可变：合成结果要求同输入可重放；样式一旦可被中途改写，两次
 * compose 可能得到两套版面，进度回链与缓存比对都会失真。
 *
 * @property fontSize 单字身宽 / 字高（格）；字宽分档与行高都以此为基准。
 * @property letterSpacing 字距：相邻字身之间的追加留白（格）。
 * @property lineGap 行距：相邻正文行之间的留白（格）；页内首行前不加行距。
 * @property indentChars 首行缩进字数；0 表示顶格，悬挂缩进口径不在本层展开。
 * @property align 行内对齐模式，直接委托 justify 内核的 [Justifier.AlignMode]。
 * @property orientation 横排 / 竖排取向。
 */
data class TextStyle(
    val fontSize: Double,
    val letterSpacing: Double,
    val lineGap: Double,
    val indentChars: Int,
    val align: Justifier.AlignMode,
    val orientation: Orientation,
)

/**
 * 版面尺寸与常驻带：全部由调用方注入，本层不查视口、不读资产、不做 px/sp 换算。
 *
 * @property width 版心整页宽（格）。
 * @property height 版心整页高（格），含边距与页眉页脚带。
 * @property topInset 上边距；分页只消费上下边距，左右归行内对齐层。
 * @property bottomInset 下边距。
 * @property headerHeight 页眉常驻带高（格），先扣再分行。
 * @property footerHeight 页脚常驻带高（格），脚注落在此带内。
 */
data class PageSpec(
    val width: Double,
    val height: Double,
    val topInset: Double = 0.0,
    val bottomInset: Double = 0.0,
    val headerHeight: Double = 0.0,
    val footerHeight: Double = 0.0,
)

/**
 * 合成请求：原文 + 章节归属 + 样式 + 版面 + 图文占位 + 脚注锚。
 *
 * [floats] 为空表即不做图文绕排；[notes] 为空表即无脚注。入参一律只读，
 * 各内核不改写请求字段；合成结果由 [ComposeResult] 承载。
 *
 * @property text 待排原文；显式换行 `\n` 由断行内核处置。
 * @property chapterIndex 章节序号；null 表示跨章片段未标章，回传给分页内核留痕。
 * @property style 样式值对象。
 * @property page 版面尺寸值对象。
 * @property floats 图文占位矩形清单，几何口径归 floatbox 内核。
 * @property notes 脚注锚清单，注文原样不切，排布归 footnote 内核。
 */
data class ComposeRequest(
    val text: String,
    val chapterIndex: Int? = null,
    val style: TextStyle,
    val page: PageSpec,
    val floats: List<FloatRect> = emptyList(),
    val notes: List<NoteRef> = emptyList(),
)
