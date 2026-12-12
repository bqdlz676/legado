package io.legado.app.ui.main.search

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 落文 · 搜索页兜底 / 加载态（加载 / 空 / 失败 / 离线 / 骨架屏 / 提示条）
 *
 * - 加载：三个云灰小点依次亮灭 600ms 循环，不放菊花（切片-15）。
 * - 空 / 失败 / 离线：48dp 线性放大镜 + type_14 主文案 + type_12 建议副行 + 可选重试按钮；
 *   文案为空回落默认引导，不留白。
 * - 骨架屏：6 行骨架（24dp 图标位 + 60%/40% 两条文字条），色 [SearchTokens.SKELETON_SHADE]。
 * - 提示条：40dp 高，朱砂 30% 透底 + 朱砂 type_12 字，右端 48dp 触控位预留。
 * - 离线 / 失败态按钮为「重试」；墨触无 ripple，颜色只取 [SearchTokens]。
 */
@Composable
fun SearchLoadingDots(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { index ->
            Dot(index = index)
            if (index < 2) Spacer(Modifier.size(8.dp))
        }
    }
}

@Composable
private fun Dot(index: Int) {
    val alpha = remember { Animatable(0.25f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 600
                    0.25f at (index * 150)
                    1f at (index * 150 + 150)
                    0.25f at (index * 150 + 300)
                },
                repeatMode = RepeatMode.Restart,
            ),
        )
    }
    Canvas(Modifier.size(8.dp)) {
        drawCircle(
            color = SearchTokens.TEXT_TERTIARY.copy(alpha = alpha.value),
            radius = size.minDimension / 2f,
        )
    }
}

/**
 * 兜底正文：放大镜线稿 + 主文案 + 建议副行 + 可选操作按钮。
 *
 * @param message 建议副行文案；空白回落 [SearchTokens.HINT_GUIDE]
 * @param offline 离线态：放大镜外加古铜环
 * @param error 失败态：镜柄端补朱砂落款点
 * @param actionLabel 按钮文案；null 不渲染按钮
 */
@Composable
fun SearchFallbackBody(
    message: String,
    modifier: Modifier = Modifier,
    offline: Boolean = false,
    error: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val guide = message.ifBlank { SearchTokens.HINT_GUIDE }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchTokens.PAGE_PADDING, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EmptyStateMagnifier(offline = offline, error = error)
        Spacer(Modifier.height(16.dp))
        // 规格 R-V-1474：type_14「无匹配结果」主文案位。
        androidx.compose.foundation.text.BasicText(
            text = SearchTokens.EMPTY_TITLE,
            style = TextStyle(
                color = SearchTokens.TEXT_PRIMARY,
                fontFamily = FontFamily.Serif,
                fontSize = 14.sp,
            ),
        )
        Spacer(Modifier.height(8.dp))
        // 规格 R-V-1474：type_12 建议位（列出可改的检索条件占位）。
        androidx.compose.foundation.text.BasicText(
            text = guide,
            style = TextStyle(
                color = SearchTokens.TEXT_TERTIARY,
                fontFamily = FontFamily.Serif,
                fontSize = 12.sp,
            ),
        )
        if (!actionLabel.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            RetryButton(label = actionLabel, onClick = onAction)
        }
    }
}

/**
 * 空态放大镜线稿：48dp，云灰描边圆环 + 斜柄（规格 R-V-1474：cloudGray 线性放大镜）。
 * 离线态外圈古铜环；失败态镜柄端朱砂点。不引位图，不用 Material 图标。
 */
