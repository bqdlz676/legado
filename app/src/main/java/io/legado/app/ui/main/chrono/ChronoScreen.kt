package io.legado.app.ui.main.chrono

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import io.legado.app.help.chrono.Chronology
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.astro.SkyDaySnapshot
import io.legado.app.ui.map.astro.putDaySnapshot
import java.time.LocalDate

/**
 * 落文 · 纪年时间轴页（ui/main/chrono 独占）。
 *
 * 纯展示层：纪年换算走 core [Chronology]，本层只做对照行渲染、左右切年与边界兜底。
 * 四层口径：
 *  - 材质：gradient mesh 暗底暖光渐变；
 *  - 动效：scroll snap 年份吸附切换、spring 年份数字金粉粒子重组；
 *  - 空间：particle field 金色粒子环 + 流动粒子数字；
 *  - 组件：Timeline（政权行 + 年份节点 + 左右箭头）+ 毛玻璃底栏。
 *
 * 空数据 / 年份缺失不空白：保留干支与当日时辰，展示「世系未载」兜底行。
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

    LaunchedEffect(Unit) {
        runCatching { Chronology.ensureLoaded(context) }
    }

    val rows = remember(year) {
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
        modifier = modifier,
    )
}

@Composable
fun ChronoScreen(
    state: ChronoViewState,
    onShiftYear: (Int) -> Unit,
    onBackToSky: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val field = remember { ChronoParticleField() }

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

    // 年份数字金粉重组：切年时 spring 回弹一次
    val yearPulse = remember { Animatable(1f) }
    LaunchedEffect(state.year) {
        yearPulse.snapTo(0.82f)
        yearPulse.animateTo(
            1f,
            spring(dampingRatio = ChronoTokens.SPRING_DAMPING, stiffness = ChronoTokens.SPRING_STIFFNESS),
        )
    }

    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(ChronoTokens.bgWarm, ChronoTokens.bgDeep),
                    center = Offset(0.2f, 0.1f),
                    radius = 900f,
                ),
            ),
    ) {
        // 金色粒子环 + 流动粒子数字（背景层，不遮挡文字）
        Canvas(Modifier.fillMaxSize()) {
            field.update(ms, size.width, size.height, density)
            for (p in field.ring) {
                drawCircle(
                    color = ChronoTokens.brandGold.copy(alpha = p.alpha),
                    radius = p.size,
                    center = Offset(p.x, p.y),
                )
            }
            for (p in field.flow) {
                drawCircle(
                    color = ChronoTokens.brandGold.copy(alpha = p.alpha),
                    radius = p.size,
                    center = Offset(p.x, p.y),
                )
            }
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
            HeaderBlock(state, yearPulse.value, Modifier.padding(top = 48.dp))

            YearSwitcher(
                onPrev = { onShiftYear(-1) },
                onNext = { onShiftYear(1) },
                modifier = Modifier.padding(top = 18.dp),
            )

            // 星象回跳槽位：左侧回显当日日级条目，右侧「回星象」带快照参数跳回星象对应日。
            LinkBackRow(state = state, onBackToSky = onBackToSky, modifier = Modifier.padding(top = 12.dp))

            Spacer(Modifier.height(20.dp))

            ChronoTimeline(
                nodes = listOf(ChronoNode(state = state, selected = true)),
                modifier = Modifier.weight(1f),
            )
        }

        // 底部毛玻璃底栏 + 升起面板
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
        Canvas(Modifier.size(120.dp)) {
            val ring = ChronoTokens.brandGold.copy(alpha = 0.35f)
            drawCircle(ring, radius = size.minDimension * 0.46f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
            drawCircle(ChronoTokens.colorGlow, radius = size.minDimension * 0.30f)
        }
        BasicText(
            text = state.ganzhi,
            style = TextStyle(
                color = ChronoTokens.textPrimary,
                fontSize = 34.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.graphicsLayer(scaleX = pulse, scaleY = pulse),
        )
        BasicText(
            text = state.yearLabel,
            style = TextStyle(color = ChronoTokens.textSecondary, fontSize = 14.sp),
            modifier = Modifier.padding(top = 6.dp),
        )
        BasicText(
            text = state.agoText,
            style = TextStyle(color = ChronoTokens.textTertiary, fontSize = 12.sp),
            modifier = Modifier.padding(top = 4.dp),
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
            style = TextStyle(color = ChronoTokens.textTertiary, fontSize = 12.sp),
        )
        ArrowButton("后一年", onNext)
    }
}

/**
 * 星象回跳行：左侧回显快照带回的日级条目（值日 / 日躔 / 月离 / 节气 / 时干支），
 * 右侧「回星象」按钮把同一快照回传星象页；无快照时只留回跳入口，左侧不出空位文案。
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
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = parts.joinToString(" · "),
            style = TextStyle(color = ChronoTokens.textTertiary, fontSize = 12.sp, fontFamily = FontFamily.Serif),
            modifier = Modifier.weight(1f),
        )
        BasicText(
            text = "回星象",
            style = TextStyle(color = ChronoTokens.brandGold, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            modifier = Modifier
                .padding(start = 12.dp)
                .pointerInput("back-sky") { detectTapGestures { onBackToSky() } },
        )
    }
}

@Composable
private fun ArrowButton(label: String, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (pressed) ChronoTokens.textAccent.copy(alpha = ChronoTokens.PRESS_ALPHA)
                else ChronoTokens.bgSurface,
            )
            .pointerInput(label) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                        onClick()
                    },
                )
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = ChronoTokens.textSecondary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
        )
    }
}
