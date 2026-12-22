package io.legado.app.ui.main.bookshelf

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ShelfParams
import io.legado.app.ui.components.authorRowHidden
import io.legado.app.ui.components.bookTitleSp
import io.legado.app.ui.components.flyInScale
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.motion.contract.springSpecFor
import io.legado.app.ui2.shelfpage.state.ShelfSpineTokens
import kotlinx.coroutines.delay

/**
 * 落文 · 竖排书名卡片（切片-10）。
 *
 * - 竖排书名即封面（无封面图），书名右侧一道朱砂竖线，线长 = 阅读进度比例；
 * - 右缘淡墨水印阅读进度；底部细线进度：朱砂 = 已读，云灰 = 未读；作者 / 章节一行小字；
 * - 阴影 = 暖金色微光溢出（0 0 12px rgba(212,165,74,.3)），不用黑灰阴影、不用 Material elevation；
 * - 悬浮（仅指针设备）：阴影换 `shadowHover` 20dp + 抬升 `hoverLift` 2dp，前倾 5°；
 * - 触摸卡片：spring 前倾加深到 8°，微光由暖金转为朱砂；
 * - 点进卡片：spring 朝你飞来放大到满屏，书名字散成字粒，正文从粒子中浮现后回调翻开；
 * - 长按卡片：打开条目动作菜单（置顶 / 导出批注集 / 生成书摘卡 / 换源对比 / 删除）；
 * - 右滑删除：卡片碎成墨滴散开后回调删除；
 * - 入场 scroll reveal，按顺位 stagger 浮入 350ms；[parallax] 由列表滚动驱动微前倾。
 *
 * [seedPressed] / [seedHovered] / [seedOpening] 仅供快照帧播种静态态：首帧直接落进对应可视态，
 * 不接手势；生产路径一律传默认 false。
 */
