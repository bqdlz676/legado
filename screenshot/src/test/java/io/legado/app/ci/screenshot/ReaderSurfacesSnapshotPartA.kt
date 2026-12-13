package io.legado.app.ci.screenshot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.help.bubble.BubbleContent
import io.legado.app.help.bubble.BubbleKind
import io.legado.app.help.bubble.contract.Action
import io.legado.app.ui.book.read.ink.BubbleAnchor
import io.legado.app.ui.book.read.ink.InkBubble
import io.legado.app.ui.book.read.ink.InkBottomBar
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.card.CardBase
import io.legado.app.ui.card.CardState
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.card.EntityRowCard
import io.legado.app.ui.card.ShareBg
import io.legado.app.ui.card.ShareCard
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.globe.GlobeTokens
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 阅读器缺失界面帧 · Part A（气泡 / 横排 / 统计 / 名物卡 / 分享卡）。
 *
 * 出帧口径：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由；生产侧可脱离
 * 分页引擎 View 独立渲染的 Compose 件直接复用（签名逐项对齐主源），生产侧尚无 Compose
 * 承接面的界面（选区动作条、D20 横排壳、S05 统计页、S04 名物考 Sheet）按规格 token
 * 在本文件内做纯 Compose 镜像，色值 / 字阶 / 几何一律取 [CardTokens] / [InkTokens] /
 * [ComponentPalette] 单源，不写裸 hex；帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 〔不碰排版引擎〕镜像件不引用 `TextPage` / `ChapterProvider` / `TextChapterLayout`；
 * 横排正文行几何复用 [ReaderEngineFixtures] 内核算出的合成计划投影，组合层不二次断行。
 */
class ReaderSurfacesSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    private val engineBook by lazy { ReaderEngineFixtures.composeBook() }

    // ───────────────────────────── 一、气泡 ─────────────────────────────

    /**
     * 地名释义气泡（生产件 [InkBubble] 直接入帧）。
     *
     * 规格锚点：
     * - 切片-02 §4 位置铁律（R-S-079/080）：气泡在原文上方 8dp，箭头对准原字水平中心，
     *   不遮当前句；定位几何由 [io.legado.app.ui.book.read.ink.BubblePlacer] 纯函数承担。
     * - 气泡度量（R-V-818/822/824/825）：圆角 12dp、与原字间距 8dp、尖角宽 12dp、高 8dp。
     * - 变体强调色（R-V 变体口径）：地名走暖金标签；容器统一绢帛磨砂 + 1px 暖金边。
     *
     * 夹具口径：kind 取地名（不走人物分支，避免出场表 / ReadBook 读表链路）；动作仅一枚
     * 「地图」OpenMap，回调全空 lambda；候选为空列表，不塞假数据。锚点 px 由测试侧灌入，
     * 上下翻转 / 越界夹取仍走生产 [BubblePlacer]。
     */
    @Test
    fun bubblePlaceDictionary() {
        val content = BubbleContent(
            kind = BubbleKind.PLACE,
            token = "长勺",
            phonetic = "cháng sháo",
            headline = "长勺 · 鲁地邑名",
            body = "春秋鲁邑，今山东莱芜东北。长勺之战即发生于此：庄公十年齐师伐我，曹刿论战之地。",
            detail = "长勺，春秋鲁地名。《左传·庄公十年》：「公与之乘，战于长勺。」其地在今山东省莱芜市东北。",
            actions = listOf(Action.OpenMap(placeId = "place-changshao", placeName = "长勺")),
            candidates = emptyList(),
            source = "《左传 · 庄公十年》",
        )
        val anchor = BubbleAnchor(
            centerX = 180f,
            topY = 300f,
            bottomY = 332f,
            lineTopY = 300f,
            lineBottomY = 332f,
        )
        paparazzi.snapshot {
            Box(
                modifier = Modifier.fillMaxSize().background(CardTokens.cardPaper),
            ) {
                InkBubble(
                    content = content,
                    anchor = anchor,
                    onAction = {},
                    onCandidateSelected = {},
                    onDismiss = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    /**
     * 选区动作条镜像（生产 Compose 选区菜单尚未落地；现有旧链路仅 `TextSelectMenuConfig`
     * 键位 copy / highlight / bookmark / share 与图标兜底规格）。
     *
     * 规格锚点：
     * - 图标清单（R-V-370/371）：复制 `ic_popup_copy`、划线 `ic_popup_highlight`，使用屏
     *   U5 · U6；缺失兜底 24×24dp 圆角方框（tagRadius 4dp、1.5px 云灰 @40%）+ 中央 4dp 圆点。
     * - 图标形（R-S-848/849）：复制两枚重叠细线方块；划线一条横线两端圆点 + 笔尖倒三角。
     * - 气泡度量复用气泡单源：圆角 12dp、间距 8dp、尖角 12×8dp（与释义气泡同一几何令牌）。
     *
     * 镜像口径：纸底上绘一行被选中的正文（暖金 18% 底高亮，字始终墨色，R-V-1035 高亮口径）；
     * 悬浮动作条四枚：复制 / 划线 / 笔记 / 分享，每枚 24dp 图标兜底位 + 12sp 古铜标签；
     * 条体 1px 暖金边、12dp 圆角，底部尖角 12×8dp 对准选区水平中心。回调全空。
     */
    @Test
    fun selectionActionMenu() {
        paparazzi.snapshot {
            Box(
                modifier = Modifier.fillMaxSize().background(CardTokens.cardPaper),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .padding(top = 72.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BasicText(
                        text = "十年春，齐师伐我。公将战，曹刿请见。",
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text16,
                            color = CardTokens.ink,
                            lineHeight = 28.8.sp,
                        ),
                    )
                    // 选中段：暖金 18% 底，字不改色（R-V-1035 五种高亮只改底不改字口径）。
                    BasicText(
                        text = "「肉食者鄙，未能远谋。」",
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text16,
                            color = CardTokens.ink,
                            lineHeight = 28.8.sp,
                            background = CardTokens.warmGold.copy(alpha = 0.18f),
                        ),
                    )
                    BasicText(
                        text = "乃入见。问：「何以战？」",
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text16,
                            color = CardTokens.ink,
                            lineHeight = 28.8.sp,
                        ),
                    )
                }

                SelectionActionMenu(
                    actions = listOf(
                        "复制" to SelectionIcon.Copy,
                        "划线" to SelectionIcon.Highlight,
                        "笔记" to SelectionIcon.Bookmark,
                        "分享" to SelectionIcon.Share,
                    ),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
                )
            }
        }
    }

    /** 选区动作条内图标类别：形位按切片-24 图标全集口径，兜底位见 R-V-1088。 */
    private enum class SelectionIcon { Copy, Highlight, Bookmark, Share }

    /**
     * 选区动作条镜像体：磨砂纸面 + 1px 暖金边 + 12dp 圆角 + 底部尖角。
     * 图标未接 77 件图标槽，本帧按 R-V-1088 兜底形绘制圆角方框 + 中心圆点，不留空白位。
     */
    @Composable
    private fun SelectionActionMenu(
        actions: List<Pair<String, SelectionIcon>>,
        modifier: Modifier = Modifier,
    ) {
        Column(modifier = modifier) {
            Row(
                modifier = Modifier
                    .background(InkTokens.BG_SURFACE, RoundedCornerShape(12.dp))
                    .border(1.dp, InkTokens.BRAND_GOLD, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions.forEach { (label, icon) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SelectionIconSlot(icon)
                        BasicText(
                            text = label,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = CardTokens.text12,
                                color = InkTokens.BRAND_COPPER,
                            ),
                        )
                    }
                }
            }
            // 尖角朝上指回选区：宽 12dp、高 8dp，水平中心对准锚点（R-V-824/825）。
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Canvas(
                    modifier = Modifier
                        .width(InkTokens.BUBBLE_ARROW_WIDTH)
                        .height(InkTokens.BUBBLE_ARROW_HEIGHT),
                ) {
                val w = InkTokens.BUBBLE_ARROW_WIDTH.toPx()
                val h = InkTokens.BUBBLE_ARROW_HEIGHT.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, h)
                    lineTo(w, h)
                    lineTo(w / 2f, 0f)
                    close()
                }
                drawPath(path, InkTokens.BG_SURFACE)
            }
        }
        }
    }

    /** 24×24dp 图标兜底位：tagRadius 4dp、1.5px 云灰 @40%、中心 4dp 圆点（R-V-1088）。 */
    @Composable
    private fun SelectionIconSlot(icon: SelectionIcon) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .border(
                    width = 1.5.dp,
                    color = CardTokens.cloudGray.copy(alpha = 0.40f),
                    shape = RoundedCornerShape(ComponentTokens.tagRadius),
                ),
            contentAlignment = Alignment.Center,
        ) {
            when (icon) {
                // 复制：两枚重叠细线方块（R-S-848 形位）。
                SelectionIcon.Copy -> Canvas(Modifier.size(16.dp)) {
                    val s = size.minDimension
                    drawRect(
                        color = CardTokens.cloudGray,
                        topLeft = Offset(s * 0.18f, s * 0.10f),
                        size = androidx.compose.ui.geometry.Size(s * 0.55f, s * 0.55f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
                    )
                    drawRect(
                        color = CardTokens.cloudGray,
                        topLeft = Offset(s * 0.38f, s * 0.38f),
                        size = androidx.compose.ui.geometry.Size(s * 0.55f, s * 0.55f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
                    )
                }
                // 划线：横线两端圆点 + 笔尖倒三角（R-S-849 形位）。
                SelectionIcon.Highlight -> Canvas(Modifier.size(16.dp)) {
                    val s = size.minDimension
                    drawLine(
                        color = CardTokens.cloudGray,
                        start = Offset(s * 0.18f, s * 0.62f),
                        end = Offset(s * 0.82f, s * 0.62f),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                    drawCircle(color = CardTokens.cloudGray, radius = 1.5.dp.toPx(), center = Offset(s * 0.18f, s * 0.62f))
                    drawCircle(color = CardTokens.cloudGray, radius = 1.5.dp.toPx(), center = Offset(s * 0.82f, s * 0.62f))
                    val tri = androidx.compose.ui.graphics.Path().apply {
                        moveTo(s * 0.42f, s * 0.30f)
                        lineTo(s * 0.58f, s * 0.30f)
                        lineTo(s * 0.50f, s * 0.16f)
                        close()
                    }
                    drawPath(tri, CardTokens.cloudGray)
                }
                // 笔记 / 分享：图标槽未接通，按 R-V-1088 中心 4dp 圆点兜底。
                else -> Box(
                    Modifier
                        .size(4.dp)
                        .background(CardTokens.cloudGray, CircleShape),
                )
            }
        }
    }

    // ───────────────────────────── 二、横排阅读（D20） ─────────────────────────────

    /**
     * 横排阅读完整界面镜像：顶栏 + 横排正文 + 页码行 + 阅读底栏 + 贴底 2dp 进度条。
     *
     * 规格锚点（D20，R-V-1028…1051）：
     * - 左右边距 sp_16、正文上下留白 sp_24、段间距 sp_12；首行缩进两字宽；行距 1.8 倍字高。
     * - 正文 text16 / ink；章节标题 text18 / ink；页码与进度 text11 / TEXT_SECONDARY。
     * - 顶栏书名 text14 / TEXT_SECONDARY（R-V-1036）。
     * - 底部进度条贴屏底、高 2dp、两端不留圆角；填充 warmGold，槽底 colorDivider（R-V-1030/1049/1050）；
     *   进度条上方 8dp 为页码文字安全区。
     *
     * 正文行 / 行落点复用 [ReaderEngineFixtures.composeBook] 内核横排合成计划；底栏复用生产
     * [InkBottomBar]（visible / progress + 空回调）。本帧不构造旧引擎 View 链路。
     */
    @Test
    fun d20HorizontalReader() {
        assertEngineIntegrity()
        val page = engineBook.pages.first()
        val pageCount = engineBook.pages.size
        paparazzi.snapshot {
            Box(
                modifier = Modifier.fillMaxSize().background(CardTokens.cardPaper),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 顶栏：左章名墨色，右书名次级 14sp（R-V-1036）。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        BasicText(
                            text = engineBook.chapterTitle,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = CardTokens.text16,
                                color = CardTokens.ink,
                            ),
                            maxLines = 1,
                        )
                        BasicText(
                            text = engineBook.bookTitle,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = CardTokens.text14,
                                color = Color(ComponentPalette.TEXT_SECONDARY),
                            ),
                            maxLines = 1,
                        )
                    }

                    // 正文列：行顶 y / 首字 x 取内核几何；text16 墨色，行距 1.8 倍字高。
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(top = 24.dp),
                    ) {
                        page.lines.forEach { line ->
                            Box(
                                Modifier.offset {
                                    IntOffset(line.xStart.dp.roundToPx(), line.topY.dp.roundToPx())
                                },
                            ) {
                                BasicText(
                                    text = line.text,
                                    style = TextStyle(
                                        fontFamily = InkFonts.composeFamily,
                                        fontSize = CardTokens.text16,
                                        color = CardTokens.ink,
                                        lineHeight = 28.8.sp,
                                    ),
                                )
                            }
                        }
                    }

                    // 页码安全区：进度条上方 8dp（R-V-1030），文字 text11 次级。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val tip = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text11,
                            color = Color(ComponentPalette.TEXT_SECONDARY),
                        )
                        BasicText("第三章 · 共十二章", style = tip, maxLines = 1)
                        BasicText("第 ${page.pageIndex + 1} 页 · 共 $pageCount 页", style = tip, maxLines = 1)
                        BasicText("35%", style = tip, maxLines = 1)
                    }

                    InkBottomBar(
                        visible = true,
                        progress = 0.35f,
                        onCatalog = {},
                        onTts = {},
                        onMenu = {},
                        onSeek = {},
                    )

                    // 贴底 2dp 进度条：槽底 colorDivider，填充 warmGold，无圆角（R-V-1050/1051）。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(Color(GlobeTokens.colorDivider)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.35f)
                                .height(2.dp)
                                .background(CardTokens.warmGold),
                        )
                    }
                }
            }
        }
    }

    // ───────────────────────────── 三、阅读统计（S05） ─────────────────────────────

    /**
     * 统计页有记录态：2×2 数据块 + 周日柱图。
     *
     * 规格锚点（S05，R-V-1207…1211）：
     * - 页面边距 sp_16；四格 2×2，块间距 sp_12，块高 88dp，圆角 cardRadius。
     * - 块数值 text22 / ink；块标签 text11 / TEXT_SECONDARY；数字走 tabular nums 字族。
     * - 柱图区高 160dp，柱宽 12dp，柱间距 sp_8，基准线 1px colorDivider；柱体 warmGold 装饰；
     *   轴标 text10 / TEXT_SECONDARY；今日数值 text14 / BRAND_COPPER（金色文字用古铜）。
     *
     * 生产侧尚无 Compose 统计屏（旧 `ReadStatsActivity` 不在本批可注入缝内），本帧为规格镜像，
     * 数据为离线夹具，不读 vocab_log / 阅读进度缓存 / 气泡点击日志。
     */
    @Test
    fun statsWeekOverview() {
        val blocks = listOf(
            StatsBlock("阅读时长", "47", "分"),
            StatsBlock("阅读页数", "128", "页"),
            StatsBlock("阅读字数", "3,642", "字"),
            StatsBlock("点按气泡", "23", "次"),
        )
        val weekHeights = listOf(0.35f, 0.55f, 0.20f, 0.80f, 0.45f, 0.65f, 0.90f)
        val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
        paparazzi.snapshot {
            StatsScreen(
                blocks = blocks,
                weekHeights = weekHeights,
                weekLabels = weekLabels,
                todayIndex = 6,
                todayValue = "12 分",
                empty = false,
            )
        }
    }

    /**
     * 统计页空记录态：四格显 0 不隐藏；柱图区基准线 + 7 枚 2dp 高占位柱（skeletonShade），
     * 下方 type_12 文案位（R-V-1212）。
     */
    @Test
    fun statsEmptyRecords() {
        val blocks = listOf(
            StatsBlock("阅读时长", "0", "分"),
            StatsBlock("阅读页数", "0", "页"),
            StatsBlock("阅读字数", "0", "字"),
            StatsBlock("点按气泡", "0", "次"),
        )
        val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
        paparazzi.snapshot {
            StatsScreen(
                blocks = blocks,
                weekHeights = List(7) { 0f },
                weekLabels = weekLabels,
                todayIndex = -1,
                todayValue = "",
                empty = true,
            )
        }
    }

    /** 数据块夹具：数值 + 单位 + 标签；纯展示，不持有时间戳 / 查询状态。 */
    private data class StatsBlock(val label: String, val value: String, val unit: String)

    /** 统计页镜像体：2×2 块阵 + 周柱图；空态占位柱与文案位按 R-V-1212 绘制。 */
    @Composable
    private fun StatsScreen(
        blocks: List<StatsBlock>,
        weekHeights: List<Float>,
        weekLabels: List<String>,
        todayIndex: Int,
        todayValue: String,
        empty: Boolean,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(CardTokens.cardPaper)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                text = "阅读统计",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = CardTokens.text18,
                    color = CardTokens.ink,
                ),
            )

            // 2×2 数据块：块高 88dp、间距 12dp、圆角 cardRadius（R-V-1207）。
            blocks.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { block ->
                        CardBase(
                            state = CardState.Default,
                            modifier = Modifier
                                .weight(1f)
                                .height(88.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                BasicText(
                                    text = block.label,
                                    style = TextStyle(
                                        fontFamily = InkFonts.composeFamily,
                                        fontSize = CardTokens.text11,
                                        color = Color(ComponentPalette.TEXT_SECONDARY),
                                    ),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    BasicText(
                                        text = block.value,
                                        style = TextStyle(
                                            fontFamily = InkFonts.composeNumberFamily,
                                            fontSize = CardTokens.text22,
                                            color = CardTokens.ink,
                                        ),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    BasicText(
                                        text = block.unit,
                                        style = TextStyle(
                                            fontFamily = InkFonts.composeFamily,
                                            fontSize = CardTokens.text11,
                                            color = Color(ComponentPalette.TEXT_SECONDARY),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 周柱图区：高 160dp，柱宽 12dp、间距 8dp，基准线 1px colorDivider（R-V-1208）。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    weekLabels.forEachIndexed { index, label ->
                        val ratio = weekHeights.getOrElse(index) { 0f }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (index == todayIndex && !empty) {
                                BasicText(
                                    text = todayValue,
                                    style = TextStyle(
                                        fontFamily = InkFonts.composeFamily,
                                        fontSize = CardTokens.text14,
                                        color = Color(ComponentPalette.BRAND_COPPER),
                                    ),
                                )
                            }
                            val barHeightDp = when {
                                empty -> 2.dp
                                ratio <= 0f -> 2.dp
                                else -> (ratio * 96f).dp
                            }
                            Box(
                                modifier = Modifier
                                    .width(12.dp)
                                    .height(barHeightDp)
                                    .background(
                                        if (empty) CardTokens.skeletonShade else CardTokens.warmGold,
                                        RoundedCornerShape(ComponentTokens.tagRadius),
                                    ),
                            )
                            BasicText(
                                text = label,
                                style = TextStyle(
                                    fontFamily = InkFonts.composeFamily,
                                    fontSize = CardTokens.text10,
                                    color = Color(ComponentPalette.TEXT_SECONDARY),
                                ),
                            )
                        }
                    }
                }
                // 基准线：1px colorDivider。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(GlobeTokens.colorDivider)),
                )
            }

            if (empty) {
                BasicText(
                    text = "暂无阅读记录，翻开第一章便会在此累计。",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = CardTokens.text12,
                        color = Color(ComponentPalette.TEXT_SECONDARY),
                    ),
                )
            }
        }
    }

    // ───────────────────────────── 四、名物卡（S04 / 名物条目行） ─────────────────────────────

    /**
     * 名物条目行卡（生产件 [EntityRowCard] 直接入帧，R-S-942）。
     *
     * 规格锚点：名称 14sp 墨色 Bold；年代·国别·类别 10sp 石青；一句话描述 11sp 云灰；
     * 出处 9sp 石青斜体；高自适应 60–80dp；点击半屏 Sheet 展开完整描述，本卡只留 onClick 空回调。
     */
    @Test
    fun artifactRowEntries() {
        paparazzi.snapshot {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CardTokens.cardPaper)
                    .padding(vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EntityRowCard(
                    name = "干将",
                    meta = "春秋 · 吴 · 名物兵器",
                    desc = "春秋吴人善铸剑，干将与莫邪为夫妇，雌雄二剑传世。",
                    source = "《吴越春秋 · 阖闾内传》",
                    onClick = {},
                    state = CardState.Default,
                )
                EntityRowCard(
                    name = "莫邪",
                    meta = "春秋 · 吴 · 名物兵器",
                    desc = "干将之妻，二人合铸宝剑，后世以莫邪名其阴剑。",
                    source = "《吴越春秋 · 阖闾内传》",
                    onClick = {},
                    state = CardState.Default,
                )
                EntityRowCard(
                    name = "赤霄",
                    meta = "汉 · 宫廷 · 名物兵器",
                    desc = "汉高祖斩白蛇之剑，剑名赤霄，相传得于南山。",
                    source = "《西京杂记》",
                    onClick = {},
                    state = CardState.Default,
                )
            }
        }
    }

    /**
     * 名物考半屏 Sheet 镜像（S04；生产 Sheet 承接面尚未 Compose 落地）。
     *
     * 规格锚点（S04，R-V-1191…1194）：
     * - Sheet 顶圆角 cardRadius，内容区内边距 sp_24；首行名物名与类目标签同行，标签距名 sp_8。
     * - 名物名 text18 / ink；类目标签 text10 / BRAND_COPPER（不用暖金，10sp 太小）。
     * - 释义正文 text14 / ink；出处与坐标 text11 / TEXT_SECONDARY。
     * - 遮罩 bgOverlay 45% 茶玻（R-V-1201）；Sheet 底色 cardPaper（R-V-1202）。
     */
    @Test
    fun artifactDetailSheet() {
        paparazzi.snapshot {
            Box(modifier = Modifier.fillMaxSize()) {
                // 茶玻遮罩：45% 透明度，不压正文文字。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(GlobeTokens.bgOverlay).copy(alpha = 0.45f)),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(CardTokens.cardPaper)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = "干将",
                            style = TextStyle(
                                fontFamily = InkFonts.composeTitleFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = CardTokens.text18,
                                color = CardTokens.ink,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            text = "名物 · 兵器",
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = CardTokens.text10,
                                color = Color(ComponentPalette.BRAND_COPPER),
                            ),
                        )
                    }
                    listOf(
                        "春秋吴人，与莫邪夫妇同铸剑。",
                        "剑成，阳名干将，阴名莫邪，俱为传世名器；后世诗文以干将莫邪并称。",
                    ).forEach { sense ->
                        BasicText(
                            text = sense,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = CardTokens.text14,
                                color = CardTokens.ink,
                                lineHeight = 22.sp,
                            ),
                        )
                    }
                    BasicText(
                        text = "出处 · 《吴越春秋 · 阖闾内传》",
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = CardTokens.text11,
                            color = Color(ComponentPalette.TEXT_SECONDARY),
                        ),
                    )
                }
            }
        }
    }

    // ───────────────────────────── 五、分享卡（S06 / D29） ─────────────────────────────

    /**
     * 书摘分享卡 · 纸白底（生产件 [ShareCard] 直接入帧，明档）。
     *
     * 规格锚点：切片-25 分享卡（R-S-944）：文段 18sp 墨色；出处 10sp 石青横排；右下落文金点 8dp；
     * 背景四套可选（纸白 / 暗色 / 护眼 / 宣纸纹理）+ 极淡暖金渐变 opacity 0.05。
     * 导出矩阵（R-V-308）：书摘 PNG 1080×1350（4:5），正文墨色、出处行暖金，不含排版边框。
     */
    @Test
    fun shareCardPaper() {
        paparazzi.snapshot {
            Box(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                ShareCard(
                    text = "十年春，齐师伐我。公将战，曹刿请见。其乡人曰：「肉食者谋之，又何间焉？」",
                    source = "《左传 · 庄公十年》",
                    vertical = false,
                    bg = ShareBg.Paper,
                    sheetName = "左传",
                    date = "2026-12-13",
                    state = CardState.Default,
                    modifier = Modifier.size(280.dp, 350.dp),
                )
            }
        }
    }

    /**
     * 书摘分享卡 · 夜阑暗底（生产件 [ShareCard]，暗档）。
     *
     * 翻色口径（生产件内既有裁定）：暗底取基座墨色，正文翻纸白、出处翻云灰，保证明度层次；
     * 暖金 0.05 渐变叠层在暗底同样保留一缕金辉。R-V-1227：深底禁用 ink 字，走 cloudGray 次级。
     */
    @Test
    fun shareCardDark() {
        paparazzi.snapshot {
            Box(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                ShareCard(
                    text = "一鼓作气，再而衰，三而竭。彼竭我盈，故克之。",
                    source = "《左传 · 庄公十年》",
                    vertical = false,
                    bg = ShareBg.Dark,
                    sheetName = "左传",
                    date = "2026-12-13",
                    state = CardState.Default,
                    modifier = Modifier.size(280.dp, 350.dp),
                )
            }
        }
    }

    /** 横排引擎分页完整性前置断言：与 RD2 引擎帧同一套回源校验，不过则帧不出。 */
    private fun assertEngineIntegrity() {
        val issues = ReaderEngineFixtures.checkIntegrity(engineBook)
        assertTrue(issues.joinToString("\n"), issues.isEmpty())
        assertTrue(engineBook.pages.size >= 3)
    }
}
