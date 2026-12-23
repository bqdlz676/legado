package io.legado.app.ui.main.chrono

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.core.chronicle.calendar.CalendarFacade
import io.legado.app.core.host.moonphase.MoonphaseEvent
import io.legado.app.core.host.moonphase.MoonphaseHost
import io.legado.app.core.host.moonphase.MoonphaseStage
import io.legado.app.help.chrono.Chronology
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NoParticleRuntimeState
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkActionButton
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.InkTextLink
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.astro.SkyDaySnapshot
import io.legado.app.ui.map.astro.putDaySnapshot
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlinx.coroutines.isActive
import java.time.LocalDate
import kotlin.math.abs

/**
 * 落文 · 纪年时间轴页（ui/main/chrono 独占）。
 *
 * 纯展示层：纪年换算走 core [Chronology]，本层只做对照行渲染、左右切年与边界兜底。
 *
 * 视觉口径（R92 对齐 RssSubscribe / SearchContent 同体系）：
 *  - 页面底绢帛纸底 [ComponentTokens.bgPage]；条目 / 按钮面 [ComponentTokens.bgSurface]，
 *    圆角取 [ComponentTokens.buttonRadius] / [ComponentTokens.chipRadius]，不挂 Material elevation；
 *  - 字色三级 [ComponentTokens.textPrimary] / [textSecondary] / [textTertiary]，品牌金
 *    [ComponentTokens.brandGold]；头环细线 / 环心微光取皮肤色板槽位（`strokeHairline` /
 *    `glowWarm`，经 `LocalSkin.current.palette` 读取），整屏仅此一处暖金高光，粒子为暗金余烬不铺满发光；
 *  - 进场 [rememberSpringEnter] / [springEnter] spring 落定；可点件按压走 [InkMotion.pressSpring]
 *    微缩放，泛色走朱砂覆盖档，`indication = null` 不挂 Material ripple。
 *
 * 三态闭环：资料在途居中墨豆；载入失败落空态并可重试；世系缺失由 Timeline 兜底行承接。
 * 年份缺失 / 节气缺失不空白：年代未知回落当日干支，日候字段缺省滤空，快照字段全缺显「日候未载」。
 *
 * 月相槽位：今夜月相取 [CalendarFacade.describe] 当日朔望结论，状态机阶段收口在
 * [MoonphaseHost]；缺日 / 表未装载 / 朔望未覆盖 / 月龄越界各有可读兜底，不空白不崩。
 *
 * @param initialYear 起始公元年；null 取当日公历
 * @param daySnapshot 星象页写出的日级快照；非星象入口落 null，回跳星象时原样回传
 */
