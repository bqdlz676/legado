package io.legado.app.ui.book.read.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin
import android.app.Activity
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 阅读统计页（Compose 屏）：关键数字 + 近 7 日柱图 + 近 30 日热力 + 单书榜 + 干支日 / 节气标注。
 *
 * 视觉口径（绢帛 / 暖金体系，组件库既有 token，不另立色值）：
 * - 底：宣纸 [ComponentTokens.bgPage]；格面：绢帛 [ComponentTokens.bgSurface]；
 * - 柱 / 格强度按当日净时长落 [StatsTiers] 五档配色；选中件暖金 [ComponentTokens.brandGold]，
 *   描边走皮肤描金槽 `palette.gold1`；今日格古铜细边 [ComponentTokens.brandCopper]；
 * - 数字走等宽数字族，标题 / 正文走宋体族；单位与说明落云灰小字；空态 / 失败态由兜底面板承接，不留空白槽。
 *
 * 数据口径：[ReadStatsModel.build] 优先读 Room 逐日明细（X112），新表为空 / 不可读时回落事件流
 * 留痕聚合；本层不复制干支表 / 节气表，不造样例数；点柱 / 点格回显当日真实时长、字数与书目数，
 * 来源标注随报告上屏（`report.dataSource`）。
 * 顶部 [StatsCumulativeBlock] 走 Room 阅读记录快照（书卷去重本数 + readTime 全表求和），
 * 与下方逐日图表（事件留痕窗口聚合）口径不同，块内已注明，二者不可直接相减。
 *
 * 手感口径：进场 [rememberSpringEnter] / [springEnter] 面板档弹簧（规格取 [InkMotion.sheetSpring]）；
 * 可点件按压微缩走 [InkMotion.pressSpring] 近临界阻尼；点击区域不挂 Material ripple（indication = null）。
 */
@Composable
fun ReadStatsScreen(modifier: Modifier = Modifier) {
    // 整页装配含 Room 逐日查询、事件流解码、历史回灌写库，挪到 IO 协程；
    // null = 装配尚未完成，首帧出加载态，不阻塞组合树。LaunchedEffect(Unit) 离屏即取消，避免并发重入。
    var report by remember { mutableStateOf<ReadStatsModel.ReadStatsReport?>(null) }
    // 累计快照走 Room 记录库（书卷口径），IO 线程读；null = 尚未取到 / 查询异常，块内两项显「—」。
    var cumulative by remember { mutableStateOf<ReadStatsCumulative.CumulativeOutcome?>(null) }
    LaunchedEffect(Unit) {
        report = withContext(Dispatchers.IO) {
            try {
                ReadStatsModel.build()
            } catch (e: CancellationException) {
                // 离屏取消属正常协程退出，不吞进失败态，直接重抛。
                throw e
            } catch (e: Throwable) {
                // 失败原因上屏用中文短句；异常类名不作面向用户文案，不落假零值。
                ReadStatsModel.failedReport("留痕记录暂时无法读取，请稍后重试")
            }
        }
    }
    LaunchedEffect(Unit) {
        cumulative = withContext(Dispatchers.IO) {
            try {
                ReadStatsCumulative.load()
            } catch (e: CancellationException) {
                // 离屏取消属正常协程退出，不吞进失败态，直接重抛（与上方报告装配同口径）。
                throw e
            } catch (e: Throwable) {
                ReadStatsCumulative.CumulativeOutcome.Failed("累计记录暂时无法读取，请稍后重试")
            }
        }
    }
    // 进场 spring：面板档；alpha 0→1、scale 0.96→1.0、上浮 14dp 由 [SpringEnterState] 派生，不另写补间曲线。
    // 弹簧档位由旧 EasternTokens.panelSpring 收口到 InkMotion.sheetSpring（同 0.72 阻尼 / 320 刚度）。
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.sheetSpring())
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
        ) {
            val current = report
            if (current == null) {
                StatsLoadingState()
            } else {
                StatsHeader(current)
            }
            StatsCumulativeBlock(cumulative)
            if (current != null) {
                StatsKeyNumbers(current)
                when (val status = current.status) {
                    is ReadStatsModel.LoadStatus.Ready -> {
                        StatsWeekChart(current.week)
                        StatsHeatGrid(current.heat)
                    }
                    is ReadStatsModel.LoadStatus.Empty -> StatsEmptyState(onBack = { (context as? Activity)?.finish() })
                    is ReadStatsModel.LoadStatus.Failed -> StatsFailedState(status.reason)
                }
                StatsBookRank(current)
                current.missingReasons.firstOrNull()?.let { reason ->
                    BasicText(
                        text = reason,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 11.sp,
                            color = ComponentTokens.textTertiary,
                        ),
                    )
                }
            }
        }
    }
}

