package io.legado.app.contrast.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.data.Book
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens
import io.legado.app.contrast.design.xuanPaper
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 对照版六屏：书架 → 阅读 → 气泡/纪年卡；纪年表；工艺折叠实验；推演沙盘。 */
sealed class Screen {
    data object Shelf : Screen()
    data class Reader(val book: Book) : Screen()
    data object Chronology : Screen()
    data object CraftLab : Screen()
    data object Sim : Screen()
}

private fun Screen.order(): Int = when (this) {
    is Screen.Shelf -> 0
    is Screen.Chronology -> 1
    is Screen.Sim -> 2
    is Screen.CraftLab -> 3
    is Screen.Reader -> 4
}

@Composable
fun ContrastApp() {
    val ctx = LocalContext.current
    val repo = remember { SeedRepository(ctx.applicationContext) }
    var showSplash by remember { mutableStateOf(true) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Tokens.BgPage),
    ) {
        if (showSplash) {
            // 固定 2800ms 启动动画（原文-02）；结束后淡入主壳。
            SplashScreen(onDone = { showSplash = false })
        } else {
            MainShell(repo)
        }
    }
}

@Composable
private fun MainShell(repo: SeedRepository) {
    var screen by remember { mutableStateOf<Screen>(Screen.Shelf) }

    // 宣纸材质铺在整个壳上（暖光 + 纸纤维 + 暗角），各子屏不再各自铺死板纯色底。
    Box(
        Modifier
            .fillMaxSize()
            .xuanPaper(),
    ) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                // 页面切换 350ms（GL-035）：按导航顺序判断方向，轻推 + 淡入淡出。
                val dir = if (targetState.order() >= initialState.order()) 1 else -1
                (fadeIn(tween(Tokens.DUR_PAGE, easing = Tokens.EasePageTurn)) +
                    slideInHorizontally(tween(Tokens.DUR_PAGE, easing = Tokens.EasePageTurn)) { it * dir / 14 }) togetherWith
                    (fadeOut(tween(Tokens.DUR_MASK)) +
                        slideOutHorizontally(tween(Tokens.DUR_PAGE, easing = Tokens.EasePageTurn)) { -it * dir / 18 })
            },
            label = "contrastScreen",
        ) { s ->
            val padBottom = if (s is Screen.Reader) 0.dp else Tokens.NAV_RESERVE.dp
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = padBottom),
            ) {
                when (s) {
                    is Screen.Shelf -> ShelfScreen(
                        repo = repo,
                        onOpen = { screen = Screen.Reader(it) },
                        onChronology = { screen = Screen.Chronology },
                        onCraft = { screen = Screen.CraftLab },
                        onSim = { screen = Screen.Sim },
                    )
                    is Screen.Reader -> ReaderScreen(
                        repo = repo,
                        book = s.book,
                        onBack = { screen = Screen.Shelf },
                        onChronology = { screen = Screen.Chronology },
                    )
                    is Screen.Chronology -> ChronologyScreen(repo, onBack = { screen = Screen.Shelf })
                    is Screen.CraftLab -> CraftLabScreen(onBack = { screen = Screen.Shelf })
                    is Screen.Sim -> SimScreen(onBack = { screen = Screen.Shelf })
                }
            }
        }
        if (screen !is Screen.Reader) {
            CapsuleNav(
                current = screen,
                onSelect = { if (it != screen) screen = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
            )
        }
    }
}

private data class NavTab(val glyph: String, val label: String, val screen: Screen)

/**
 * 底部胶囊导航（微交互契约 §2）：4 Tab「书 / 年 / 图 / 艺」。
 * 选中项背后暖金胶囊，切换时先拉伸（1.22×）再 spring 回稳；图标用单字篆印感方章代替图标库。
 */
@Composable
private fun CapsuleNav(current: Screen, onSelect: (Screen) -> Unit, modifier: Modifier = Modifier) {
    val tabs = remember {
        listOf(
            NavTab("书", "书架", Screen.Shelf),
            NavTab("年", "纪年", Screen.Chronology),
            NavTab("图", "沙盘", Screen.Sim),
            NavTab("艺", "工艺", Screen.CraftLab),
        )
    }
    val sel = tabs.indexOfFirst { it.screen == current }.coerceAtLeast(0)
    val indicator = remember { Animatable(sel.toFloat()) }
    val stretch = remember { Animatable(1f) }
    LaunchedEffect(sel) {
        launch { indicator.animateTo(sel.toFloat(), spring(dampingRatio = 0.62f, stiffness = 420f)) }
        launch {
            stretch.snapTo(1.22f)
            stretch.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 560f))
        }
    }
    val capsule = RoundedCornerShape((Tokens.NAV_HEIGHT / 2f).dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(Tokens.NAV_HEIGHT.dp)
            .clip(capsule)
            .background(
                Brush.verticalGradient(
                    listOf(Tokens.BgSurface.copy(alpha = 0.97f), Tokens.BgPage.copy(alpha = 0.97f)),
                ),
            )
            .border(1.dp, Tokens.BrandGold.copy(alpha = 0.42f), capsule),
    ) {
        val tabW = maxWidth / tabs.size
        Box(
            Modifier
                .offset { IntOffset((indicator.value * tabW.toPx()).roundToInt(), 0) }
                .width(tabW)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(tabW * 0.78f)
                    .height(52.dp)
                    .graphicsLayer {
                        scaleX = stretch.value
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Tokens.BrandGold.copy(alpha = 0.34f),
                                Tokens.ColorGlow,
                                Tokens.BrandGold.copy(alpha = 0.22f),
                            ),
                        ),
                    )
                    .border(1.dp, Tokens.BrandGold.copy(alpha = 0.6f), RoundedCornerShape(26.dp)),
            )
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { i, tab ->
                val on = i == sel
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .inkButton(onClick = { onSelect(tab.screen) }, shape = RoundedCornerShape(28.dp)),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .width(24.dp)
                            .height(24.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (on) Tokens.TextAccent else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        InkText(
                            tab.glyph,
                            color = if (on) Tokens.BgPage else Tokens.BrandCopper,
                            sizeSp = 14f,
                            weight = FontWeight.Bold,
                            lineHeightSp = 18f,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    InkText(
                        tab.label,
                        color = if (on) Tokens.TextPrimary else Tokens.TextTertiary,
                        sizeSp = 10f,
                        lineHeightSp = 12f,
                        weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}