@Composable
fun ChronoScreenHost(
    initialYear: Int? = null,
    daySnapshot: SkyDaySnapshot? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val chronoLoadFallback = stringResource(R.string.chrono_load_fallback)
    val today = remember { LocalDate.now() }
    var year by remember { mutableStateOf<Int?>(initialYear ?: today.year) }

    // 三态：ensureLoaded 在途 = 加载；抛错 = 失败可重试；正常落屏。重试仅翻 key 重新载入并回取行表。
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableStateOf(0) }

    LaunchedEffect(retryKey) {
        loading = true
        loadError = null
        runCatching { Chronology.ensureLoaded(context) }
            .onFailure { loadError = it.localizedMessage ?: chronoLoadFallback }
        loading = false
    }

    val rows = remember(year, retryKey) {
        runCatching { Chronology.timelineRows(year ?: today.year) }.getOrDefault(emptyList())
    }

    // 快照 → 日级槽位：字段一一对应，键口径收口在 [SkyDaySnapshot]，本层不另造 extra。
    val dayLink = remember(daySnapshot) {
        daySnapshot?.let { snap ->
            DayLinkSlot(
                dutyMansion = snap.dutyMansion,
                sunMansion = snap.sunMansion,
                moonMansion = snap.moonMansion,
                jieqi = snap.jieqi,
                hourGanzhi = snap.hourGanzhi,
                fromSky = snap.fromSky,
            )
        }
    }
    val state = remember(year, rows, dayLink) { ChronoPresenter.build(year, rows, today, dayLink) }

    // 相邻年份对照节点（G-3）：前后各推一年喂时间轴，走 core 同一换算口；公元前 / 表未覆盖 /
    // 跨纪年回落空行，由节点兜底行承接，不造伪历史数据，越界不崩。
    val baseYear = year ?: today.year
    val prevRows = remember(year, retryKey) {
        runCatching { Chronology.timelineRows(baseYear - 1) }.getOrDefault(emptyList())
    }
    val nextRows = remember(year, retryKey) {
        runCatching { Chronology.timelineRows(baseYear + 1) }.getOrDefault(emptyList())
    }
    val prevState = remember(baseYear, prevRows) { ChronoPresenter.build(baseYear - 1, prevRows, today, null) }
    val nextState = remember(baseYear, nextRows) { ChronoPresenter.build(baseYear + 1, nextRows, today, null) }

    // 今夜月相：锚定当日公历，纯推算不联网；同一天两次渲染同值（兜底口径见 [MoonPhaseCard]）。
    val moonSlot = remember(today) { resolveMoonPhase(today) }

    // 反向跳转：回星象对应日，日级参数随快照原样回传；意图 extra 写入走 [putDaySnapshot] 单点口。
    val onBackToSky: () -> Unit = {
        runCatching {
            val intent = Intent(context, SkyActivity::class.java).apply {
                putDaySnapshot(daySnapshot ?: SkyDaySnapshot(fromSky = false))
            }
            context.startActivity(intent)
        }
    }

    ChronoScreen(
        state = state,
        prevState = prevState,
        nextState = nextState,
        onShiftYear = { delta ->
            year = ChronoPresenter.shiftYear(year, delta, today)
        },
        onBackToSky = onBackToSky,
        loading = loading,
        loadError = loadError,
        onRetry = { retryKey++ },
        moonPhase = moonSlot,
        modifier = modifier,
    )
}