/** 绢帛统计面板：统一圆角 [ComponentTokens.cardRadius]、绢帛底 [ComponentTokens.bgSurface]、内边距 [ComponentTokens.spaceMd]。 */
@Composable
private fun StatsPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(ComponentTokens.spaceMd),
        content = content,
    )
}

/** 页头：标题 + 今日日期 / 干支日 / 节气 + 连续阅读天数。 */
@Composable
private fun StatsHeader(report: ReadStatsModel.ReadStatsReport) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy/M/d") }
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                text = "阅读留痕",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ComponentTokens.textPrimary,
                ),
            )
            Column(horizontalAlignment = Alignment.End) {
                BasicText(
                    text = report.heat.lastOrNull()?.date?.format(dateFormatter).orEmpty(),
                    style = TextStyle(
                        fontFamily = InkFonts.composeNumberFamily,
                        fontSize = 12.sp,
                        color = ComponentTokens.textSecondary,
                    ),
                )
                // 干支 / 节气串按两个派生字段 remember，避免每次重组新建表拼串。
                val ganzhiTerm = remember(report.todayGanzhi, report.todayTerm) {
                    listOfNotNull(report.todayGanzhi, report.todayTerm).joinToString(" · ")
                }
                if (ganzhiTerm.isNotBlank()) {
                    BasicText(
                        text = ganzhiTerm,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 12.sp,
                            color = ComponentTokens.brandGold,
                        ),
                        modifier = Modifier.padding(top = ComponentTokens.spaceXs),
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatChip("连续阅读 ${report.streakDays} 天")
            StatChip("在册 ${report.activeDays} 天")
        }
        BasicText(
            text = "数据来源：${report.dataSource}",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = ComponentTokens.textTertiary,
            ),
            modifier = Modifier.padding(top = ComponentTokens.spaceXs),
        )
    }
}

/** 关键数字三卡：今日 / 本周 / 累计，各出时长与字数。 */
@Composable
private fun StatsKeyNumbers(report: ReadStatsModel.ReadStatsReport) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        StatCard(
            modifier = Modifier.weight(1f),
            label = "今日",
            ms = report.todayMs,
            chars = report.todayChars,
        )
        StatCard(
            modifier = Modifier.weight(1f),
            label = "本周",
            ms = report.weekMs,
            chars = report.weekChars,
        )
        StatCard(
            modifier = Modifier.weight(1f),
            label = "累计",
            ms = report.totalMs,
            chars = report.totalChars,
        )
    }
}

/** 累计快照块（记录口径）：全部书卷去重本数 + 累计时长；数据来自 Room 阅读记录快照，
 *  不经过事件留痕聚合。查询未取到 / 异常时两项显「—」，不落假 0；空库出真实 0。
 *  口径注记：与下方近 7 日 / 30 日逐日图表（事件留痕窗口聚合，仅近 180 天）口径不同，不可直接相减。 */
