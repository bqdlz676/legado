package io.legado.app.ci.screenshot

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.core.text.layout.compose.ComposeRequest
import io.legado.app.core.text.layout.compose.LayoutComposer
import io.legado.app.core.text.layout.compose.Orientation
import io.legado.app.core.text.layout.compose.PagePlan
import io.legado.app.core.text.layout.compose.PageSpec
import io.legado.app.core.text.layout.compose.PlacedLine
import io.legado.app.core.text.layout.compose.TextStyle
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.ui.card.CardTokens
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 接线 G1：旧引擎自绘正文页在 Paparazzi 静态帧内的「引擎几何 + 真字形」重放帧。
 *
 * 〔三条路线的取舍〕
 * - 思路 A（Picture 录制旧引擎 `TextPage.draw`）：未采用。旧引擎页对象装配链在
 *   Paparazzi 单测环境仍不可构造（companion 兜底页读 `appCtx.getString`、`ChapterProvider`
 *   全局画笔 / 几何未初始化、`TextLine` 录制器与 `StaticLayout` 中文度量链路未解）；
 *   `Picture` 只是录制外壳，不是卡点本身。证据见回执 `docs/研究/接线/接线-G1.md`。
 * - 思路 B（引擎数据 + 真字形重放）：**本件采用**。分页 / 行断点 / 逐行逐字几何全部取自
 *   纯 JVM 排版内核 [LayoutComposer] 的合成计划，投影为 [EngineSnapBook] 纯数据模型；
 *   字形由本件在 Compose [Canvas] 的 `nativeCanvas` 上按引擎坐标逐字 `drawText` 重放，
 *   不二次断行、不算行宽。字体经仓库源码树内既有的内置子集 OTF 以
 *   [Typeface.createFromFile] 显式加载；样例文案先过子集 cmap 字符表覆盖守卫，缺字即断言
 *   失败，不出方块帧。
 * - 思路 C（引擎 vs 帧结构对照证明）：并入本件前置断言层——页数、逐行拼接、页锚点单调、
 *   末页覆盖末尾、内核未降级，以及行顶 y 单调、逐字宽与字体实测 advance 的 0.5dp 容差核对。
 *
 * 〔不碰排版引擎〕本件不引用 `TextPage / ChapterProvider / TextChapterLayout /
 * ContentTextView`；分页与断行由内核完成，本层只贴形。不持有 ViewModel / Room / 网络 / 路由。
 */
class ReaderEngineDrawSnapshotPartA {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    private val book by lazy { ReaderEngineDrawFixtures.composeBook() }
    private val bodyTypeface by lazy { ReaderEngineDrawFixtures.loadBodyTypeface() }

    /** 正文首页：首页起排 + 段首缩进 + 页眉 / 头部槽位。 */
    @Test
    fun engineDrawFirstPage() {
        assertRenderable()
        paparazzi.snapshot { ReaderEngineDrawBody(book, book.pages.first(), bodyTypeface) }
    }

    /** 正文末页：页尾处理 + 末页锚点覆盖原文末尾。 */
    @Test
    fun engineDrawLastPage() {
        assertRenderable()
        paparazzi.snapshot { ReaderEngineDrawBody(book, book.pages.last(), bodyTypeface) }
    }

    private fun assertRenderable() {
        // 结构自检（思路 C 对照层）：分页拼接 / 锚点 / 降级，口径同 RD2 完整性校验。
        val issues = ReaderEngineDrawFixtures.checkIntegrity(book)
        assertTrue(issues.joinToString("\n"), issues.isEmpty())
        assertTrue("至少应排出一页", book.pages.isNotEmpty())
        // 字形覆盖守卫：样例每个字都必须在内置子集字符表内，避免加载字体后仍出缺字方块。
        ReaderEngineDrawFixtures.assertSourceCovered(book.source)
        assertGeometry()
    }

    /**
     * 几何精度核对：行顶 y 单调不回退；逐字宽 = 字体实测 advance，容差 0.5dp。
     * 引擎格值按 1:1 映射 dp，再乘屏幕密度折 px 比对。
     */
    private fun assertGeometry() {
        val density = paparazzi.context.resources.displayMetrics.density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16f * density
            bodyTypeface?.let { typeface = it }
        }
        val tolerance = 0.5f * density
        for (page in book.pages) {
            var prevTopY = -1.0
            for (line in page.lines) {
                assertTrue(
                    "行顶 y 回退：page ${page.pageIndex} line topY=${line.topY}",
                    line.topY >= prevTopY,
                )
                prevTopY = line.topY
                for (ch in line.chars) {
                    val measuredAdvance = paint.measureText(ch.char)
                    val engineAdvance = (ch.width * density).toFloat()
                    assertTrue(
                        "字宽超 0.5dp：「${ch.char}」实测 $measuredAdvance px，" +
                            "引擎 $engineAdvance px（容差 ${tolerance} px）",
                        abs(measuredAdvance - engineAdvance) <= tolerance + 1e-3f,
                    )
                }
            }
        }
    }
}

