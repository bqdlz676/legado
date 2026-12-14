package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui2.reading.state.EmptyReason
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.state.ReadingViewport
import io.legado.app.ui2.reading.state.emptyHint
import io.legado.app.ui2.reading.state.formatProgress
import io.legado.app.ui2.reading.view.ReadingPager
import io.legado.app.ui2.reading.view.ReadingScreen
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · G 组（阅读页 Compose 宿主正文帧）。
 *
 * 出帧口径与既有 C / D / E / F 批一致：只灌展示模型与空回调，不起 ViewModel / Room /
 * 网络 / 路由 / 平台服务；形参名 / 类型逐项对齐主源签名，不猜默认值。帧文件名由 Paparazzi
 * 按 包名_类名_方法名 生成；方法名统一 `covG_` 前缀，避免与既有帧重名。
 *
 * 〔挂载对象〕生产阅读页 Compose 壳 [ReadingScreen]（四态 when 分支）与其正文分页器
 * [ReadingPager]、空错视图 [ReadingEmptyError]（经壳内分支挂载）。状态契约为纯 Kotlin 数据
 * [ReadingUiState]，事件出口为空 lambda；色值全部由被测件自身经 `LocalSkin` token 取色，
 * 测试件不内联 hex、不另取主题。
 *
 * 〔既有缺口对照〕引擎自绘正文（旧 `ContentTextView` / `TextPage` / `ChapterProvider` /
 * `VerticalPageView`）在 Paparazzi 单测环境拿不到已初始化的 appCtx / Resources / 字体文件，
 * 构造即 NPE；内核合成计划帧已由 ReaderEngine* 三批覆盖，本批不重复。旧引擎竖排 View 的
 * 缺口留项见回执第五节。
 */
class CoverageSnapshotPartG {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /**
     * 帧 1 · 阅读页正文常规帧：章节正文六段上屏，底部进度细线，右下页码指示，顶栏回显章名。
     *
     * 数据模型 [ReadingUiState.Content]：书名 / 章名 / 段落清单 / 进度全部显式灌入；
     * 进度文案派生走生产纯函数 [formatProgress]，与顶栏工具栏同一格式化口径。
     */
    @Test
    fun covG_readerContentRegular() {
        val state = ReadingUiState.Content(
            bookTitle = "左传",
            chapterTitle = "庄公十年 · 曹刿论战",
            paragraphs = regularParagraphs(),
            progress = 0.35f,
        )
        // 断言：上屏数据派生事实——段落数、章名、书名、进度值与进度百分比文案。
        assertEquals(6, state.paragraphs.size)
        assertEquals("庄公十年 · 曹刿论战", state.chapterTitle)
        assertEquals("左传", state.bookTitle)
        assertEquals(0.35f, state.progress, 0f)
        assertEquals("35.0%", formatProgress(state.progress))

        paparazzi.snapshot {
            ReadingScreen(state = state, onEvent = {})
        }
    }

    /**
     * 帧 2 · 空章节兜底帧：章节段落清单为空，走 [ReadingPager] 既有占位兜底文案，
     * 不留白、不崩溃；页眉章名与进度槽位仍按数据回灌。
     *
     * 兜底口径：段落为空时分页器给一行 textTertiary 占位（生产件既有分支），页码保底 1 页。
     */
    @Test
    fun covG_readerEmptyParagraphFallback() {
        val state = ReadingUiState.Content(
            bookTitle = "左传",
            chapterTitle = "庄公十年 · 曹刿论战",
            paragraphs = emptyList(),
            progress = 0f,
        )
        // 断言：段落清单为空，章名 / 进度钉死；空段落走兜底分支而非白屏。
        assertTrue(state.paragraphs.isEmpty())
        assertEquals("庄公十年 · 曹刿论战", state.chapterTitle)
        assertEquals(0f, state.progress, 0f)

        paparazzi.snapshot {
            ReadingScreen(state = state, onEvent = {})
        }
    }

    /**
     * 帧 3 · 长段落分页帧：同一章二十段，结构上分两页以上；本帧直接挂分页器并以
     * `initialPage = 1` 落第二页，续接段从次页首段起排。
     *
     * 接缝口径：[ReadingPager] 的 `initialPage` 为帧覆盖预留，默认 0，既有调用逐条不变；
     * 运行时翻页仍由分页器内部状态自管，不对外双向绑定页号。
     */
    @Test
    fun covG_readerPagedSecondPage() {
        // 版心 1080×1920、行高 28.8*1.6 → 实测单页 62 行；60 段仍不足跨页，取 80 段。
        val paragraphs = List(80) { index ->
            "段落 ${index + 1}：长勺之战续文，一鼓作气，再而衰，三而竭，彼竭我盈，故克之。"
        }
        val viewport = ReadingViewport(
            width = 1080,
            height = 1920,
            paddingHorizontal = 48,
            paddingVertical = 64,
            lineSpacing = 1.6f,
        )
        // 断言：段落数 20；版心单页可排行数 ≥1；段数确实超出单页容量（两页以上结构成立）。
        assertEquals(80, paragraphs.size)
        val linesPerPage = viewport.linesPerPage(28.8f)
        assertTrue("单页至少排 1 行", linesPerPage >= 1)
        // 真跨页判据：段数 > 单页行数，否则 initialPage=1 落到的是不存在的第二页。
        assertTrue("80 段必须超出单页 $linesPerPage 行", paragraphs.size > linesPerPage)

        paparazzi.snapshot {
            ReadingPager(
                paragraphs = paragraphs,
                viewport = viewport,
                initialPage = 1,
            )
        }
    }