@Composable
private fun StatsCumulativeBlock(outcome: ReadStatsCumulative.CumulativeOutcome?) {
    val ok = outcome as? ReadStatsCumulative.CumulativeOutcome.Ok
    val failed = outcome as? ReadStatsCumulative.CumulativeOutcome.Failed
    StatsPanel {
        Row(
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CumulativeStat(
                label = "累计在册",
                value = ok?.let { "${it.bookCount} 卷" } ?: "—",
            )
            CumulativeStat(
                label = "累计时长",
                value = ok?.let { StatsTiers.formatDuration(it.totalMs) } ?: "—",
            )
        }
        BasicText(
            text = "累计口径：取阅读记录快照的全部书卷与累计时长；下方近 7 日 / 30 日图表为逐日留痕聚合（仅近 180 天窗口），两者口径不同，不可直接相减。",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = ComponentTokens.textTertiary,
            ),
        )
        when {
            failed != null -> BasicText(
                text = failed.reason,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                    color = ComponentTokens.textSecondary,
                ),
            )
            outcome == null -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                InkLoadingDots()
                BasicText(
                    text = "累计快照读取中",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 11.sp,
                        color = ComponentTokens.textTertiary,
                    ),
                )
            }
        }
    }
}

/** 累计块内单个数值：小标题 muted，数值墨色等宽数字族；失败态由调用方传「—」。 */
@Composable
private fun CumulativeStat(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 11.sp,
                color = ComponentTokens.textSecondary,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = ComponentTokens.textPrimary,
            ),
        )
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, ms: Long, chars: Int) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = ComponentTokens.textSecondary,
            ),
        )
        BasicText(
            text = StatsTiers.formatDuration(ms),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = ComponentTokens.textPrimary,
            ),
        )
        BasicText(
            text = StatsTiers.formatChars(chars),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 12.sp,
                color = ComponentTokens.textSecondary,
            ),
        )
    }
}

/** 近 7 日柱图：每日净时长归一到窗内最大值；点柱回显当日时长与书目数。 */
@Composable
private fun StatsWeekChart(week: List<ReadStatsModel.DayPoint>) {
    var selected by remember { mutableStateOf<ReadStatsModel.DayPoint?>(null) }
    // 窗内最大值按 week 列表 remember，避免每次重组遍历重算。
    val maxMs = remember(week) { week.maxOfOrNull { it.ms } ?: 0L }

    StatsPanel {
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "近 7 日 · 阅读时长",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        color = ComponentTokens.textPrimary,
                    ),
                )
                BasicText(
                    text = "点柱查看当日",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 10.sp,
                        color = ComponentTokens.textTertiary,
                    ),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                week.forEach { point ->
                    val frac = if (maxMs > 0L) point.ms.toFloat() / maxMs.toFloat() else 0f
                    WeekBar(
                        point = point,
                        frac = frac,
                        selected = selected == point,
                        onClick = { selected = if (selected == point) null else point },
                    )
                }
            }
            selected?.let { DayTooltip(it) }
        }
    }
}

/** 单根柱：净时长越高柱体越高、金档越深；零时长落 3dp 绢帛桩，不虚高。按压微缩走 [InkMotion.pressSpring]。 */
@Composable
private fun RowScope.WeekBar(
    point: ReadStatsModel.DayPoint,
    frac: Float,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // 皮肤色板：选中描金槽从 LocalSkin 取，不读旧 EasternTokens，也不在屏内抄裸色值。
    val palette = LocalSkin.current.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "statsWeekBarPress",
    )
    val barHeight = when {
        point.ms > 0L -> (88.dp * frac).coerceAtLeast(10.dp)
        else -> 3.dp
    }
    val barColor = if (selected) ComponentTokens.brandGold else StatsTiers.colorFor(point.ms)
    Column(
        modifier = Modifier.weight(1f).graphicsLayer(scaleX = scale, scaleY = scale),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(barHeight)
                .clip(RoundedCornerShape(6.dp))
                .background(barColor)
                .then(
                    if (selected) {
                        // 选中描边：旧 goldStroke 换皮肤描金 palette.gold1，线宽走 ComponentTokens.borderWidth。
                        Modifier.border(ComponentTokens.borderWidth, Color(palette.gold1), RoundedCornerShape(6.dp))
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
        )
        BasicText(
            text = weekdayLabel(point.date.dayOfWeek.value),
            style = TextStyle(
                fontFamily = InkFonts.composeNumberFamily,
                fontSize = 10.sp,
                color = ComponentTokens.textTertiary,
            ),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** 近 30 日热力：5 行 × 6 列，由旧到新；按当日净时长分档配色，点格回显当日。 */
@Composable
private fun StatsHeatGrid(heat: List<ReadStatsModel.DayPoint>) {
    var selected by remember { mutableStateOf<ReadStatsModel.DayPoint?>(null) }

    StatsPanel {
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "近 30 日 · 留痕热力",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        color = ComponentTokens.textPrimary,
                    ),
                )
                HeatLegend()
            }
            Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
                // 热力分块按 heat 列表 remember，避免每次重组新建分块列表。
                val heatRows = remember(heat) { heat.chunked(6) }
                heatRows.forEach { row ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
                    ) {
                        row.forEach { point ->
                            HeatCell(
                                point = point,
                                selected = selected == point,
                                onClick = { selected = if (selected == point) null else point },
                            )
                        }
                    }
                }
            }
            selected?.let { DayTooltip(it) }
            BasicText(
                text = "绢帛空格 = 当日无留痕",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 10.sp,
                    color = ComponentTokens.textTertiary,
                ),
            )
        }
    }
}