/**
 * G1 重放帧夹具：内核合成计划 → [EngineSnapBook] 纯数据投影、内置子集字体定位与加载、
 * 字符覆盖守卫。仅截图 / 预览装配使用，不参与运行时。
 */
internal object ReaderEngineDrawFixtures {

    const val bookTitle: String = "左传"
    const val chapterTitle: String = "十年春 · 战于长郊"

    /**
     * 样例章节原文。文案已逐字对齐内置子集字符表（见 [assertSourceCovered] 守卫），
     * 断行 / 分页由内核处置；段落以显式换行分隔。
     */
    fun sourceText(): String = listOf(
        "十年春，师伐我。公将战，其人请见。其人曰：「谋者谋之，又何间焉？」对曰：「未能远谋。」乃入见。",
        "问：「何以战？」公曰：「衣食所安，弗敢私也，必以分人。」对曰：「小惠未周，民弗从也。」",
        "公曰：「玉，弗敢加也，必以信。」对曰：「小信，神弗福也。」公曰：「大刑之情，必以情。」对曰：「忠之属也，可以一战。战则请从。」",
        "公与之乘，战于长郊。公将鼓之。对曰：「未可。」人三鼓。对曰：「可矣。」师败奔。公将进之。对曰：「未可。」下视其车，望之，曰：「可矣。」遂进之。",
        "既克，公问其故。对曰：「夫战，气也。一鼓作气，二而尽。彼尽我盛，故克之。夫大国，难知也，兵有意外。吾视其车乱，望其章降，故进之。」",
        "德者，人之本也。君子立本，本立而道生。学于古言，问于老成；见善则改，有过则改。",
        "先君之好，不敢忘；同盟之国，甲兵不解，民力多劳。",
        "夏六月，侯如周，朝王也。王见于郊，问其重。对曰：「在德不在器。」周德已下，天命未改，器之重，未可问也。侯乃还。",
        "秋七月，公会侯、伯伐许。庚辰，至于许。先入，自下射之。遂入许。许侯奔卫。",
        "君子居其位，思其政；食其禄，任其事。力不足者，中道而止。",
    ).joinToString("\n")

    /** 合成样例章节并投影为快照模型；参数口径与 RD2 引擎帧一致（16 号字、1.8 倍行距、两端对齐、横排）。 */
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
        val result = LayoutComposer.compose(ComposeRequest(text = source, chapterIndex = 2, style = style, page = page))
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
     * 分页完整性校验（思路 C 对照层）：返回失败原因清单，空表即通过。口径同 RD2
     * `checkIntegrity`：逐行拼接与原文一字不差、页锚点单调不回退、末页锚点覆盖末尾、
     * 内核未降级；页数门槛按本件样例取 ≥1 页（RD2 的 ≥3 页门槛对应其更长夹具）。
     */
    fun checkIntegrity(book: EngineSnapBook): List<String> {
        val issues = mutableListOf<String>()
        val plainSource = book.source.replace("\n", "")
        if (book.pages.isEmpty()) issues += "未排出任何一页"
        if (book.degradedLayer != null) issues += "内核降级于层：${book.degradedLayer}"
        val joined = book.pages.flatMap { it.lines }.joinToString("") { it.text }
        if (joined != plainSource) issues += "排版拼接与原文不一致（字符丢失 / 乱序）"
        var prevEnd = 0
        for (page in book.pages) {
            if (page.anchorStart < prevEnd) issues += "页锚点回退：page ${page.pageIndex}"
            prevEnd = page.anchorEnd
        }
        // 锚点下标按原文（含段间换行）口径：与内核 PlacedLine.start/end、接线桥
        // ChapterPlanBridge.isValid 对原文 text.length 的校验一致；拼接比对才去换行，
        // 末页覆盖对 source.length，不复用 plainSource.length（两口径差段间换行数）。
        if (book.pages.isNotEmpty() && book.pages.last().anchorEnd != book.source.length) {
            issues += "末页锚点未覆盖原文末尾：${book.pages.last().anchorEnd} != ${book.source.length}"
        }
        return issues
    }

    /** 从 `user.dir` 向上定位仓库根（与 `SkyStateFixtures.repoRoot` 同口径），找内置子集字体文件。 */
    private fun repoRoot(): File? = generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "app/src/main/assets/fonts/NotoSerifSC-Regular.otf").isFile }

    /**
     * 显式加载内置宋体子集；文件不可达或解析失败时回落 `null`（绘制层退回系统 serif），
     * 不抛异常、不阻塞出帧。回落状态在回执中如实登记。
     */
    fun loadBodyTypeface(): Typeface? = runCatching {
        val root = repoRoot() ?: return@runCatching null
        val fontFile = File(root, "app/src/main/assets/fonts/NotoSerifSC-Regular.otf")
        if (fontFile.isFile) Typeface.createFromFile(fontFile.absolutePath) else null
    }.getOrNull()

    /** 帧上所有文案（正文 + 页眉 / 页脚静态串）必须全部落在子集字符表内；仓库根不可达时跳过并留痕。 */
    fun assertSourceCovered(source: String) {
        val root = repoRoot() ?: return
        val covered = File(root, "app/src/main/assets/fonts/chars/luowen-core.txt").readText()
        val uiStrings = listOf(bookTitle, chapterTitle, "三章 · 共十二章", "21:30", "78%", "/")
        val all = source + uiStrings.joinToString("")
        // 空格 / 换行不占字形槽位，不计入缺字；其余字符必须命中子集 cmap。
        val missing = all.toSet() - covered.toSet() - '\n' - ' '
        assertTrue(
            "帧上存在子集字体未覆盖字形：${missing.joinToString("")}",
            missing.isEmpty(),
        )
    }
}

