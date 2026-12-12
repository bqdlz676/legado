package io.legado.app.ci.screenshot

import io.legado.app.ui.book.read.ink.InkTocBuilder

/**
 * 阅读页预览态纯数据夹具（仅截图/预览装配，不参与运行时）。
 *
 * 为什么独立成纯数据模型：生产阅读页的章 / 页 / 进度真值唯一在 `model.ReadBook`，
 * 页对象由分页引擎 `ChapterProvider` / `TextPage` 产出；这条链路在 Paparazzi 单测环境
 * 拿不到已初始化的 `appCtx` / Resources / SP / 字体文件，构造即 NPE，无法直接出帧。
 * 本夹具只搬运展示用纯数据（章节文本、排版参数、主题令牌槽位），不持有 Context / View /
 * ViewModel / SP / Room / Bitmap / File，也不复制引擎的分页 / 断行 / 行高算法——
 * 行高 / 缩进等度量在预览组合层按规格字阶近似，仅用于观感判定，不回写生产排版口径。
 *
 * 边界：文案取《左传》古典篇目，贴合东方美学口径，仅出帧用，不代表真实书库数据。
 */

/** 预览正文一行；[isTitle] 走标题字阶，[indent] 段首缩进两字。 */
data class PreviewBodyLine(
    val text: String,
    val isTitle: Boolean = false,
    val indent: Boolean = false,
)

/**
 * 阅读正文页预览模型：页眉 / 页脚 / 电量 / 进度槽位全部由调用方灌入纯字符串，
 * 组合层不向 `ReadBook` / `ReadTipConfig` 现读。
 */
data class ReaderPreviewPage(
    val bookTitle: String,
    val chapterTitle: String,
    val headerLeft: String,
    val headerMiddle: String,
    val headerRight: String,
    val footerLeft: String,
    val footerMiddle: String,
    val footerRight: String,
    val progress: Float,
    val lines: List<PreviewBodyLine>,
)

/** 目录条目预览模型；[isCurrent] 标记当前章行。 */
data class ReaderPreviewTocEntry(
    val title: String,
    val index: Int,
    val isCurrent: Boolean,
)

/** 截图夹具集中处：样例章节文本与目录条目。 */
object ReaderPreviewFixtures {

    /** 正文页样例：《左传·庄公十年》曹刿论战节选；页眉书名、时间、电量，页脚章序 / 页码 / 进度。 */
    fun bodyPage(): ReaderPreviewPage = ReaderPreviewPage(
        bookTitle = "左传",
        chapterTitle = "庄公十年 · 曹刿论战",
        headerLeft = "左传",
        headerMiddle = "21:30",
        headerRight = "78%",
        footerLeft = "第三章 · 共十二章",
        footerMiddle = "第 3 页 · 共 8 页",
        footerRight = "35%",
        progress = 0.35f,
        lines = listOf(
            PreviewBodyLine("曹刿论战", isTitle = true),
            PreviewBodyLine("十年春，齐师伐我。公将战，曹刿请见。其乡人曰：「肉食者谋之，又何间焉？」刿曰：「肉食者鄙，未能远谋。」乃入见。", indent = true),
            PreviewBodyLine("问：「何以战？」公曰：「衣食所安，弗敢专也，必以分人。」对曰：「小惠未遍，民弗从也。」", indent = true),
            PreviewBodyLine("公曰：「牺牲玉帛，弗敢加也，必以信。」对曰：「小信未孚，神弗福也。」", indent = true),
            PreviewBodyLine("公曰：「小大之狱，虽不能察，必以情。」对曰：「忠之属也，可以一战。战则请从。」", indent = true),
            PreviewBodyLine("公与之乘，战于长勺。公将鼓之。刿曰：「未可。」齐人三鼓。刿曰：「可矣。」齐师败绩。", indent = true),
        ),
    )

    /**
     * 目录条目：复用生产侧纯逻辑 [InkTocBuilder] 做同名消歧与当前章定位，
     * 条目展示模型转成 [ReaderPreviewTocEntry]；当前章 url = `toc://chapter/2`。
     */
    fun tocEntries(): List<ReaderPreviewTocEntry> {
        val titles = listOf(
            "隐公元年", "隐公二年", "庄公十年", "庄公十一年",
            "闵公元年", "僖公三十年", "文公十年", "宣公二年",
        )
        val urls = titles.mapIndexed { i, _ -> "toc://chapter/$i" }
        val built = InkTocBuilder.build(titles, urls)
        val current = InkTocBuilder.currentIndex(built, "toc://chapter/2")
        return built.map { entry ->
            ReaderPreviewTocEntry(
                title = entry.title,
                index = entry.index,
                isCurrent = entry.index == current,
            )
        }
    }
}