@Composable
fun ShelfBookCard(
    book: ShelfBookUi,
    index: Int,
    /** 当前书架栅格列数；书名按列数切档（裁定 §二.1），默认 2 列档兜底。 */
    columns: Int = 2,
    parallax: Float,
    parallaxState: ShelfParallaxState,
    scrollTiltX: Float = 0f,
    scrollTiltY: Float = 0f,
    reduceMotion: Boolean = false,
    onOpen: (ShelfBookUi) -> Unit,
    onDelete: (ShelfBookUi) -> Unit,
    /** 长按打开条目动作菜单；与点按进书、右滑删除手势互不抢占。 */
    onActionMenu: (ShelfBookUi) -> Unit,
    modifier: Modifier = Modifier,
    seedPressed: Boolean = false,
    seedHovered: Boolean = false,
    seedOpening: Boolean = false,
    authorHiddenOverride: Boolean? = null,
    /** 当日月相槽位：书封角落小徽记；缺件传 null 不画，封面布局不占位跳动。 */
    moonPhase: ShelfMoonPhase? = null,
) {
    // —— 入场浮入：stagger 逐个浮入 350ms ——
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(book.id, index) {
        delay(index.coerceAtMost(10) * ShelfTokens.STAGGER_MS)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = InkMotion.revealTween(),
        )
    }

    // —— 指针交互源：悬浮（hoverable）与按下（tap 手势）共用同一源，态优先级 按下 > 悬浮 > 常态 ——
    val interactionSource = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(seedPressed) }
    val hovered by interactionSource.collectIsHoveredAsState()
    // 帧播种位：首帧直接落悬浮态；真实 hover 事件到达后以手势态为准。
    val hoverActive = hovered || seedHovered
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed) ShelfTokens.PRESS_ALPHA else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "shelf-card-press",
    )

    // 辉光呼吸：无限慢入慢出，暖金微光在低 / 高之间起伏（动画驱动，不是画死的静态渐变）；
    // reduce-motion 下冻结在高档，不循环。曲线收口 InkMotion.glowBreathTween（1800ms 慢入慢出）。
    val breathTransition = rememberInfiniteTransition(label = "shelf-card-breath")
    val breathFactor by breathTransition.animateFloat(
        initialValue = ShelfTokens.BREATH_ALPHA_LOW,
        targetValue = ShelfTokens.BREATH_ALPHA_HIGH,
        animationSpec = infiniteRepeatable(InkMotion.glowBreathTween(), RepeatMode.Reverse),
        label = "shelf-card-breath-factor",
    )
    val glowFactor = if (reduceMotion) ShelfTokens.BREATH_ALPHA_HIGH else breathFactor

    // 微缩放：悬浮轻抬放大、按下轻压收回，pressSpring 临界阻尼回弹；幅度克制不抖字。
    val pressScale by animateFloatAsState(
        targetValue = when {
            pressed -> ShelfTokens.SCALE_PRESSED
            hoverActive -> ShelfTokens.SCALE_HOVER
            else -> ShelfTokens.SCALE_IDLE
        },
        animationSpec = InkMotion.pressSpring(reduceMotion),
        label = "shelf-card-scale",
    )

    // —— 前倾：spring 带回弹；按下加深 8°，悬浮 5°，松开回正 ——
    val tiltY by animateFloatAsState(
        targetValue = when {
            pressed -> ShelfTokens.TILT_PRESSED_DEG
            hoverActive -> ShelfTokens.TILT_DEG
            else -> 0f
        },
        animationSpec = InkMotion.pressSpring(),
        label = "shelf-card-tilt-y",
    )
    val tiltX by animateFloatAsState(
        targetValue = if (pressed) -2f else parallax * 2f,
        animationSpec = InkMotion.pressSpring(),
        label = "shelf-card-tilt-x",
    )
    // R-V-032 收口：交互缩放只走 [pressScale] 克制档（悬浮 1.02 / 按下 0.97），不做大幅压尺寸；
    // 点进满屏放大仍由 openProgress 驱动，两路倍率在 graphicsLayer 相乘叠加。

    // S-10 滚动速度前倾：归一化倾角 × 最大角度；弹簧参数回 MotionSpec 单源（PANEL 档），
    // reduce-motion 下目标恒 0、弹簧走瞬时档。倾角只作用于 graphicsLayer 渲染层，
    // Compose 命中测试仍按布局矩形，点哪本进哪本不跑偏（不另加位移 / 不改手势区）。
    val scrollMotionSpec = springSpecFor("PANEL", reduceMotion)
    val scrollTiltXDeg by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else scrollTiltX * ShelfTokens.SCROLL_TILT_MAX_DEG,
        animationSpec = spring(
            dampingRatio = scrollMotionSpec.dampingRatio,
            stiffness = scrollMotionSpec.stiffness,
        ),
        label = "shelf-card-scroll-tilt-x",
    )
    val scrollTiltYDeg by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else scrollTiltY * ShelfTokens.SCROLL_TILT_MAX_DEG,
        animationSpec = spring(
            dampingRatio = scrollMotionSpec.dampingRatio,
            stiffness = scrollMotionSpec.stiffness,
        ),
        label = "shelf-card-scroll-tilt-y",
    )

    // —— 点进：飞来满屏 + 书名爆字粒，粒子散尽后正文浮现，收口回调翻开 ——
    var opening by remember { mutableStateOf(seedOpening) }
    val openProgress = remember { Animatable(if (seedOpening) 0.55f else 0f) }
    val titleMotes = remember(book.id) { ShelfParticles.seedTitleMotes(book.title) }
    LaunchedEffect(opening) {
        if (opening) {
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = InkMotion.pageSpring(reduceMotion),
            )
            onOpen(book)
        }
    }
    // 正文浮现进度：后段粒子散尽时淡入，0→1 随 openProgress 后半程抬升。
    val bodyEmergence = ((openProgress.value * 2f - 1f).coerceIn(0f, 1f))

    // —— 删除：碎墨滴飞散，消散后回调删除 ——
    var shattering by remember { mutableStateOf(false) }
    val shatter = remember { Animatable(0f) }
    val droplets = remember(book.id) { ShelfParticles.seedInkDroplets(14) }
    LaunchedEffect(shattering) {
        if (shattering) {
            // D27 删除：碎墨泼洒噪声 + 墨滴散落声，碎墨动画起手同步播。
            InkSoundPool.play(SfxAssetKeys.SFX_DELETE)
            shatter.animateTo(
                targetValue = 1f,
                animationSpec = tween(ShelfTokens.SHATTER_MS.toInt()),
            )
            onDelete(book)
        }
    }

    val density = LocalDensity.current
    val revealDy = with(density) { 26.dp.toPx() }
    // R-V-243：2.0x 高档折叠作者名（纯函数档位，NaN 兜底不隐藏）；override 仅供快照帧播种高档外观。
    val authorHidden = authorHiddenOverride ?: authorRowHidden(density.fontScale)
    // 阴影三档：常态 shadowDefault 12dp 暖金；悬浮 shadowHover 20dp + 抬升 hoverLift 2dp（R-V-031/R-V-1400）；
    // 按下 shadowPressed 8dp 朱砂 30%，范围收窄表达下压贴近纸面。优先级 按下 > 悬浮 > 常态。
    val glowPad = with(density) {
        when {
            pressed -> CardTokens.shadowPressedElevation
            hoverActive -> CardTokens.shadowHoverElevation
            else -> CardTokens.shadowDefaultElevation
        }.toPx()
    }
    val glowColor = when {
        pressed -> CardTokens.shadowPressed
        hoverActive -> CardTokens.shadowHover
        else -> CardTokens.shadowDefault
    }
    // 悬浮抬升：2dp 上移（hoverLift），按下不抬。
    val hoverLiftPx = with(density) {
        if (hoverActive && !pressed) -CardTokens.hoverLift.toPx() else 0f
    }
    val cardShape = RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp)

    // B-11：读屏名称合并书名 / 作者 / 章节进度，角色按钮；子项月相、角标不再单独念副本。
    val cardDesc = listOf(book.title, book.author, book.chapterText)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    Box(
        modifier = modifier
            .aspectRatio(0.66f)
            .padding(ShelfParams.SHADOW_BLUR_DP.toFloat().dp)
            .semantics {
                contentDescription = cardDesc
                role = Role.Button
            },
    ) {
        // 暖金 / 朱砂微光溢出：Canvas 自绘三层叠晕，不用 elevation 阴影
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val inset = glowPad * 0.4f
                    // Q441 视差暖金阴影：倾斜反方向偏移，半径 / 透明度随 |roll| 加深；
                    // 位移与阴影值全页共享一对，卡片只读 getter，不逐卡重算。
                    val pShadowX = parallaxState.shadowOffsetX
                    val pShadowY = parallaxState.shadowOffsetY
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
                        // 呼吸因子同时抬透明度与外扩半径：低伏时收一点、高伏时漾开一点，
                        // 辉光是活的氛围层；常态三档阴影色 / 半径仍按 按下 > 悬浮 > 常态 落档。
                        val breathe = 0.85f + 0.15f * glowFactor
                        val expand = glowPad * (1f + layer * 0.5f) * breathe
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
                            alpha = (0.34f - layer * 0.1f) * glowFactor,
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
                        rotationY = tiltY + scrollTiltYDeg,
                        rotationX = tiltX + scrollTiltXDeg,
                        // R-S-520 点进飞来：倍率随 openProgress 抬到满屏档（flyInScale 纯函数）；
                        // 与交互微缩放 pressScale 相乘，悬浮 / 按下的克制起伏不压满屏飞行动线。
                        scaleX = flyInScale(openProgress.value) * pressScale,
                        scaleY = flyInScale(openProgress.value) * pressScale,
                        alpha = reveal.value * (1f - shatter.value),
                        // Q441 视差 2D 位移：roll→dx、pitch→dy；与入场浮入 / 悬浮抬升叠加，不做 3D 旋转。
                        translationX = parallaxState.translationX,
                        translationY = (1f - reveal.value) * revealDy + parallaxState.translationY + hoverLiftPx,
                        cameraDistance = density.density * 12f,
                    )
                    .hoverable(interactionSource)
                    .pointerInput(book.id) {
                        detectTapGestures(
                            onPress = {
                                pressed = true
                                tryAwaitRelease()
                                pressed = false
                            },
                            onTap = { opening = true },
                            onLongPress = { onActionMenu(book) },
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
                    columns = columns,
                    modifier = Modifier.fillMaxSize(),
                    authorHidden = authorHidden,
                )

                // B-6：新书 / 待装小角标，挂右上角，窄字不压竖排书名主视觉；与月相徽记错位避让。
                if (book.isNew || book.pending) {
                    val badgeLabel = if (book.pending) {
                        stringResource(R.string.shelf_badge_pending)
                    } else {
                        stringResource(R.string.shelf_badge_new)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (book.pending) ShelfTokens.textTertiary
                                else ShelfTokens.brandCopper,
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = badgeLabel,
                            style = TextStyle(
                                color = if (book.pending) ShelfTokens.textPrimary else ShelfTokens.bgPage,
                                fontSize = 10.sp,
                                fontFamily = InkFonts.composeSansFamily,
                            ),
                        )
                    }
                }

                // 书封月相徽记：挂右上角，圆盘 18dp 不带字，不压竖排书名主视觉；缺件由徽记内部自隐。
                ShelfCoverMoonBadge(
                    phase = moonPhase,
                    modifier = Modifier.align(Alignment.TopEnd),
                )

                // 右下角落文金点：6dp 暖金圆点（切片-25:19「右下角落文金点 6dp」）。
                // 直径 / 边角留白 / 金色全部复用书脊金点单源 [ShelfSpineTokens]，与书脊金点同源同形，
                // 本卡不另造 dp / hex；颜色真值仍转发 ComponentPalette.BRAND_GOLD。
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(ShelfSpineTokens.GOLD_DOT_MARGIN_DP.dp)
                        .size(ShelfSpineTokens.GOLD_DOT_DIAMETER_DP.dp)
                        .background(
                            Color(ShelfSpineTokens.goldDotColor),
                            RoundedCornerShape(50),
                        ),
                )

                // 朱砂按下泛色
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ShelfTokens.textAccent.copy(alpha = pressAlpha)),
                )

                // 书名爆开的字粒层 + 掀角折痕阴影（纸感来自阴影与折痕渐变，接既有点进手势，不换 slide）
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
                        // 右上掀角：三角折面 + 折痕斜线，墨色半透随开启进度加深，表达纸面被掀起的厚度。
                        val crease = openProgress.value.coerceIn(0f, 1f)
                        val corner = size.minDimension * 0.22f * crease
                        val foldPath = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width, 0f)
                            lineTo(size.width - corner, 0f)
                            lineTo(size.width, corner)
                            close()
                        }
                        drawPath(
                            path = foldPath,
                            color = ShelfTokens.textPrimary,
                            alpha = 0.12f * crease,
                        )
                        drawLine(
                            color = ShelfTokens.textPrimary,
                            alpha = 0.18f * crease,
                            start = Offset(size.width - corner, 0f),
                            end = Offset(size.width, corner),
                            strokeWidth = 1f,
                        )
                    }
                }

                // 正文浮现层：粒子散尽后正文骨架从粒子中淡入（R-S-520「正文从粒子中浮现」）。
                // 只画章节标题 + 几行正文骨架线；真正文由阅读页进场链接管，本层不抄排版引擎。
                if (bodyEmergence > 0f) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicText(
                            text = book.chapterText,
                            style = TextStyle(
                                color = ShelfTokens.textPrimary.copy(alpha = bodyEmergence),
                                fontSize = 13.sp,
                                fontFamily = ShelfTokens.serifBody,
                            ),
                        )
                        repeat(4) { line ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction = 1f - line * 0.12f)
                                    .height(9.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        ShelfTokens.colorDivider.copy(alpha = 0.34f * bodyEmergence),
                                    ),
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
        }
    }
}