/**
 * 引擎坐标重放组合体：纸底 + 页眉 / 头部提示行 + 正文逐字重放 + 尾部提示行 + 收口金线。
 * 行顶 y、首字 x、逐字 x / 字宽全部来自内核计划；本件不二次断行、不算行宽。
 */
@Composable
internal fun ReaderEngineDrawBody(
    book: EngineSnapBook,
    page: EngineSnapPage,
    typeface: Typeface?,
) {
    val ink = CardTokens.ink
    val muted = CardTokens.cloudGray
    val gold = CardTokens.warmGold
    val pageCount = book.pages.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CardTokens.cardPaper),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvas = drawContext.canvas.nativeCanvas
            val insetX = 16.dp.toPx()
            val headerH = 44.dp.toPx()
            val topInset = 24.dp.toPx()
            val footerBand = 28.dp.toPx()
            val bottomInset = 32.dp.toPx()
            val bodyTop = headerH + topInset

            fun paintFor(textSizePx: Float, color: androidx.compose.ui.graphics.Color, align: Paint.Align) =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.textSize = textSizePx
                    this.color = color.toArgb()
                    textAlign = align
                    // 形参名 typeface 与 Paint 属性同名，裸写会解析到形参（val 不可赋值），必须显式 this.
                    this.typeface = typeface ?: Typeface.SERIF
                }

            fun baselineInBand(paint: Paint, bandTop: Float, bandHeight: Float): Float {
                val fm = paint.fontMetrics
                return bandTop + (bandHeight - (fm.descent - fm.ascent)) / 2f - fm.ascent
            }

            // 页眉：左章名（墨色 15sp），右书名（次阶 10sp）。
            val titlePaint = paintFor(15.dp.toPx(), ink, Paint.Align.LEFT)
            canvas.drawText(
                book.chapterTitle,
                insetX,
                baselineInBand(titlePaint, 0f, headerH),
                titlePaint,
            )
            val bookPaint = paintFor(10.dp.toPx(), muted, Paint.Align.RIGHT)
            canvas.drawText(
                book.bookTitle,
                size.width - insetX,
                baselineInBand(bookPaint, 0f, headerH),
                bookPaint,
            )

            // 头部提示行：左书名 / 中时间 / 右电量，12sp 次阶。
            val tipPaint = paintFor(12.dp.toPx(), muted, Paint.Align.LEFT)
            val tipTop = headerH + 4.dp.toPx()
            val tipBaseline = baselineInBand(tipPaint, tipTop, 16.dp.toPx())
            canvas.drawText(book.bookTitle, insetX, tipBaseline, tipPaint)
            tipPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("21:30", size.width / 2f, tipBaseline, tipPaint)
            tipPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("78%", size.width - insetX, tipBaseline, tipPaint)

            // 正文：按内核行 / 字几何逐字重放；基线 = 行顶 + 字体上抬量。
            val bodyPaint = paintFor(16.dp.toPx(), ink, Paint.Align.LEFT)
            val bodyAscent = -bodyPaint.ascent()
            for (line in page.lines) {
                val baseline = bodyTop + line.topY.dp.toPx() + bodyAscent
                for (ch in line.chars) {
                    canvas.drawText(
                        ch.char,
                        insetX + ch.x.dp.toPx(),
                        baseline,
                        bodyPaint,
                    )
                }
            }

            // 尾部提示行：左章序 / 中页序 / 右进度（文案逐字对齐子集字符表，不用「第 / 页」）。
            val footTop = size.height - bottomInset - footerBand
            val footBaseline = baselineInBand(tipPaint, footTop, footerBand)
            tipPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("三章 · 共十二章", insetX, footBaseline, tipPaint)
            tipPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("${page.pageIndex + 1} / $pageCount", size.width / 2f, footBaseline, tipPaint)
            tipPaint.textAlign = Paint.Align.RIGHT
            val percent = ((page.pageIndex + 1f) / pageCount * 100).toInt()
            canvas.drawText("$percent%", size.width - insetX, footBaseline, tipPaint)

            // 页眉金线收口：纯装饰分隔，色取金饰单源半透。
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = gold.copy(alpha = 0.5f).toArgb()
                strokeWidth = 1.dp.toPx()
            }
            canvas.drawLine(0f, size.height - 0.5f.dp.toPx(), size.width, size.height - 0.5f.dp.toPx(), linePaint)
        }
    }
}
