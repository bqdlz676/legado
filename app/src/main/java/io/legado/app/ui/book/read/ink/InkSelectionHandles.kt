package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.legado.app.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 选区左右拖柄（W2-A 独立件）：在已有选区（[InkSelectionHost.draft] 非空）时，
 * 在起点 / 终点字位上方各画一个可拖柄；拖动经过的触摸点就近吸附到字位槽，
 * 分别转发给 [InkSelectionHost.dragStartTo] / [InkSelectionHost.dragEndTo]。
 *
 * 手势口径（二级手势）：
 *  - 选区不存在时整层不画、不注册指针输入，翻页 / 九宫分区滑动照旧；
 *  - 只有 down 落在某个拖柄命中圆内才接管拖拽；命中圆外的 down 不消费、不拦截，
 *    直接放行给下层翻页手势；
 *  - 边界夹取由宿主 `dragStartTo / dragEndTo` 自行完成，本件只保证不抛异常、
 *    不向宿主传负偏移。
 *
 * @param host 选区宿主（既有 API，本件只读 `draft` / `boxFor`，转发拖动命令）。
 * @param modifier 外层修饰。
 * @param cellPx 单字位边长（px），用于折算拖柄视觉半径；默认 16px。
 */
@Composable
fun InkSelectionDragHandles(
    host: InkSelectionHost,
    modifier: Modifier = Modifier,
    cellPx: Float = 16f,
) {
    val draft = host.draft ?: return

    // 命中半径按 dp 定：24dp 半径 = 48dp 触控目标（Android 无障碍下限）。
    // 原来的 72px 常量只在 3x 屏恰好等于 24dp：3.5x 缩到 20.6dp 点不着，1x 又涨到 72dp 抢邻行点按。
    // 72px 现在只作为「3x 基准」留在常量注释里，不再直接参与几何。
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { HANDLE_HIT_RADIUS_DP.toPx() }
    // 视觉圆也按 dp 兜底：原 33px×0.6 的下限在 3x/3.5x 只剩 11~13dp 直径，高密屏上端点几乎看不见。
    // 下限取 12dp 半径（Ø24dp），上限仍是「不超过热区」，两条都在 px 空间比较。
    val visualRadiusPx = (cellPx * 1.1f).coerceIn(
        minimumValue = with(density) { HANDLE_VISUAL_MIN_RADIUS_DP.toPx() },
        maximumValue = hitRadiusPx - 4f,
    )

    // 终点锚点是不含端：末字下标 = end.offset - 1；该位无字位（贴页首等）退化为 end.offset。
    val endSeed = (draft.end.offset - 1).coerceAtLeast(0)
    val startRect = host.boxFor(draft.start.offset)
    val endRect = host.boxFor(endSeed) ?: host.boxFor(draft.end.offset)

    // W8：读屏名称与自定义动作收口 strings，随系统语言切换。
    val startDescription = stringResource(R.string.selection_handle_start)
    val endDescription = stringResource(R.string.selection_handle_end)
    Box(modifier = modifier.fillMaxSize()) {
        startRect?.let { rect ->
            SelectionHandle(
                host = host,
                center = rect.center,
                isStart = true,
                hitRadiusPx = hitRadiusPx,
                visualRadiusPx = visualRadiusPx,
                description = startDescription,
            )
        }
        endRect?.let { rect ->
            SelectionHandle(
                host = host,
                center = rect.center,
                isStart = false,
                hitRadiusPx = hitRadiusPx,
                visualRadiusPx = visualRadiusPx,
                description = endDescription,
            )
        }
    }
}

/**
 * 单个拖柄：透明命中热区 + 圆形视觉柄；命中圆外的 down 不消费、不拦截。
 *
 * @param center 命中圆心（屏坐标 px，左上原点）。
 * @param isStart true = 起点柄（转发 `dragStartTo`）；false = 终点柄（转发 `dragEndTo`）。
 */