@Composable
private fun ShelfCardContent(
    book: ShelfBookUi,
    columns: Int,
    modifier: Modifier = Modifier,
    authorHidden: Boolean = false,
) {
    Box(modifier = modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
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
                    // 6dp：竖排书名与右侧书名 / 元信息两栏的行内微距，不是卡片之间的块间距（块距 8dp 以上）。
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // 竖排书名（书名即封面，无封面图）
                    // 字号按列数切档：2 列 22sp、3 列 18sp（裁定 §二.1），纯函数 bookTitleSp 单点收口。
                    val titleSp = bookTitleSp(columns)
                    // 字体放大时按可用高度折行：200% 字号下 5 字放不进 72dp 列，硬排会被卡片边缘裁掉末字，
                    // 这里按「预算 ÷ (行高 × fontScale)」收行数并在末位换省略号（N-070，兜底不空白不硬裁）。
                    val titleLineHeightSp = titleSp.toFloat() + 2f
                    val titleLines = ShelfTitleFit.maxVerticalLines(
                        availableHeightDp = ShelfTokens.TITLE_COLUMN_MAX_DP,
                        lineHeightSp = titleLineHeightSp,
                        fontScale = LocalDensity.current.fontScale,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ShelfTitleFit.fitVertical(verticalTitle(book.title), titleLines).forEach { ch ->
                            BasicText(
                                text = ch,
                                style = TextStyle(
                                    color = ShelfTokens.textPrimary,
                                    fontSize = titleSp.toFloat().sp,
                                    fontWeight = ShelfTokens.titleWeight,
                                    fontFamily = ShelfTokens.serifTitle,
                                    textAlign = TextAlign.Center,
                                    lineHeight = titleLineHeightSp.sp,
                                ),
                            )
                        }
                    }
                    // 朱砂进度竖线：线长 = 阅读进度比例；余段留云灰轨道
                    Box(
                        modifier = Modifier
                            .width(ShelfTokens.VLINE_WIDTH_DP.dp)
                            .height(72.dp)
                            .background(ShelfTokens.colorDivider, RoundedCornerShape(50)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(book.progress.coerceIn(0f, 1f))
                                .background(ShelfTokens.textAccent, RoundedCornerShape(50)),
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

            // 作者 / 章节一行小字：11sp 石青（裁定 §二.2；石青 #3A6B66 与墨色书名拉开冷暖层次）。
            // 2.0x 高档隐藏作者名（R-V-243：作者名信息优先级最低），只留章节行。
            BasicText(
                text = if (authorHidden) book.chapterText else "${book.author} · ${book.chapterText}",
                style = TextStyle(
                    color = ShelfTokens.stoneBlue,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(ShelfTokens.BOTTOM_LINE_HEIGHT_DP.dp)
                        .background(ShelfTokens.colorDivider, RoundedCornerShape(50)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(book.progress.coerceIn(0f, 1f))
                            .background(ShelfTokens.textAccent, RoundedCornerShape(50)),
                    )
                }
                BasicText(
                    text = book.percentText,
                    style = TextStyle(
                        // 常规态云灰 11sp（裁定 §二.3）；古铜只留给「在读 / 置顶」强调态，不在此铺暖色。
                        color = ShelfTokens.textTertiary,
                        fontSize = ShelfParams.PROGRESS_FONT_SIZE_SP.toFloat().sp,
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
            // R-V-1401 / R-S-931：宣纸颗粒透明度取 CardTokens.noiseAlpha（0.03），不在组件内另写系数。
            alpha = CardTokens.noiseAlpha,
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

    // 纸毛边：沿四边走种子化齿口点 + 一圈淡墨细线，表达宣纸裁切不齐的外缘；
    // 透明度取 EDGE_DECKLE_ALPHA 档位，不压字面与辉光。
    val edgeRng = SeededRng((seed + 7L) and Long.MAX_VALUE)
    repeat(20) {
        val side = it % 4
        val t = edgeRng.next()
        val inset = edgeRng.next() * 2.6f
        val center = when (side) {
            0 -> Offset(t * size.width, inset)
            1 -> Offset(t * size.width, size.height - inset)
            2 -> Offset(inset, t * size.height)
            else -> Offset(size.width - inset, t * size.height)
        }
        drawCircle(
            color = ShelfTokens.textPrimary,
            radius = 0.7f + edgeRng.next() * 0.6f,
            center = center,
            alpha = ShelfTokens.EDGE_DECKLE_ALPHA,
        )
    }
    drawRoundRect(
        color = ShelfTokens.textPrimary,
        alpha = ShelfTokens.EDGE_DECKLE_ALPHA * 0.6f,
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(ShelfTokens.CARD_RADIUS_DP.dp.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
    )
}
