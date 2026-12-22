package io.legado.app.ui.main

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NoParticleRuntimeState
import io.legado.app.help.person.graph.EnmityStyle
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.card.PersonPopCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * D14 人物关系力导向图 · Compose Canvas 自绘画布（路线 §一/§三）。
 *
 * - 不引第三方图库：斥力 / 弹簧 / 向心 + Verlet 阻尼在 [ForcePhysics]，纯 Kotlin 可测；
 * - 布局计算在主线程外协程（[Dispatchers.Default]），收敛位置回主线程重绘（路线 §三.5）；
 * - 交互三条（路线 §三.3）：① 点节点 → 成新中心、旧节点收回、新展开一层；
 *   ② 双击节点 → 弹既有 [PersonPopCard] 人物气泡；③ 超 60 人按共现权重截断，角标说明；
 * - 视觉只取 [InkTokens] 既有 12 色 token，不造新色。
 *
 * 本组件只吃展示模型 [RelationView]；图谱抽取 / 缓存 / 档案富化在宿主 [RelationActivity]。
 *
 * @param onSwitchCenter 单击节点：宿主据此重切一层并把新节点立为中心。
 * @param onOpenPerson 气泡内「进人物详情」：宿主沿用既有 PersonDetailActivity 口径跳转。
 */
@Composable
fun RelationGraphCanvas(
    view: RelationView,
    modifier: Modifier = Modifier,
    onSwitchCenter: (ForceNode) -> Unit,
    onOpenPerson: (ForceNode) -> Unit,
) {
    // 收敛后的节点位置（逻辑坐标系，DEFAULT_LAYOUT_WIDTH × DEFAULT_LAYOUT_HEIGHT）；key 为节点 id。
    var positions by remember(view.centerId) { mutableStateOf<Map<String, Offset>>(emptyMap()) }
    // 双击弹出的人物气泡节点；null = 收起。
    var popNode by remember { mutableStateOf<ForceNode?>(null) }
    // 文字画笔跨帧复用；必须在 Composable 作用域持有，不能进 Canvas 绘制 lambda。
    val textPaint = rememberTextPaint()
    // 非 DrawScope 的命中检测辅助函数没有 Density 接收者，由 Composable 作用域取当前密度传入。
    val density = LocalDensity.current
    // 关粒子实时订阅：偏好落盘后已组合的尘粒层当场跳过，不待重组合（同 ChronoScreen 口径）。
    val noParticle by NoParticleRuntimeState.particleDisabledState.collectAsState(initial = AppConfig.noParticle)

    // 布局计算：协程内做初始落环 + 力导向收敛，结果回主线程驱动绘制（路线 §三.5）。
    LaunchedEffect(view.centerId, view.nodes.size) {
        if (view.nodes.isEmpty()) return@LaunchedEffect
        val settled = withContext(Dispatchers.Default) {
            val fresh = view.initialLayout(DEFAULT_LAYOUT_WIDTH, DEFAULT_LAYOUT_HEIGHT)
            ForcePhysics.settle(fresh.nodes, fresh.links, DEFAULT_LAYOUT_WIDTH, DEFAULT_LAYOUT_HEIGHT)
            fresh.nodes.associate { it.id to Offset(it.x, it.y) }
        }
        positions = settled
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(view.centerId) {
                    detectTapGestures(
                        onTap = { offset ->
                            hitNode(offset, view, positions, size.width.toFloat(), size.height.toFloat(), density)?.let {
                                popNode = null
                                onSwitchCenter(it)
                            }
                        },
                        onDoubleTap = { offset ->
                            hitNode(offset, view, positions, size.width.toFloat(), size.height.toFloat(), density)
                                ?.let { popNode = it }
                        },
                    )
                },
        ) {
            // 纸白底色（token: BG_PAGE）。
            drawRect(InkTokens.BG_PAGE)

            // 极淡宣纸噪点：28 颗确定性散点，低 alpha，不抢正文视线；关粒子偏好下跳过尘粒层。
            if (!noParticle) {
                drawDust(width = size.width, height = size.height)
            }

            val sx = size.width / DEFAULT_LAYOUT_WIDTH
            val sy = size.height / DEFAULT_LAYOUT_HEIGHT

            // 边：颜色 / 线型 / 线宽取 EnmityStyle 契约——敌对朱砂虚线，其余铜色实线；粗细随共现权重。
            view.links.forEach { link ->
                val a = positions[link.source] ?: return@forEach
                val b = positions[link.target] ?: return@forEach
                val start = Offset(a.x * sx, a.y * sy)
                val end = Offset(b.x * sx, b.y * sy)
                val edgeColor = Color(EnmityStyle.colorFor(link.label))
                val edgeWidth = EnmityStyle.strokeWidth(link.weight).dp.toPx()
                val dash = EnmityStyle.dashFor(link.label)
                if (dash == null) {
                    drawLine(
                        color = edgeColor,
                        start = start,
                        end = end,
                        strokeWidth = edgeWidth,
                        alpha = 0.5f,
                    )
                } else {
                    val edgePath = Path().apply {
                        moveTo(start.x, start.y)
                        lineTo(end.x, end.y)
                    }
                    drawPath(
                        path = edgePath,
                        color = edgeColor,
                        style = Stroke(
                            width = edgeWidth,
                            pathEffect = PathEffect.dashPathEffect(dash),
                        ),
                        alpha = 0.5f,
                    )
                }
            }

            view.nodes.forEach { node ->
                val logical = positions[node.id] ?: Offset(node.x, node.y)
                val pos = Offset(logical.x * sx, logical.y * sy)
                val isCenter = node.id == view.centerId
                val radius = node.radius.dp.toPx()

                // 外层暖金辉光（token: COLOR_GLOW）。
                drawCircle(
                    color = InkTokens.COLOR_GLOW,
                    radius = radius * 1.9f,
                    center = pos,
                    alpha = 0.55f,
                )
                // 节点填充绢帛面；中心节点暖金描边，普通节点墨色细描边。
                drawCircle(
                    color = InkTokens.BG_SURFACE,
                    radius = radius,
                    center = pos,
                )
                drawCircle(
                    color = if (isCenter) InkTokens.BRAND_GOLD else InkTokens.TEXT_PRIMARY,
                    radius = radius,
                    center = pos,
                    style = Stroke(
                        width = if (isCenter) 2.dp.toPx() else 1.dp.toPx(),
                    ),
                )

                // 名字标注：中心墨色加粗，其余茶褐；居中压在节点下方。
                drawIntoCanvas { canvas ->
                    textPaint.color =
                        (if (isCenter) InkTokens.TEXT_PRIMARY else InkTokens.TEXT_SECONDARY).toArgb()
                    textPaint.isFakeBoldText = isCenter
                    canvas.nativeCanvas.drawText(
                        node.name,
                        pos.x,
                        pos.y + radius + TEXT_LABEL_GAP_DP.dp.toPx(),
                        textPaint,
                    )
                }
            }
        }

        // 顶部 HUD：标题 + 交互提示。
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "人 物 关 系 网",
                style = TextStyle(
                    fontSize = 15.sp,
                    color = InkTokens.TEXT_PRIMARY,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp,
                ),
            )
            androidx.compose.foundation.text.BasicText(
                text = "点节点只看直接关系 · 双击看人物",
                style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        // 截断角标：超 60 人按共现权重截断时说明被收掉的人数（路线 §三.3 ③）。
        if (view.truncatedCount > 0) {
            androidx.compose.foundation.text.BasicText(
                text = "按共现权重截断 ${view.truncatedCount} 人",
                style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
            )
        }

        // 双击人物气泡：复用既有 PersonPopCard 口径（名字 / 身份阵营 / 关系 / 出场摘录）。
        popNode?.let { node ->
            val relation = view.links.firstOrNull {
                it.source == node.id || it.target == node.id
            }?.label?.ifBlank { "同现" } ?: "同现"
            val quote = node.aliases.firstOrNull() ?: node.lifeSpan
            PersonPopCard(
                name = node.name,
                countryTitle = listOfNotNull(
                    node.identity.ifBlank { null },
                    node.faction.ifBlank { null },
                ).joinToString(" · "),
                relation = relation,
                quote = quote,
                visible = true,
                onDismissRequest = { popNode = null },
                onDetailClick = { onOpenPerson(node) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }
    }
}

/**
 * 初始加载 / 重试等待骨架：纸白底 + 居中弱提示，不空屏不崩溃（路线 §三 边界兜底口径）。
 * 仅在抽取进行中出现；抽取失败 / 空图由宿主挂既有 InkEmptyState 空态，骨架不长驻。
 */
@Composable
internal fun RelationGraphSkeleton() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = "关系图加载中…",
            style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_TERTIARY),
        )
    }
}