@Composable
fun ChronoScreen(
    state: ChronoViewState,
    prevState: ChronoViewState? = null,
    nextState: ChronoViewState? = null,
    onShiftYear: (Int) -> Unit,
    onBackToSky: () -> Unit = {},
    loading: Boolean = false,
    loadError: String? = null,
    onRetry: () -> Unit = {},
    moonPhase: MoonPhaseSlot? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val field = remember { ChronoParticleField() }
    // 关粒子实时订阅：偏好落盘后已组合的金粒层当场跳过，不待重组合。
    val noParticle by NoParticleRuntimeState.particleDisabledState.collectAsState(initial = AppConfig.noParticle)
    val enter = rememberSpringEnter(visible = true)

    // 年份数字回弹：切年时弹簧回位一次，规格取既有 reveal 档，不手填阻尼刚度。
    val yearPulse = remember { Animatable(1f) }
    LaunchedEffect(state.year) {
        yearPulse.snapTo(0.82f)
        yearPulse.animateTo(1f, InkMotion.revealSpring())
    }

    Box(
        modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
    ) {
        // 金色余烬层（背景层，不遮挡文字）；帧时钟下沉到本层，每帧只重绘粒子子树，不带动页眉/月相/时间线/底栏。
        ParticleFieldLayer(
            field = field,
            noParticle = noParticle,
            density = density,
            modifier = Modifier.fillMaxSize(),
        )

        when {
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InkLoadingDots()
                }
            }

            loadError != null -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = ComponentTokens.spaceLg),
                ) {
                    InkEmptyState(
                        message = loadError,
                        actionLabel = stringResource(R.string.retry),
                        onAction = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            else -> {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = ComponentTokens.spaceLg),
                ) {
                    HeaderBlock(state, yearPulse.value, Modifier.padding(top = ComponentTokens.space2Xl))

                    // 今夜月相卡：纪年语境下就近承接当日朔望；不占星象回跳行的槽位。
                    MoonPhaseCard(
                        slot = moonPhase,
                        modifier = Modifier.padding(top = ComponentTokens.spaceLg),
                    )

                    YearSwitcher(
                        onShift = onShiftYear,
                        modifier = Modifier.padding(top = ComponentTokens.spaceLg),
                    )

                    InkDivider(
                        variant = InkDividerVariant.CLOUD_LINE,
                        modifier = Modifier.padding(top = ComponentTokens.spaceLg),
                    )

                    // 星象回跳槽位：左侧回显当日日级条目，右侧「回星象」带快照参数跳回星象对应日。
                    LinkBackRow(
                        state = state,
                        onBackToSky = onBackToSky,
                        modifier = Modifier.padding(top = ComponentTokens.spaceSm),
                    )

                    Spacer(Modifier.height(ComponentTokens.spaceLg))

                    ChronoTimeline(
                        nodes = remember(prevState, state, nextState) {
                            buildList {
                                prevState?.let { add(ChronoNode(state = it, selected = false)) }
                                add(ChronoNode(state = state, selected = true))
                                nextState?.let { add(ChronoNode(state = it, selected = false)) }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 底栏 + 升起面板：三态下均驻留底部，状态切换不拆底栏。
        ChronoBottomDock(state = state, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * 粒子余烬层：帧时钟与帧进度状态只在本层内读写，避免每帧写值向上驱动整页重组；
 * 循环随协程活跃性退出，离场即停。粒子数量 / 呼吸节奏沿用粒子场既有口径，不改动效参数。
 */
@Composable
private fun ParticleFieldLayer(
    field: ChronoParticleField,
    noParticle: Boolean,
    density: Float,
    modifier: Modifier = Modifier,
) {
    var ms by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtimeNanos()
        while (isActive) {
            withFrameNanos {
                ms = (android.os.SystemClock.elapsedRealtimeNanos() - start) / 1_000_000L
            }
        }
    }

    Canvas(modifier) {
        if (noParticle) return@Canvas
        field.update(ms, size.width, size.height, density)
        for (p in field.ring) {
            drawCircle(
                color = ComponentTokens.brandGold.copy(alpha = p.alpha),
                radius = p.size,
                center = Offset(p.x, p.y),
            )
        }
        for (p in field.flow) {
            drawCircle(
                color = ComponentTokens.brandGold.copy(alpha = p.alpha),
                radius = p.size,
                center = Offset(p.x, p.y),
            )
        }
    }
}

@Composable
private fun HeaderBlock(
    state: ChronoViewState,
    pulse: Float,
    modifier: Modifier,
) {
    // 皮肤色板：描金细线取 strokeHairline，环心微光取 glowWarm；槽位随皮肤切换，不写裸色。
    val palette = LocalSkin.current.palette
    val ringDesc = stringResource(R.string.chrono_header_ring_desc)
    // 环心微光极缓呼吸：低幅度透明度 + 半径起伏，周期走辉光呼吸档；低配不另加粒子。
    val breathTransition = rememberInfiniteTransition(label = "chrono-ring-breath")
    val breath by breathTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(InkMotion.GLOW_BREATH_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "chrono-ring-alpha",
    )
    // 环径自适应：随屏宽收口、随字号档（fontScale）微放，钳制 80dp～120dp 兜底极小屏不裁切；
    // 不写死 120dp（G-16）。
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val fontScale = LocalDensity.current.fontScale
    val ringDp = minOf(120.dp, (screenWidthDp.dp - ComponentTokens.spaceLg * 2))
        .times(fontScale)
        .coerceIn(80.dp, 120.dp)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // 头环：发丝描环 + 三层径向渐变暖辉（外辉 / 中光 / 亮芯），整屏唯一一处暖金高光；
        // 读屏补动作名之外的图形描述。
        Canvas(
            Modifier
                .size(ringDp)
                .semantics { contentDescription = ringDesc },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val short = size.minDimension
            // 外层细描环：发丝金描边，口径沿用旧版。
            drawCircle(
                Color(palette.strokeHairline),
                radius = short * 0.46f,
                style = Stroke(width = 1f),
            )
            // 外层暖辉：径向渐变由暖金低透淡出到透明，半径贴描环内沿，呼吸带整体 alpha。
            val halo = Brush.radialGradient(
                0f to Color(palette.glowWarm).copy(alpha = 0.34f * breath),
                1f to Color.Transparent,
                center = center,
                radius = short * 0.44f,
            )
            drawCircle(brush = halo, radius = short * 0.44f)
            // 中层暖金微光：渐变 gold1 淡出，半径随呼吸起伏。
            val mid = Brush.radialGradient(
                0f to Color(palette.gold1).copy(alpha = 0.22f * breath),
                1f to Color.Transparent,
                center = center,
                radius = short * 0.30f * breath,
            )
            drawCircle(brush = mid, radius = short * 0.30f * breath)
            // 内层亮芯：小半径高亮，三层叠出辉光层次，不发死。
            val core = Brush.radialGradient(
                0f to Color(palette.gold1).copy(alpha = 0.30f * breath),
                1f to Color.Transparent,
                center = center,
                radius = short * 0.16f * breath,
            )
            drawCircle(brush = core, radius = short * 0.16f * breath)
        }
        BasicText(
            text = state.ganzhi,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 34.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.graphicsLayer(scaleX = pulse, scaleY = pulse),
        )
        BasicText(
            text = state.yearLabel,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp),
            modifier = Modifier.padding(top = ComponentTokens.spaceXs),
        )
        BasicText(
            text = state.agoText,
            // 12sp 三级辅助字走可读档：主三级灰褐在纸底对比不达 3.0，浅底小字不沿用。
            style = TextStyle(color = ComponentTokens.textTertiaryReadable, fontSize = 12.sp),
            modifier = Modifier.padding(top = ComponentTokens.spaceXs),
        )
    }
}

@Composable
private fun YearSwitcher(onShift: (Int) -> Unit, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkActionButton(label = stringResource(R.string.chrono_shift_decade_back), onClick = { onShift(-10) })
            InkActionButton(label = stringResource(R.string.chrono_shift_year_back), onClick = { onShift(-1) })
        }
        BasicText(
            text = stringResource(R.string.chrono_peers_title),
            // 12sp 三级辅助字走可读档，口径同头环副行。
            style = TextStyle(color = ComponentTokens.textTertiaryReadable, fontSize = 12.sp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkActionButton(label = stringResource(R.string.chrono_shift_year_next), onClick = { onShift(1) })
            InkActionButton(label = stringResource(R.string.chrono_shift_decade_next), onClick = { onShift(10) })
        }
    }
}

/**
 * 星象回跳行：左侧回显快照带回的日级条目（值日 / 日躔 / 月离 / 节气 / 时干支），
 * 右侧「回星象」按钮把同一快照回传星象页；无快照时只留回跳入口，左侧不出空位文案。
 * 快照在场但字段全缺时显「日候未载」，不拼空段、不留空白格。
 */
@Composable
private fun LinkBackRow(state: ChronoViewState, onBackToSky: () -> Unit, modifier: Modifier) {
    val link = state.dayLink
    val parts = listOfNotNull(
        link?.dutyMansion?.let { stringResource(R.string.chrono_duty, it) },
        link?.sunMansion?.let { stringResource(R.string.chrono_sun_mansion, it) },
        link?.moonMansion?.let { stringResource(R.string.chrono_moon_mansion, it) },
        link?.jieqi,
        link?.hourGanzhi?.let { stringResource(R.string.chrono_hour_ganzhi, it) },
    )
    val leftText = when {
        link == null -> stringResource(R.string.chrono_link_from_sky)
        parts.isEmpty() -> stringResource(R.string.chrono_no_daylink)
        else -> parts.joinToString(" · ")
    }
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = leftText,
                style = TextStyle(
                    // 12sp 三级辅助字走可读档；无快照态也留中性说明，不留无解释空槽。
                    color = ComponentTokens.textTertiaryReadable,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.weight(1f),
            )
            InkTextLink(stringResource(R.string.chrono_back_to_sky), onBackToSky)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────
// 月相槽位（chronicle.calendar 出天文相位，host.moonphase 出四态阶段）
// ─────────────────────────────────────────────────────────────────────

/**
 * 月相槽位只读视图：界面层只做缺件兜底与可读态，不重复推算朔望。
 *
 * @property phaseName 八段月相名；缺件 null
 * @property ageDays 月龄（日）；缺件 null
 * @property brightness 照面比例 0–1；缺件 null
 * @property waxing 是否盈（盈月亮面在右，亏月亮面在左）
 * @property visible 主机可见度判定：新月不可见，其余可见
 * @property stage 四态：Ready / Degraded / Empty / Failed
 * @property reason 缺件中文原因；可读态副行承接
 */
// 为什么 public：ChronoScreen 是公开 Composable，其形参类型必须对 public 可见；private 会触发"exposes private-in-file parameter type"编译错。
public data class MoonPhaseSlot(
    val phaseName: String?,
    val ageDays: Double?,
    val brightness: Double?,
    val waxing: Boolean,
    val visible: Boolean,
    val stage: MoonphaseStage,
    val reason: String?,
)

/** 盈侧八段名（与 core LunarPhaseCalendar.stageNames 前四档同序）；用于判亮面在右。 */
private val WAXING_NAMES = setOf("朔月", "蛾眉月", "上弦月", "盈凸月")

/** 朔望月均值（日）：与 core LunarPhase 兜底档同值；只用于月龄越界裁剪，不做相位推算。 */
private const val LUNATION_DAYS = 29.5306

/**
 * 解析当日月相：先过 host 状态机定阶段，再取 facade 日级朔望结论；任一缺件落可读兜底。
 * 为什么不直读朔望表：表装载 / 脏行口径已收口在 CalendarTables，界面层只走公开门面，不另造适配层。
 */
private fun resolveMoonPhase(date: LocalDate?): MoonPhaseSlot {
    // 兜底①缺日：日期未定落 Empty；不查注册表、不抛空指针。
    if (date == null) {
        return MoonPhaseSlot(null, null, null, false, false, MoonphaseStage.Empty, "日期未定，月相暂缺")
    }
    // 状态机事件索引取公历日序；负索引由主机拒收并落 Empty（越界兜底）。
    val host = MoonphaseHost()
    host.dispatch(MoonphaseEvent.SetDay(date.toEpochDay()))

    // 表未装载按 Failed 可读态承接；注册表查询本身异常也兜住，不冒泡崩屏。
    val facade = runCatching { CalendarFacade.fromRegistry() }.getOrNull()
    if (facade == null) {
        return MoonPhaseSlot(null, null, null, false, false, MoonphaseStage.Failed, "历法表未装载，月相暂缺")
    }
    val profile = runCatching { facade.describe(date) }.getOrNull()
    val phase = profile?.lunarPhase
    if (phase == null || phase.nearestNewMoon == null) {
        // 朔望表未覆盖本日：Failed 可读态；原因回写 facade 在 reasons 留的中文。
        val reason = profile?.reasons?.get("lunarPhase") ?: "朔望表未覆盖本日，月相暂缺"
        return MoonPhaseSlot(null, null, null, false, false, MoonphaseStage.Failed, reason)
    }
    // 兜底③月龄越界：裁到 [0, 朔望月]；跨朔望边界按归一比例判盈亏侧，不归一直接分段会判反。
    val age = phase.ageDays?.coerceIn(0.0, LUNATION_DAYS)
    val brightness = phase.brightness?.coerceIn(0.0, 1.0)
    val waxing = WAXING_NAMES.contains(phase.phaseName)
    return MoonPhaseSlot(
        phaseName = phase.phaseName,
        ageDays = age,
        brightness = brightness,
        waxing = waxing,
        visible = (brightness ?: 0.0) > 0.02,
        stage = host.stage,
        reason = null,
    )
}

/**
 * 今夜月相卡：左自绘月相盘，右相位名 / 月龄 / 照面；四态各有可读兜底，不挂 ripple。
 * 进场动效随外层 springEnter 错峰浮入；本卡纯展示，不另加按压反馈。
 */
@Composable
private fun MoonPhaseCard(slot: MoonPhaseSlot?, modifier: Modifier = Modifier) {
    // 缺槽位兜底：无数据给一条可读占位，不留空白格。
    val safe = slot ?: MoonPhaseSlot(
        phaseName = null,
        ageDays = null,
        brightness = null,
        waxing = false,
        visible = false,
        stage = MoonphaseStage.Empty,
        reason = "月相待载",
    )
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoonDisc(safe)
            Column(Modifier.padding(start = ComponentTokens.spaceMd)) {
                BasicText(
                    text = phaseTitle(safe),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                BasicText(
                    text = phaseSubline(safe),
                    // 12sp 三级辅助字走可读档，口径同头环副行。
                    style = TextStyle(color = ComponentTokens.textTertiaryReadable, fontSize = 12.sp),
                    modifier = Modifier.padding(top = ComponentTokens.spaceXs),
                )
            }
        }
    }
}

/** 月相盘：Compose 自绘，不引第三方图；暗墨底盘 + 暖金亮面，金边 1dp 收口。 */
@Composable
private fun MoonDisc(slot: MoonPhaseSlot) {
    val pending = slot.stage == MoonphaseStage.Empty || slot.stage == MoonphaseStage.Failed
    val palette = LocalSkin.current.palette
    Canvas(Modifier.size(56.dp)) {
        val r = size.minDimension / 2f
        val c = center
        // 暗面整月：墨三级 18% 透明，作未受光底。
        drawCircle(ComponentTokens.textTertiary.copy(alpha = 0.18f), r, c)
        if (!pending) {
            drawMoonLit(
                // 为什么 toFloat：brightness 是 Double?，形参 brightness 为 Float；显式收敛到 Float，保留 0..1 夹取，避免 Double/Float 重载不匹配。
                brightness = (slot.brightness ?: 0.5).toFloat().coerceIn(0f, 1f),
                litOnRight = slot.waxing,
                r = r,
                center = c,
            )
        }
        // 描金细线：整盘收口，缺件态同样保留轮廓。
        drawCircle(Color(palette.strokeHairline), r, c, style = Stroke(width = 1f))
    }
}

/**
 * 亮面裁形：照面比例 k=(1−cos i)/2，终止线半横轴 a=R·|cos i|（cos i=1−2k）。
 * 盈亏侧：盈月亮面在右，亏月亮面在左；新月 / 满月由照面比例自然收束成暗盘 / 金盘。
 */
private fun DrawScope.drawMoonLit(brightness: Float, litOnRight: Boolean, r: Float, center: Offset) {
    val cosT = (1f - 2f * brightness).coerceIn(-1f, 1f)
    val a = r * abs(cosT)
    val limb = Rect(center.x - r, center.y - r, center.x + r, center.y + r)
    val term = Rect(center.x - a, center.y - r, center.x + a, center.y + r)
    val path = Path()
    path.moveTo(center.x, center.y - r)
    // 肢体半圆弧：顶 → 侧 → 底；亏月走左侧半弧。
    path.arcTo(limb, -90f, if (litOnRight) 180f else -180f, forceMoveTo = false)
    // 终止线椭圆弧：底 → 顶；按 cos i 符号取椭圆对侧半弧。
    path.arcTo(term, 90f, if (cosT >= 0f) 180f else -180f, forceMoveTo = false)
    path.close()
    drawPath(path, ComponentTokens.brandGold)
}

/** 相位主标题：缺件态回落阶段文案；Ready / Degraded 出八段月相名。 */
private fun phaseTitle(slot: MoonPhaseSlot): String = when (slot.stage) {
    MoonphaseStage.Empty -> "月相待载"
    MoonphaseStage.Failed -> "月相未载"
    MoonphaseStage.Ready, MoonphaseStage.Degraded -> slot.phaseName ?: "月相"
}

/** 副行：月龄 + 照面比例；缺件态回写原因文案，保证整卡可读不空。 */
private fun phaseSubline(slot: MoonPhaseSlot): String {
    val age = slot.ageDays
    val lit = slot.brightness
    if (age == null || lit == null) return slot.reason ?: ""
    return "月龄 ${String.format("%.1f", age)} 日 · 照面 ${(lit * 100).toInt()}%"
}
