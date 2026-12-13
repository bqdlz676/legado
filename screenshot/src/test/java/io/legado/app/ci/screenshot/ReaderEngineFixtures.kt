package io.legado.app.ci.screenshot

import io.legado.app.core.text.layout.compose.ComposeRequest
import io.legado.app.core.text.layout.compose.LayoutComposer
import io.legado.app.core.text.layout.compose.Orientation
import io.legado.app.core.text.layout.compose.PagePlan
import io.legado.app.core.text.layout.compose.PageSpec
import io.legado.app.core.text.layout.compose.PlacedLine
import io.legado.app.core.text.layout.compose.TextStyle
import io.legado.app.core.text.layout.justify.Justifier

/**
 * 引擎排版结果快照夹具（仅截图/预览装配，不参与运行时）。
 *
 * 〔与生产路径的关系〕生产阅读页正文由旧引擎 `ContentTextView` 自绘；本夹具不构造
 * `TextPage` / `ChapterProvider` / `TextChapterLayout`，也不手编行列表。行、字落点、
 * 分页页序全部取自纯 JVM 排版内核 [LayoutComposer] 的合成结果（`RenderPlan` 逐页 / 逐行 /
 * 逐字几何），再投影成下方纯数据模型——拍下来的是「内核算出的分页与几何」，Compose 只负责
 * 按坐标贴字形，不二次断行 / 分页。
 *
 * 〔边界〕文案取《左传》古典篇目风格，仅出帧用，不代表真实书库数据；不持有 Context / View /
 * ViewModel / SP / Room / Bitmap / File。
 */

/** 引擎逐字落点快照：字符 + 行内起点 x + 字身宽；y 轴归 [EngineSnapLine]。 */
data class EngineSnapChar(
    val char: String,
    val x: Double,
    val width: Double,
)

/**
 * 引擎行快照：行文本 + 原文半开区间 + 顶 y + 行高 + 首字 x。
 *
 * @property topY 本行顶 y（引擎正文区坐标，相对本页顶部）。
 * @property height 本行高（格）。
 * @property xStart 首字行内起点 x（含段首缩进偏移）。
 * @property stretched 本行是否被两端对齐拉伸；段尾行 / 单字行恒为 false。
 */
data class EngineSnapLine(
    val text: String,
    val start: Int,
    val end: Int,
    val topY: Double,
    val height: Double,
    val xStart: Double,
    val stretched: Boolean,
    val chars: List<EngineSnapChar>,
)

/**
 * 引擎页快照。
 *
 * @property anchorStart 本页覆盖原文下标下界（含）。
 * @property anchorEnd 本页覆盖原文下标上界（不含）。
 */
data class EngineSnapPage(
    val pageIndex: Int,
    val lines: List<EngineSnapLine>,
    val anchorStart: Int,
    val anchorEnd: Int,
)

/** 整章快照：页眉 / 页脚槽位文案由调用方灌入，引擎几何来自内核合成计划。 */
data class EngineSnapBook(
    val bookTitle: String,
    val chapterTitle: String,
    val source: String,
    val degradedLayer: String?,
    val pages: List<EngineSnapPage>,
)

/** 截图夹具集中处：样例章节文本、引擎请求参数、合成计划 → 快照模型投影、分页完整性校验。 */
object ReaderEngineFixtures {

    const val bookTitle: String = "左传"
    const val chapterTitle: String = "庄公十年 · 曹刿论战"

