package io.legado.app.ui.main.bookshelf

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ShelfParams
import io.legado.app.ui.motion.contract.GlyphFrame
import io.legado.app.ui.motion.contract.GlyphSpec
import io.legado.app.ui.motion.contract.glyphScatterFrames
import io.legado.app.ui.motion.contract.inkDropFrame
import io.legado.app.ui.motion.contract.tiltFrame
import io.legado.app.ui.components.ComponentTokens
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 落文 · 竖排书名卡片（切片-10）。
 *
 * - 竖排书名即封面（无封面图），书名右侧一道朱砂竖线，线长 = 阅读进度比例；
 * - 右缘淡墨水印阅读进度；底部细线进度：朱砂 = 已读，云灰 = 未读；作者 / 章节一行小字；
 * - 阴影 = 暖金色微光溢出（0 0 12px rgba(212,165,74,.3)），不用黑灰阴影、不用 Material elevation；
 * - 触摸卡片：内核驱动 3D 前倾（±15°），微光由暖金转为朱砂；
 * - 点进卡片：卡片朝你飞来放大，书名字散成字粒后回调翻开正文；
 * - 右滑删除：卡片碎成墨滴散开后回调删除；
 * - 入场 scroll reveal，按顺位 stagger 浮入 350ms；[parallax] 由列表滚动驱动微前倾。
 *
 * 动效三闸（均可关）：[tiltEnabled] 前倾层、[scatterEnabled] 入场散字、[inkDropEnabled] 点击墨滴；
 * [reduceMotion] 为 true 时三块内核一律返回恒等帧，卡片全程静止归位。
 */