/** 单格：0 档绢帛底，1..4 档金度递增；今日古铜细边。按压微缩走 [InkMotion.pressSpring]。 */
@Composable
private fun HeatCell(
    point: ReadStatsModel.DayPoint,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // 皮肤色板：选中描金槽从 LocalSkin 取，不读旧 EasternTokens，也不在屏内抄裸色值。
    val palette = LocalSkin.current.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "statsHeatCellPress",
    )
    Box(
        modifier = Modifier
            .size(16.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(4.dp))
            .background(StatsTiers.colorFor(point.ms))
            .then(
                when {
                    // 选中描边：旧 goldStroke 换皮肤描金 palette.gold1，线宽走 ComponentTokens.borderWidth。
                    selected -> Modifier.border(ComponentTokens.borderWidth, Color(palette.gold1), RoundedCornerShape(4.dp))
                    point.isToday -> Modifier.border(ComponentTokens.borderWidth, ComponentTokens.brandCopper, RoundedCornerShape(4.dp))
                    else -> Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    )
}

/** 分档图例：绢帛 → 满金五档，少 / 多两端标注。 */
@Composable
private fun HeatLegend() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        BasicText(
            text = "少",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = ComponentTokens.textTertiary,
            ),
        )
        listOf(
            0L,
            StatsTiers.TIER_1_MS,
            StatsTiers.TIER_2_MS,
            StatsTiers.TIER_3_MS,
            StatsTiers.TIER_3_MS + 1L,
        ).forEach { ms ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(StatsTiers.colorFor(ms)),
            )
        }
        BasicText(
            text = "多",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 10.sp,
                color = ComponentTokens.textTertiary,
            ),
        )
    }
}

/** 点选回显条：日期 · 当日净时长 · 书目数；有字数时附字数。 */
@Composable
private fun DayTooltip(point: ReadStatsModel.DayPoint) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("M/d") }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
            BasicText(
                text = "${point.date.format(dateFormatter)} ${weekdayLabel(point.date.dayOfWeek.value)}" +
                    " · ${StatsTiers.formatDuration(point.ms)} · ${point.bookCount} 卷",
                style = TextStyle(
                    fontFamily = InkFonts.composeNumberFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = ComponentTokens.textPrimary,
                ),
            )
            if (point.chars > 0) {
                BasicText(
                    text = StatsTiers.formatChars(point.chars),
                    style = TextStyle(
                        fontFamily = InkFonts.composeNumberFamily,
                        fontSize = 11.sp,
                        color = ComponentTokens.textSecondary,
                    ),
                )
            }
        }
    }
}

/** 装配中兜底：留痕读盘 / 解码未完成前出加载面板，不留空白槽。 */
@Composable
private fun StatsLoadingState() {
    StatsPanel {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            InkLoadingDots()
            BasicText(
                text = "留痕装配中",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                    color = ComponentTokens.textTertiary,
                ),
            )
        }
    }
}