    /** 样例章节原文；段落以显式换行分隔，断行 / 分页由内核处置。 */
    fun sourceText(): String = listOf(
        "十年春，齐师伐我。公将战，曹刿请见。其乡人曰：「肉食者谋之，又何间焉？」刿曰：「肉食者鄙，未能远谋。」乃入见。问：「何以战？」公曰：「衣食所安，弗敢专也，必以分人。」对曰：「小惠未遍，民弗从也。」公曰：「牺牲玉帛，弗敢加也，必以信。」对曰：「小信未孚，神弗福也。」公曰：「小大之狱，虽不能察，必以情。」对曰：「忠之属也，可以一战。战则请从。」",
        "公与之乘，战于长勺。公将鼓之。刿曰：「未可。」齐人三鼓。刿曰：「可矣。」齐师败绩。公将驰之。刿曰：「未可。」下视其辙，登轼而望之，曰：「可矣。」遂逐齐师。既克，公问其故。对曰：「夫战，勇气也。一鼓作气，再而衰，三而竭。彼竭我盈，故克之。夫大国，难测也，惧有伏焉。吾视其辙乱，望其旗靡，故逐之。」",
        "秋七月，公会齐侯、郑伯伐许。庚辰，傅于许。颍考叔取郑伯之旗蝥弧以先登，子都自下射之，颠。瑕叔盈又以蝥弧登，周麾而呼曰：「君登矣！」郑师毕登。壬午，遂入许。许庄公奔卫。齐侯曰：「许叔奉许叔于许，以辅许君，不亦可乎？」乃使公孙获处许西偏，以守其故地。",
        "冬，十月，郑伯以虢师伐宋。壬戌，大败宋师，以报其入郑也。宋殇公之立，穆公之命也。殇公即位，而恶穆公之族，故荡氏之乱作。郑人闻宋之贰于己也，以王命讨之，宋师未陈而薄之，遂克郜。",
        "十有二年春，王三月，郑伯嘉卒。夏，宋公、陈侯、郑伯，同盟于曲池。晋人、宋人、齐人、卫人，伐秦。秋七月，公会宋公、燕人，盟于谷丘。八月，壬辰，陈侯跃卒。公会侯、郑伯，盟于虚爻。冬，公会齐侯、宋公、郑伯、许男、滑伯、滕子，同盟于幽。",
        "君子曰：「让，德之基也。」郑伯克段于鄢，失教也；共叔段不弟，故不言弟。郑人以王师会虢，伐卫，以报郜之役。凡诸侯之会，不书所会，后会也。先君之嗣，不敢忘旧好；同盟之国，兵连不解，民力凋敝，君子是以知周之不竞也。",
        "夏，六月，郑伯如周，朝王也。王径迎于郊，问九鼎之轻重焉。王孙满对曰：「在德不在鼎。」周德虽衰，天命未改，鼎之轻重，未可问也。郑伯乃还。",
        "秋，晋师灭赤狄潞氏，以潞子婴儿归。荀林父败狄于曲梁。狄人恃其众而不设备，故败。晋侯赏桓子狄臣千室，亦赏士伯以瓜衍之县，曰：「吾获狄土，子之功也。」",
        "冬，楚子伐陈，成楚子也。陈侯惧，听命于楚。楚人盟于辰陵。郑伯请成于楚，楚子许之。君子曰：「平国以礼，不以乱。乱以平国，后患未艾也。」",
        "春，王正月，公即位。三月，公如陈，朝陈侯也。夏，季孙行父如晋。晋人以公之贰于楚也，故伐我。公至自晋，谋报晋也。秋，叔孙豹如晋，且请盟。晋人许之。",
        "冬，十月，葬我小君定姒。十有一月，齐侯灭莱。莱人不修德，又不设备，故灭。十二月，公会晋侯、宋公、卫侯、郑伯、曹伯，盟于戚。谋归服楚之诸侯也。",
        "十有三年春，正月，公至自会。三月，叔孙豹帅师城成郛。夏，卫侯卒。郑伯使公子嘉来聘。秋，七月，公如晋。卫侯之弟鱄出奔晋。冬，十月，公至自晋。晋人执我行人叔孙豹，以言服郑故也。",
    ).joinToString("\n")