@Composable
fun ShelfBookCard(
    book: ShelfBookUi,
    index: Int,
    parallax: Float,
    parallaxState: ShelfParallaxState,
    onOpen: (ShelfBookUi) -> Unit,
    onDelete: (ShelfBookUi) -> Unit,
    modifier: Modifier = Modifier,
    tiltEnabled: Boolean = true,
    scatterEnabled: Boolean = true,
    inkDropEnabled: Boolean = true,
    reduceMotion: Boolean = false,
) {
    // —— 入场浮入：stagger 逐个浮入 350ms ——
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(book.id, index) {
        delay(index.coerceAtMost(10) * ShelfTokens.STAGGER_MS)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = ShelfTokens.CARD_REVEAL_MS.toInt(),
                easing = ShelfTokens.cardReveal,
            ),
        )
    }

    // —— 按下墨触：朱砂 0→8%，120ms 回落（不用 Material ripple）——
    var pressed by remember { mutableStateOf(false) }
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed) ShelfTokens.PRESS_ALPHA else 0f,
        animationSpec = tween(ShelfTokens.MICRO_MS.toInt()),
        label = "shelf-card-press",
    )

    // —— 前倾：spring 带回弹；按下前倾 5°，松开回正 ——
    val tiltY by animateFloatAsState(
        targetValue = if (pressed) ShelfParams.CARD_TILT_DEGREES.toFloat() else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "shelf-card-tilt-y",
    )
    val tiltX by animateFloatAsState(
        targetValue = if (pressed) -2f else parallax * 2f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "shelf-card-tilt-x",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "shelf-card-scale",
    )

    // —— 点进：飞来放大 + 书名爆字粒，收口后回调翻开 ——
    var opening by remember { mutableStateOf(false) }
    val openProgress = remember { Animatable(0f) }
    val titleMotes = remember(book.id) { ShelfParticles.seedTitleMotes(book.title) }
    LaunchedEffect(opening) {
        if (opening) {
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(ShelfTokens.PAGE_MS.toInt(), easing = ShelfTokens.cardReveal),
            )
            onOpen(book)
        }
    }

    // —— 删除：碎墨滴飞散，消散后回调删除 ——
    var shattering by remember { mutableStateOf(false) }
    val shatter = remember { Animatable(0f) }
    val droplets = remember(book.id) { ShelfParticles.seedInkDroplets(14) }
    LaunchedEffect(shattering) {
        if (shattering) {
            shatter.animateTo(
                targetValue = 1f,
                animationSpec = tween(ShelfTokens.SHATTER_MS.toInt()),
            )
            onDelete(book)
        }
    }

    // —— 前倾层：手指拖拽位移喂内核，归一化 → 倾角 / 透视缩放 / 阴影偏移 ——
    var cardSize by remember { mutableStateOf(Size.Zero) }
    var tiltOffset by remember { mutableStateOf(Offset.Zero) }
    val tilt = tiltFrame(
        offsetX = tiltOffset.x,
        offsetY = tiltOffset.y,
        viewWidthPx = cardSize.width,
        viewHeightPx = cardSize.height,
        reduceMotion = !ShelfUnionPolicy.motionEnabled(reduceMotion, tiltEnabled),
    )

    // —— 入场散字：书名逐字初速度 / 重力 / 收敛时刻，收敛后恒等归位 ——
    val glyphSpecs = remember(book.title) { seedTitleGlyphs(book.title) }
    val glyphFrames = glyphScatterFrames(
        specs = glyphSpecs,
        tMs = (reveal.value * ShelfTokens.CARD_REVEAL_MS).toLong(),
        reduceMotion = !ShelfUnionPolicy.motionEnabled(reduceMotion, scatterEnabled),
    )

    // —— 点击墨滴：落点扩散半径走内核 ease-out 曲线，120ms 衰减 ——
    var inkDropCenter by remember { mutableStateOf(Offset.Zero) }
    var inkDropping by remember { mutableStateOf(false) }
    val inkDropProgress = remember { Animatable(0f) }
    LaunchedEffect(inkDropping) {
        if (inkDropping) {
            inkDropProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(ShelfTokens.MICRO_MS.toInt()),
            )
        }
    }

    val density = LocalDensity.current
    val revealDy = with(density) { 26.dp.toPx() }
    val glowPad = with(density) { ShelfParams.SHADOW_BLUR_DP.toFloat().dp.toPx() }
    // 按下微光由暖金转为朱砂（切片-10：阴影从暖金变为朱砂）
    val glowColor = if (pressed) ShelfTokens.textAccent else ShelfTokens.colorGlow
    val cardShape = RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp)

    Box(
        modifier = modifier
            .aspectRatio(0.66f)
            .padding(ShelfParams.SHADOW_BLUR_DP.toFloat().dp)
            .onSizeChanged { cardSize = it }
            // 前倾层手势：拖拽累计位移喂内核；松手 / 取消回中，不残留倾角。
            .pointerInput(book.id) {
                detectDragGestures(
                    onDragStart = { tiltOffset = Offset.Zero },
                    onDragChange = { _, delta ->
                        tiltOffset = Offset(tiltOffset.x + delta.x, tiltOffset.y + delta.y)
                    },
                    onDragEnd = { tiltOffset = Offset.Zero },
                    onDragCancel = { tiltOffset = Offset.Zero },
                )
            },
    ) {
        // 前倾包裹层：内核倾角 / 透视缩放作用于整卡；既有视差 / 按压弹簧留在内层。
        Box(
            modifier = Modifier.graphicsLayer(
                rotationX = tilt.rotationX,
                rotationY = tilt.rotationY,
                scaleX = tilt.perspectiveScale,
                scaleY = tilt.perspectiveScale,
            ),
        ) {
        // 暖金 / 朱砂微光溢出：Canvas 自绘三层叠晕，不用 elevation 阴影
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val inset = glowPad * 0.4f
                    // Q441 视差暖金阴影：倾斜反方向偏移，半径 / 透明度随 |roll| 加深；
                    // 位移与阴影值全页共享一对，卡片只读 getter，不逐卡重算。
                    val pShadowX = parallaxState.shadowOffsetX + tilt.shadowOffsetX
                    val pShadowY = parallaxState.shadowOffsetY + tilt.shadowOffsetY
                    val pRadius = parallaxState.shadowRadiusPx
                    drawRoundRect(
                        color = parallaxState.shadowColor,
                        topLeft = Offset(-pRadius + pShadowX, -pRadius + pShadowY),
                        size = androidx.compose.ui.geometry.Size(
                            size.width + pRadius * 2f,
                            size.height + pRadius * 2f,
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                            ShelfTokens.CARD_RADIUS_DP.dp.toPx() + pRadius * 0.4f,
                        ),
                    )
                    repeat(3) { layer ->
                        val expand = glowPad * (1f + layer * 0.5f)
                        drawRoundRect(
                            color = glowColor,
                            topLeft = Offset(-expand, -expand + ShelfTokens.GLOW_OVERFLOW_DP.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(
                                size.width + expand * 2f,
                                size.height + expand * 2f,
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                ShelfTokens.CARD_RADIUS_DP.dp.toPx() + inset,
                            ),
                            alpha = 0.34f - layer * 0.1f,
                        )
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .background(ShelfTokens.bgSurface)
                    .drawPaperGrain(book.id.hashCode())
                    .graphicsLayer(
                        rotationY = tiltY,
                        rotationX = tiltX,
                        scaleX = scale * (1f + openProgress.value * 0.15f),
                        scaleY = scale * (1f + openProgress.value * 0.15f),
                        alpha = reveal.value * (1f - shatter.value),
                        // Q441 视差 2D 位移：roll→dx、pitch→dy；与入场浮入位移叠加，不做 3D 旋转。
                        translationX = parallaxState.translationX,
                        translationY = (1f - reveal.value) * revealDy + parallaxState.translationY,
                        cameraDistance = density.density * 12f,
                    )
                    .pointerInput(book.id) {
                        detectTapGestures(
                            onPress = {
                                pressed = true
                                tryAwaitRelease()
                                pressed = false
                            },
                            onTap = {
                                // 点击墨滴反馈：落点记为圆心，扩散半径走内核曲线；闸关 / reduceMotion 不留墨滴。
                                if (ShelfUnionPolicy.motionEnabled(reduceMotion, inkDropEnabled)) {
                                    inkDropCenter = it
                                    inkDropping = true
                                }
                                opening = true
                            },
                            onLongPress = { shattering = true },
                        )
                    }
                    .pointerInput(book.id) {
                        var dragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragX = 0f },
                            onHorizontalDrag = { _, delta -> dragX += delta },
                            onDragEnd = {
                                // 右滑删除：超过阈值即碎墨，否则回位
                                if (dragX > 120.dp.toPx()) shattering = true else dragX = 0f
                            },
                            onDragCancel = { dragX = 0f },
                        )
                    },
            ) {
                ShelfCardContent(
                    book = book,
                    glyphFrames = glyphFrames,
                    cardSize = cardSize,
                    modifier = Modifier.fillMaxSize(),
                )

                // 朱砂按下泛色
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ShelfTokens.textAccent.copy(alpha = pressAlpha)),
                )

                // 书名爆开的字粒层
                if (opening) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        titleMotes.forEach { mote ->
                            val pos = ShelfParticles.titleMoteAt(
                                mote, openProgress.value, size.width, size.height,
                            )
                            drawCircle(
                                color = ShelfTokens.textPrimary,
                                radius = mote.size * 3f * (1f - openProgress.value * 0.5f),
                                center = Offset(pos.x, pos.y),
                                alpha = (1f - openProgress.value).coerceIn(0f, 1f),
                            )
                        }
                    }
                }

                // 碎墨滴层
                if (shattering) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        droplets.forEach { droplet ->
                            val pos = ShelfParticles.dropletAt(
                                droplet, shatter.value, size.width, size.height,
                            )
                            val radius = droplet.radius * (1f - shatter.value * 0.6f)
                            drawCircle(
                                color = if (droplet.ink) ShelfTokens.textPrimary else ShelfTokens.textAccent,
                                radius = radius,
                                center = Offset(pos.x, pos.y),
                                alpha = (1f - shatter.value).coerceIn(0f, 1f),
                            )
                        }
                    }
                }
            }

            // 点击墨滴层：落点 ease-out 扩散，120ms 衰减到全透明
            if (inkDropping) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val ink = inkDropFrame(
                        progress = inkDropProgress.value,
                        maxRadiusPx = size.minDimension * 0.5f,
                        reduceMotion = reduceMotion,
                    )
                    drawCircle(
                        color = ShelfTokens.textPrimary,
                        radius = ink.radius,
                        center = inkDropCenter,
                        alpha = ink.alpha,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun ShelfCardContent(
    book: ShelfBookUi,
    glyphFrames: List<GlyphFrame>,
    cardSize: Size,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.padding(horizontal = 10.dp, vertical = ComponentTokens.spaceLg)) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 书名区：竖排书名 + 书名右侧朱砂进度竖线；右缘淡墨水印百分比
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // 竖排书名（书名即封面，无封面图）：单一渲染路径，逐字按帧偏移 / 透明度归位；
                    // 帧缺失处取恒等帧（offset 0 / alpha 1），与 198 原件 getOrElse 语义逐字一致，
                    // 不再保留"无帧就走另一条竖排分支"的第二路径（两条路径迟早漂移）。
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        verticalTitle(book.title).forEachIndexed { index, ch ->
                            val frame = ShelfUnionPolicy.titleFrame(index, glyphFrames)
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (frame.x * cardSize.width).roundToInt(),
                                            (frame.y * cardSize.height).roundToInt(),
                                        )
                                    }
                                    .alpha(frame.alpha),
                            ) {
                                BasicText(
                                    text = ch,
                                    style = TextStyle(
                                        color = ShelfTokens.textPrimary,
                                        fontSize = ShelfParams.TITLE_FONT_SIZE_SP.toFloat().sp,
                                        fontWeight = ShelfTokens.titleWeight,
                                        fontFamily = ShelfTokens.serifTitle,
                                        textAlign = TextAlign.Center,
                                        lineHeight = (ShelfParams.TITLE_FONT_SIZE_SP.toFloat() + 2f).sp,
                                    ),
                                )
                            }
                        }
                    }
                    // 朱砂进度竖线：线长 = 阅读进度比例；余段留云灰轨道
                    Box(
                        modifier = Modifier
                            .width(ShelfTokens.VLINE_WIDTH_DP.dp)
                            .height(72.dp)
                            .background(ShelfTokens.colorDivider, RoundedCornerShape(ComponentTokens.pillRadius)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(book.progress.coerceIn(0f, 1f))
                                .background(ShelfTokens.textAccent, RoundedCornerShape(ComponentTokens.pillRadius)),
                        )
                    }
                }

                // 右缘淡墨水印：大号淡墨百分比，压在书名之后
                BasicText(
                    text = book.percentText,
                    style = TextStyle(
                        color = ShelfTokens.textPrimary.copy(alpha = 0.06f),
                        fontSize = 28.sp,
                        fontWeight = ShelfTokens.titleWeight,
                        fontFamily = ShelfTokens.serifTitle,
                    ),
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }

            // 作者 / 章节一行小字（云灰 11sp，锚点 S-10：TEXT_TERTIARY #9B9687）
            BasicText(
                text = "${book.author} · ${book.chapterText}",
                style = TextStyle(
                    color = ShelfTokens.textTertiary,
                    fontSize = ShelfParams.AUTHOR_FONT_SIZE_SP.toFloat().sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )

            // 云灰 1px 线
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ShelfTokens.DIVIDER_HEIGHT_DP.dp)
                    .background(ShelfTokens.colorDivider),
            )

            // 底部细线进度：朱砂 = 已读，云灰 = 未读；右端百分比小字
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(ShelfTokens.BOTTOM_LINE_HEIGHT_DP.dp)
                        .background(ShelfTokens.colorDivider, RoundedCornerShape(ComponentTokens.pillRadius)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(book.progress.coerceIn(0f, 1f))
                            .background(ShelfTokens.textAccent, RoundedCornerShape(ComponentTokens.pillRadius)),
                    )
                }
                BasicText(
                    text = book.percentText,
                    style = TextStyle(
                        color = ShelfTokens.textTertiary,
                        fontSize = ShelfTokens.CHAPTER_SP.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                )
            }
        }
    }
}

