package io.legado.app.ui.main.chrono

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.chrono.Chronology
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.astro.SkyDaySnapshot
import io.legado.app.ui.map.astro.putDaySnapshot
import java.time.LocalDate

/**
 * 落文 · 纪年时间轴页（ui/main/chrono 独占）。
 *
 * 纯展示层：纪年换算走 core [Chronology]，本层只做对照行渲染、左右切年与边界兜底。
 *
 * 视觉口径（R92 对齐 RssSubscribe / SearchContent 同体系）：
 *  - 页面底绢帛纸底 [ComponentTokens.bgPage]；条目 / 按钮面 [ComponentTokens.bgSurface]，
 *    圆角取 [ComponentTokens.buttonRadius] / [ComponentTokens.chipRadius]，不挂 Material elevation；
 *  - 字色三级 [ComponentTokens.textPrimary] / [textSecondary] / [textTertiary]，品牌金
 *    [ComponentTokens.brandGold]；头环细线 [EasternTokens.goldStroke]、环心微光
 *    [EasternTokens.goldGlow]，整屏仅此一处暖金高光，粒子为暗金余烬不铺满发光；
 *  - 进场 [rememberSpringEnter] / [springEnter] spring 落定；可点件按压走 [InkMotion.pressSpring]
 *    微缩放，泛色走朱砂覆盖档，`indication = null` 不挂 Material ripple。
 *
 * 三态闭环：资料在途居中墨豆；载入失败落空态并可重试；世系缺失由 Timeline 兜底行承接。
 * 年份缺失 / 节气缺失不空白：年代未知回落当日干支，日候字段缺省滤空，快照字段全缺显「日候未载」。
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
            .onFailure { loadError = it.localizedMessage ?: "纪年资料暂未就绪" }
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
        onShiftYear = { delta ->
            year = ChronoPresenter.shiftYear(year, delta, today)
        },
        onBackToSky = onBackToSky,
        loading = loading,
        loadError = loadError,
        onRetry = { retryKey++ },
        modifier = modifier,
    )
}

@Composable
fun ChronoScreen(
    state: ChronoViewState,
    onShiftYear: (Int) -> Unit,
    onBackToSky: () -> Unit = {},
    loading: Boolean = false,
    loadError: String? = null,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val field = remember { ChronoParticleField() }
    val enter = rememberSpringEnter(visible = true)

    // 粒子场帧时钟
    var ms by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = android.os.SystemClock.elapsedRealtimeNanos()
        while (true) {
            withFrameNanos {
                ms = (android.os.SystemClock.elapsedRealtimeNanos() - start) / 1_000_000L
            }
        }
    }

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
        // 金色余烬层（背景层，不遮挡文字）；亮度沿用粒子场自身呼吸 alpha，本层不另造发光。
        Canvas(Modifier.fillMaxSize()) {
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
                        message = loadError ?: "纪年资料暂未就绪",
                        actionLabel = "重试",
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

                    YearSwitcher(
                        onPrev = { onShiftYear(-1) },
                        onNext = { onShiftYear(1) },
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
                        nodes = listOf(ChronoNode(state = state, selected = true)),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 底栏 + 升起面板：三态下均驻留底部，状态切换不拆底栏。
        ChronoBottomDock(state = state, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun HeaderBlock(
    state: ChronoViewState,
    pulse: Float,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // 头环：暖金 1dp 细线 + 环心微光，整屏唯一一处暖金高光。
        Canvas(Modifier.size(120.dp)) {
            drawCircle(
                EasternTokens.goldStroke,
                radius = size.minDimension * 0.46f,
                style = Stroke(width = 1f),
            )
            drawCircle(EasternTokens.goldGlow, radius = size.minDimension * 0.30f)
        }
        BasicText(
            text = state.ganzhi,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 34.sp,
                fontFamily = FontFamily.Serif,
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
            style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
            modifier = Modifier.padding(top = ComponentTokens.spaceXs),
        )
    }
}

@Composable
private fun YearSwitcher(onPrev: () -> Unit, onNext: () -> Unit, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArrowButton("前一年", onPrev)
        BasicText(
            text = "同年诸侯对照",
            style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
        )
        ArrowButton("后一年", onNext)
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
        link?.dutyMansion?.let { "值日 $it" },
        link?.sunMansion?.let { "日躔 $it" },
        link?.moonMansion?.let { "月离 $it" },
        link?.jieqi,
        link?.hourGanzhi?.let { "时干支 $it" },
    )
    val leftText = when {
        link == null -> null
        parts.isEmpty() -> "日候未载"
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
            if (leftText != null) {
                BasicText(
                    text = leftText,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            LinkAction("回星象", onBackToSky)
        }
    }
}

/** 回星象文字入口：按压微缩放走 pressSpring，不挂 ripple。 */
@Composable
private fun LinkAction(label: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "chrono-link-press",
    )
    BasicText(
        text = label,
        style = TextStyle(
            color = ComponentTokens.brandGold,
            fontSize = 13.sp,
            fontFamily = FontFamily.Serif,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(
                start = ComponentTokens.spaceMd,
                top = ComponentTokens.spaceXs,
                bottom = ComponentTokens.spaceXs,
            ),
    )
}

/** 年份前后切换钮：绢帛面 + 朱砂按下泛色，按压微缩放走 pressSpring，不挂 ripple。 */
@Composable
private fun ArrowButton(label: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "chrono-arrow-press",
    )
    Box(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(
                if (pressed) {
                    ComponentTokens.textAccent.copy(
                        alpha = ComponentTokens.accentOverlay(pressed = true, hovered = false),
                    )
                } else {
                    ComponentTokens.bgSurface
                },
            )
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceMd),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}