@Composable
private fun SelectionHandle(
    host: InkSelectionHost,
    center: Offset,
    isStart: Boolean,
    hitRadiusPx: Float,
    visualRadiusPx: Float,
    description: String,
) {
    // 读屏自定义动作按字移动端点；越界或取不到槽就返回 false（读屏会播报「不可用」）。
    val prevActionLabel = stringResource(
        if (isStart) R.string.selection_handle_start_prev else R.string.selection_handle_end_prev,
    )
    val nextActionLabel = stringResource(
        if (isStart) R.string.selection_handle_start_next else R.string.selection_handle_end_next,
    )
    fun nudge(delta: Int): Boolean {
        val seed = currentSeed(host, isStart) ?: return false
        val target = (seed + delta).coerceAtLeast(0)
        if (target == seed) return false
        if (isStart) host.dragStartTo(target) else host.dragEndTo(target)
        return true
    }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (center.x - hitRadiusPx).roundToInt(),
                    (center.y - hitRadiusPx).roundToInt(),
                )
            }
            .size(HANDLE_HIT_RADIUS_DP * 2)
            .semantics {
                contentDescription = description
                // 读屏拖不动：给两个自定义动作，让 TalkBack 也能按字微调选区端点（W15-A A1-13/14）。
                customActions = listOf(
                    CustomAccessibilityAction(prevActionLabel) {
                        nudge(-1)
                    },
                    CustomAccessibilityAction(nextActionLabel) {
                        nudge(1)
                    },
                )
            }
            .pointerInput(Unit) {
                var active = false
                detectDragGestures(
                    onDragStart = { position ->
                        // 命中圆心取最新字位框（拖柄移动后闭包里的 center 可能滞后一帧）。
                        val seed = currentSeed(host, isStart)
                        val liveCenter = seed?.let { host.boxFor(it) }?.center ?: center
                        active = insideHitCircle(position, liveCenter, hitRadiusPx)
                    },
                    onDrag = { change, _ ->
                        if (!active) return@detectDragGestures
                        val seed = currentSeed(host, isStart) ?: return@detectDragGestures
                        val target = nearestOffset(host, change.position, seed)
                            ?: return@detectDragGestures
                        if (isStart) host.dragStartTo(target) else host.dragEndTo(target)
                    },
                    onDragEnd = { active = false },
                    onDragCancel = { active = false },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // A-4：水滴形手柄——圆头 + 指向被选字位的短茎；起点茎偏左下、终点茎偏右下，
            // 方向随 isStart 派生。热区仍为外层 48dp 命中圆，视觉半径沿用既有下限 / 上限夹取口径。
            val headR = visualRadiusPx
            val headCenter = Offset(hitRadiusPx, hitRadiusPx - headR * 0.2f)
            drawCircle(
                color = InkTokens.TEXT_ACCENT,
                radius = headR,
                center = headCenter,
            )
            val stemTipX = hitRadiusPx + (if (isStart) -headR * 0.35f else headR * 0.35f)
            val stem = Path().apply {
                moveTo(hitRadiusPx - headR * 0.55f, headCenter.y + headR * 0.55f)
                lineTo(hitRadiusPx + headR * 0.55f, headCenter.y + headR * 0.55f)
                lineTo(stemTipX, hitRadiusPx + headR * 1.15f)
                close()
            }
            drawPath(stem, color = InkTokens.TEXT_ACCENT)
        }
    }
}

/** down 点是否落在命中圆内（含边界）。 */
private fun insideHitCircle(point: Offset, center: Offset, radius: Float): Boolean {
    val dx = point.x - center.x
    val dy = point.y - center.y
    return dx * dx + dy * dy <= radius * radius
}

/** 取当前被拖一端的最新偏移作就近搜索种子；无选区返回 null。 */
private fun currentSeed(host: InkSelectionHost, isStart: Boolean): Int? {
    val draft = host.draft ?: return null
    return if (isStart) draft.start.offset else draft.end.offset
}

/**
 * 触摸点就近字位：以 [seed] 为中心向两侧展开候选（页内字位由 `host.boxFor` 给框），
 * 竖排先按纵向距离、再按横向距离取最近；候选偏移不小于 0。
 */
private fun nearestOffset(host: InkSelectionHost, point: Offset, seed: Int): Int? {
    var best: Int? = null
    var bestDy = Float.MAX_VALUE
    var bestDx = Float.MAX_VALUE
    for (step in 0 until HANDLE_SEARCH_WINDOW) {
        for (candidate in intArrayOf(seed + step, seed - step)) {
            if (candidate < 0) continue
            val rect = host.boxFor(candidate) ?: continue
            val dy = abs(point.y - rect.center.y)
            val dx = abs(point.x - rect.center.x)
            val closer = dy < bestDy || (dy == bestDy && dx < bestDx)
            if (closer) {
                bestDy = dy
                bestDx = dx
                best = candidate
            }
        }
    }
    return best
}

/** 拖柄命中半径（px，≈24dp @3x 等效；手指触控热区，可按需调大）。 */
val HANDLE_HIT_RADIUS_DP: Dp = 24.dp

/** 视觉圆半径下限（12dp 半径 = Ø24dp）：低密度不虚胖、高密度不缩成点。 */
val HANDLE_VISUAL_MIN_RADIUS_DP: Dp = 12.dp

/** 就近搜索向两侧展开的步数上限（步 = 正文偏移）；防止整章遍历。 */
private const val HANDLE_SEARCH_WINDOW: Int = 160

/**
 * 挂载说明（集成位在 `InkSelectionLayer`，本件不改它）：
 * 1. 顺序：`InkSelectionOverlay(...)` 之后、选区 / 高亮菜单 `Box` 之前，与两者同层叠放；
 * 2. 不能放在 `InkSelectionOverlay` 之前：拖柄必须在画布之上才可点，压在高亮带下会被下层画布与翻页手势盖住；
 * 3. 无选区（`host.draft == null`）时本件自返空层、不注册指针输入，翻页 / 滑动手势不受影响。
 */