/** 宣纸颗粒：种子化细点 + 一枚淡金底纹环，重组不漂移。 */
private fun Modifier.drawPaperGrain(seed: Int): Modifier = this.drawBehind {
    val rng = SeededRng(seed.toLong())
    repeat(36) {
        val x = rng.next() * size.width
        val y = rng.next() * size.height
        val radius = 0.5f + rng.next() * 0.8f
        drawCircle(
            color = ShelfTokens.textPrimary,
            radius = radius,
            center = Offset(x, y),
            alpha = 0.035f,
        )
    }
    // 淡金底纹环（无封面时的印章式兜底）
    drawCircle(
        color = ShelfTokens.brandGold,
        radius = size.minDimension * 0.30f,
        center = Offset(size.width / 2f, size.height * 0.42f),
        alpha = 0.10f,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f),
    )
}

/**
 * 书名散字初值种子：逐字方向 / 距离由固定种子 RNG 决定，重组 / 旋转屏幕不漂移。
 * 初速度 = 方向 × 距离 / 收敛秒；重力 = -2×距离 / 收敛秒²，弹道在收敛时刻回到家位；
 * 收敛时刻取卡片浮入时长 [ShelfTokens.CARD_REVEAL_MS]。
 */
private fun seedTitleGlyphs(title: String): List<GlyphSpec> {
    val chars = verticalTitle(title)
    if (chars.isEmpty()) return emptyList()
    val rng = SeededRng(4242L + chars.size)
    val convergeSec = ShelfTokens.CARD_REVEAL_MS / 1000f
    return chars.map {
        val angle = rng.next() * 2f * PI.toFloat()
        val dirX = cos(angle.toDouble()).toFloat()
        val dirY = sin(angle.toDouble()).toFloat() - 0.2f
        val dist = 0.15f + rng.next() * 0.30f
        val vx = dirX * dist / convergeSec
        val vy = dirY * dist / convergeSec
        val gravity = -2f * dist / (convergeSec * convergeSec)
        GlyphSpec(
            vx = vx,
            vy = vy,
            gravity = gravity,
            convergeMs = ShelfTokens.CARD_REVEAL_MS,
        )
    }
}