/** 命中检测：距节点圆心小于半径 + 触屏容错 10dp；返回最近命中节点。触点先折算到逻辑坐标系再比较。 */
private fun hitNode(
    offset: Offset,
    view: RelationView,
    positions: Map<String, Offset>,
    canvasWidth: Float,
    canvasHeight: Float,
    density: Density,
): ForceNode? {
    val logicalOffset = Offset(
        offset.x * DEFAULT_LAYOUT_WIDTH / canvasWidth,
        offset.y * DEFAULT_LAYOUT_HEIGHT / canvasHeight,
    )
    var best: ForceNode? = null
    var bestDist = Float.MAX_VALUE
    view.nodes.forEach { node ->
        val logical = positions[node.id] ?: Offset(node.x, node.y)
        val dist = (logical - logicalOffset).getDistance()
        // Dp.toPx() 是 Density 扩展函数；hitNode 无 Density 接收者，显式 with(density) 提供接收者（同 :281 先例）。
        val hitRadius = with(density) { node.radius.dp.toPx() + HIT_TOLERANCE_DP.dp.toPx() }
        if (dist <= hitRadius && dist < bestDist) {
            best = node
            bestDist = dist
        }
    }
    return best
}

/** 文字画笔跨帧复用：热路径不 new Paint（先例 SkyStarSpritePainter 口径）。 */
@Composable
private fun rememberTextPaint(): Paint {
    val density = LocalDensity.current
    return remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 10.sp.toPx() }
        }
    }
}

/** 确定性噪点散点：序号正弦 / 余弦定角定位，无随机态泄漏。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDust(width: Float, height: Float) {
    repeat(DUST_COUNT) { i ->
        val angle = (i * 2.0 * Math.PI / DUST_COUNT).toFloat()
        val x = width * (0.5f + 0.42f * cos(angle) * sin(i * 1.7f))
        val y = height * (0.5f + 0.42f * sin(angle) * cos(i * 1.3f))
        drawCircle(color = InkTokens.TEXT_TERTIARY, radius = 1.2f, center = Offset(x, y), alpha = 0.05f)
    }
}

/** 布局协程内使用的逻辑画布尺寸；实际绘制以 Canvas size 为准，落位比例与之一致。 */
private const val DEFAULT_LAYOUT_WIDTH: Float = 360f
private const val DEFAULT_LAYOUT_HEIGHT: Float = 640f

/** 节点名标注与节点圆的竖向间距（dp）。 */
private const val TEXT_LABEL_GAP_DP: Int = 6

/** 触屏命中容错（dp）。 */
private const val HIT_TOLERANCE_DP: Int = 10

/** 宣纸噪点颗数。 */
private const val DUST_COUNT: Int = 28