    /**
     * 合成样例章节并投影为快照模型。
     *
     * 口径：字号 16、字距 0.02em、行距 1.8 倍字高、段首缩进两字、两端对齐、横排；
     * 版心宽 328、整页高 560，上下边距与页眉 / 页脚常驻带按 [PageSpec] 注入。
     * 所有尺寸为内核格值，组合层按 1:1 映射到 dp。
     */
    fun composeBook(): EngineSnapBook {
        val source = sourceText()
        val style = TextStyle(
            fontSize = 16.0,
            letterSpacing = 0.32,
            lineGap = 12.8,
            indentChars = 2,
            align = Justifier.AlignMode.JUSTIFY,
            orientation = Orientation.HORIZONTAL,
        )
        val page = PageSpec(
            width = 328.0,
            height = 560.0,
            topInset = 24.0,
            bottomInset = 32.0,
            headerHeight = 44.0,
            footerHeight = 28.0,
        )
        val request = ComposeRequest(
            text = source,
            chapterIndex = 2,
            style = style,
            page = page,
        )
        val result = LayoutComposer.compose(request)
        val pages = result.plan.pages.map { it.toSnapPage() }
        return EngineSnapBook(
            bookTitle = bookTitle,
            chapterTitle = chapterTitle,
            source = source,
            degradedLayer = result.degradedAt?.name,
            pages = pages,
        )
    }

    private fun PagePlan.toSnapPage(): EngineSnapPage {
        val lines = lines.map { it.toSnapLine() }
        val anchorStart = anchorRange.first
        val anchorEnd = if (anchorRange == IntRange.EMPTY) 0 else anchorRange.last + 1
        return EngineSnapPage(
            pageIndex = pageIndex,
            lines = lines,
            anchorStart = anchorStart,
            anchorEnd = anchorEnd,
        )
    }

    private fun PlacedLine.toSnapLine(): EngineSnapLine {
        val chars = chars.map { EngineSnapChar(it.char.toString(), it.x, it.width) }
        return EngineSnapLine(
            text = text,
            start = start,
            end = end,
            topY = y,
            height = height,
            xStart = chars.firstOrNull()?.x ?: 0.0,
            stretched = stretched,
            chars = chars,
        )
    }

    /**
     * 分页完整性校验（C 路线自检层）：返回失败原因清单，空表即通过。
     *
     * 校验项：页数 ≥ 3；逐行拼接与原文一字不差（无掉字 / 乱序）；页锚点单调不回退；
     * 末页锚点覆盖原文末尾；内核未降级。结构断言随帧测试一并跑，不只靠观感。
     */
    fun checkIntegrity(book: EngineSnapBook): List<String> {
        val issues = mutableListOf<String>()
        // 断行内核不把段间换行带进任何行文本，覆盖校验按去换行后的原文比对。
        val plainSource = book.source.replace("\n", "")
        if (book.pages.size < 3) {
            issues += "页数量不足 3：${book.pages.size}"
        }
        if (book.degradedLayer != null) {
            issues += "内核降级于层：${book.degradedLayer}"
        }
        val joined = book.pages.flatMap { it.lines }.joinToString("") { it.text }
        if (joined != plainSource) {
            issues += "排版拼接与原文不一致（字符丢失 / 乱序）"
        }
        var prevEnd = 0
        for (page in book.pages) {
            if (page.anchorStart < prevEnd) {
                issues += "页锚点回退：page ${page.pageIndex}"
            }
            prevEnd = page.anchorEnd
        }
        // 锚点下标按原文（含段间换行）口径：与内核 PlacedLine.start/end、接线桥
        // ChapterPlanBridge.isValid 对原文 text.length 的校验一致；上面拼接比对才去换行，
        // 两个长度口径不同，末页覆盖必须对 source.length，不能复用 plainSource.length。
        if (book.pages.isNotEmpty() && book.pages.last().anchorEnd != book.source.length) {
            issues += "末页锚点未覆盖原文末尾：${book.pages.last().anchorEnd} != ${book.source.length}"
        }
        return issues
    }
}