@Composable
private fun EmptyStateMagnifier(offline: Boolean, error: Boolean) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(48.dp)) {
            val stroke = 1.6.dp.toPx()
            val ring = 10.dp.toPx()
            val cx = size.width / 2f - 3.dp.toPx()
            val cy = size.height / 2f - 3.dp.toPx()
            // 外圈古铜环（离线态）：环半径比镜片大 4dp，描边不闭合留待功能层。
            if (offline) {
                drawCircle(
                    color = SearchTokens.BRAND_COPPER,
                    radius = ring + 4.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5f),
                )
            }
            // 镜片圆环
            drawCircle(
                color = SearchTokens.TEXT_TERTIARY,
                radius = ring,
                center = Offset(cx, cy),
                style = Stroke(width = stroke),
            )
            // 镜柄：右下斜出
            val handle = Offset(cx + ring * 0.72f, cy + ring * 0.72f)
            drawLine(
                color = SearchTokens.TEXT_TERTIARY,
                start = handle,
                end = Offset(handle.x + 6.dp.toPx(), handle.y + 6.dp.toPx()),
                strokeWidth = stroke,
            )
            // 失败态：镜柄端朱砂落款点。
            if (error) {
                drawCircle(
                    color = SearchTokens.TEXT_ACCENT,
                    radius = 3.5f,
                    center = Offset(handle.x + 6.dp.toPx(), handle.y + 6.dp.toPx()),
                )
            }
        }
    }
}

/**
 * 结果区骨架屏：6 行骨架（规格 R-V-1476）。
 * 每行左侧 24dp 图标位 + 右侧两条文字条（60% / 40% 宽），底色 [SearchTokens.SKELETON_SHADE]；
 * 几何与结果条同高（56dp 下限），加载完不跳帧。无文字、无图片、无动画占位圆点。
 */
@Composable
fun SearchSkeletonList(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchTokens.PAGE_PADDING),
        verticalArrangement = Arrangement.spacedBy(SearchTokens.ROW_GAP),
    ) {
        repeat(SearchTokens.SKELETON_ROW_COUNT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SearchTokens.RESULT_ROW_MIN_HEIGHT),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(SearchTokens.SKELETON_ICON_SIZE)
                        .background(
                            SearchTokens.SKELETON_SHADE,
                            RoundedCornerShape(SearchTokens.r_8),
                        ),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth(SearchTokens.SKELETON_BAR_LONG_RATIO)
                            .height(12.dp)
                            .background(
                                SearchTokens.SKELETON_SHADE,
                                RoundedCornerShape(SearchTokens.r_8),
                            ),
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(SearchTokens.SKELETON_BAR_SHORT_RATIO)
                            .height(10.dp)
                            .background(
                                SearchTokens.SKELETON_SHADE,
                                RoundedCornerShape(SearchTokens.r_8),
                            ),
                    )
                }
            }
        }
    }
}

/**
 * 浮层顶部提示条（规格 R-V-1477）：40dp 高，底 `shadowPressed`（朱砂 30% 透底），
 * 字 `cinnabar` type_12；右端 48dp 触控位留给功能层（无动作时留空位，不压文字）。
 *
 * @param message 提示正文；宿主按离线 / 在线源追加等场景注入。
 * @param actionLabel 右端动作位文案；null 时 48dp 触控位只留白不挂点击。
 */
@Composable
fun SearchTipBar(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SearchTokens.TIP_BAR_HEIGHT)
            .background(SearchTokens.TIP_BAR_BG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = message,
            style = TextStyle(
                color = SearchTokens.TEXT_ACCENT,
                fontFamily = FontFamily.Serif,
                fontSize = 12.sp,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = SearchTokens.PAGE_PADDING),
        )
        if (!actionLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .size(SearchTokens.TIP_BAR_ACTION_SLOT)
                    .searchInkClickable(enabled = true, onClick = onAction),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = actionLabel,
                    style = TextStyle(
                        color = SearchTokens.TEXT_ACCENT,
                        fontFamily = FontFamily.Serif,
                        fontSize = 12.sp,
                    ),
                )
            }
        } else {
            // 规格 R-V-1477：右端 48dp 触控位预留，功能层回填前不占文字宽。
            Spacer(Modifier.width(SearchTokens.TIP_BAR_ACTION_SLOT))
        }
    }
}

/** 重试按钮：绢帛底 + 朱砂字，墨触无 ripple。 */
@Composable
private fun RetryButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(SearchTokens.BG_SURFACE, RoundedCornerShape(ComponentTokens.cardRadius))
            .searchInkClickable(enabled = true, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = SearchTokens.TEXT_ACCENT,
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
            ),
        )
    }
}