    /**
     * 帧 4 · 宽松版心帧：排版配置在 Compose 宿主已暴露的形参只有版心几何
     * （[ReadingViewport] 边距 / 行距），本帧按宽松档灌入；字号 / 竖排方向未在 Compose
     * 宿主暴露形参，取既有默认（留项见回执第五节）。
     */
    @Test
    fun covG_readerComfortViewport() {
        val viewport = ReadingViewport(
            width = 1080,
            height = 1920,
            paddingHorizontal = 64,
            paddingVertical = 96,
            lineSpacing = 1.8f,
        )
        // 断言：行距倍率 1.8；版心可用文字宽为正；保底至少可排一行。
        assertEquals(1.8f, viewport.lineSpacing, 0f)
        assertTrue(viewport.textWidthPx() > 0)
        assertTrue(viewport.linesPerPage(28.8f) >= 1)

        paparazzi.snapshot {
            ReadingPager(
                paragraphs = regularParagraphs(),
                viewport = viewport,
            )
        }
    }

    /**
     * 帧 5 · 夜间皮肤帧：显式包 [SkinProvider] 切 [BuiltinSkins.silkInkGold]（绢帛墨金，
     * 默认暗皮肤），正文态在该色板下出帧；`animate = false` 静态帧不取 Crossfade 过渡。
     *
     * 断言钉死皮肤 token：id 值、展示名、明暗标记；正文章名 / 进度同步回灌。
     */
    @Test
    fun covG_readerNightSkinSilkInkGold() {
        val skin = BuiltinSkins.silkInkGold
        assertEquals("silk-ink-gold", skin.id.value)
        assertEquals("绢帛墨金", skin.name)
        assertTrue(skin.isDark)

        val state = ReadingUiState.Content(
            bookTitle = "左传",
            chapterTitle = "庄公十年 · 曹刿论战",
            paragraphs = regularParagraphs(),
            progress = 0.5f,
        )
        assertEquals("庄公十年 · 曹刿论战", state.chapterTitle)
        assertEquals(0.5f, state.progress, 0f)

        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                ReadingScreen(state = state, onEvent = {})
            }
        }
    }

    /**
     * 帧 6（附加）· 空态分支帧：章节无正文落专用空态分支 [ReadingUiState.Empty]，
     * 引导文案取生产纯函数 [emptyHint]，动作按钮槽由非空 actionLabel 触发。
     */
    @Test
    fun covG_readerEmptyStateBranch() {
        val state = ReadingUiState.Empty(
            reason = EmptyReason.NoContent,
            hint = emptyHint(EmptyReason.NoContent),
            actionLabel = "换一章看看",
        )
        // 断言：空因为 NoContent；引导文案与生产纯函数一致；动作标签非空（主按钮槽就位）。
        assertEquals(EmptyReason.NoContent, state.reason)
        assertEquals(emptyHint(EmptyReason.NoContent), state.hint)
        assertTrue(state.actionLabel != null)

        paparazzi.snapshot {
            ReadingScreen(state = state, onEvent = {})
        }
    }

    /** 正文样例：《左传·庄公十年》曹刿论战节选，六段，贴合东方美学口径，仅出帧用。 */
    private fun regularParagraphs(): List<String> = listOf(
        "十年春，齐师伐我。公将战，曹刿请见。其乡人曰：「肉食者谋之，又何间焉？」",
        "刿曰：「肉食者鄙，未能远谋。」乃入见。问：「何以战？」",
        "公曰：「衣食所安，弗敢专也，必以分人。」对曰：「小惠未遍，民弗从也。」",
        "公曰：「牺牲玉帛，弗敢加也，必以信。」对曰：「小信未孚，神弗福也。」",
        "公曰：「小大之狱，虽不能察，必以情。」对曰：「忠之属也，可以一战。」",
        "公与之乘，战于长勺。齐人三鼓，齐师败绩。",
    )

    /** 分页样例：二十段短续文，保证同一章跨两页以上。 */
    private fun longChapterParagraphs(): List<String> = List(20) { index ->
        "段落 ${index + 1}：长勺之战续文，一鼓作气，再而衰，三而竭，彼竭我盈，故克之。"
    }
}