/** 空态：无任何记录；不画假柱 / 假格，只出引导面板，收口为返回书架。 */
@Composable
private fun StatsEmptyState(onBack: () -> Unit) {
    StatsPanel {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            BasicText(
                text = "卷帙未启",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ComponentTokens.textPrimary,
                ),
            )
            BasicText(
                text = "翻开一卷，阅读留痕自此日始",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                    color = ComponentTokens.textTertiary,
                ),
            )
            InkButton(
                text = "返回书架",
                onClick = onBack,
                variant = InkButtonVariant.SECONDARY,
            )
        }
    }
}

/** 失败态：留痕读盘 / 解码异常；原因上屏，图表不以样例数据填充。 */
@Composable
private fun StatsFailedState(reason: String) {
    StatsPanel {
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
            BasicText(
                text = "留痕读取失败",
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ComponentTokens.textAccent,
                ),
            )
            BasicText(
                text = reason,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                    color = ComponentTokens.textSecondary,
                ),
            )
            BasicText(
                text = "图表未以样例数据填充；请稍后回到本页重试",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                    color = ComponentTokens.textTertiary,
                ),
            )
        }
    }
}

/** 单书榜：按字数降序；条长 = 榜内字数归一（core `NumericAggregates.normalizeProgress`）。 */
@Composable
private fun StatsBookRank(report: ReadStatsModel.ReadStatsReport) {
    StatsPanel {
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
            BasicText(
                text = "单书累计",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = ComponentTokens.textPrimary,
                ),
            )
            if (report.books.isEmpty()) {
                BasicText(
                    text = "尚无阅读留痕，翻开一卷即开始记痕",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                        color = ComponentTokens.textTertiary,
                    ),
                    modifier = Modifier.padding(vertical = ComponentTokens.spaceXs),
                )
                // 空榜收口：这里是 Column 的内容 lambda，Kotlin 禁止裸 return（Compose 生成本身也不允许），
                // 用带标签返回只跳出本 lambda 的布局，不影响上层三态与回显。
                return@Column
            }
            report.books.forEachIndexed { index, book ->
                Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
                            BasicText(
                                text = "${index + 1}",
                                style = TextStyle(
                                    fontFamily = InkFonts.composeNumberFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ComponentTokens.brandCopper,
                                ),
                            )
                            Column {
                                BasicText(
                                    text = book.bookName.ifBlank { "未题名书卷" },
                                    style = TextStyle(
                                        fontFamily = InkFonts.composeFamily,
                                        fontSize = 14.sp,
                                        color = ComponentTokens.textPrimary,
                                    ),
                                )
                                if (book.author.isNotBlank()) {
                                    BasicText(
                                        text = book.author,
                                        style = TextStyle(
                                            fontFamily = InkFonts.composeFamily,
                                            fontSize = 11.sp,
                                            color = ComponentTokens.textSecondary,
                                        ),
                                    )
                                }
                            }
                        }
                        BasicText(
                            text = "${StatsTiers.formatChars(book.chars)} · ${StatsTiers.formatDuration(book.ms)}",
                            style = TextStyle(
                                fontFamily = InkFonts.composeNumberFamily,
                                fontSize = 12.sp,
                                color = ComponentTokens.textSecondary,
                            ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(2.dp))
                            .background(ComponentTokens.bgOverlay),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(book.bar01.coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(2.dp))
                                .background(ComponentTokens.brandGold),
                        )
                    }
                }
            }
        }
    }
}

/** 小胶囊：连续天数 / 在册天数标签。 */
@Composable
private fun StatChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = ComponentTokens.textSecondary,
            ),
        )
    }
}

/** 星期序号（1=周一 … 7=周日）→ 单字标签。 */
private fun weekdayLabel(dayOfWeek: Int): String =
    listOf("一", "二", "三", "四", "五", "六", "日").getOrElse(dayOfWeek - 1) { "" }
