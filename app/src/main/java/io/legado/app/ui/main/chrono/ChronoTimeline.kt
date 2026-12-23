package io.legado.app.ui.main.chrono

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 落文 · Timeline 组件（竖线 + 节点 + 政权对照行）。
 *
 * 纪年页与历史人物 Sheet 共用同一个组件，只换数据（[ChronoNode]）。
 *
 * 交互口径（轨迹原文）：左右滑动是「一整根轴向左 / 向右移动」，滑动本身不切朝代；
 * 切年只走左右箭头 / 吸附切换。拖拽偏移只作用于轴体平移；单节点态不挂横滑手势，
 * 避免竖滚列表上叠加无意义的轴体位移；多节点态平移量按轴宽余量钳制，不拖出屏幕，
 * 松手 / 取消后按弹簧回弹回中（轴体无离散刻度，静态口径下最近刻度即原位 0）。
 */
@Composable
fun ChronoTimeline(
    nodes: List<ChronoNode>,
    modifier: Modifier = Modifier,
    onSelect: ((index: Int) -> Unit)? = null,
) {
    val density = LocalDensity.current
    // 轴体横向平移量（px）；弹簧托管，拖拽中 snapTo 跟手，松手 animateTo 回中回弹。
    val axisPan = remember { Animatable(0f) }
    // 拖拽回调（onDragEnd / onDragCancel / onHorizontalDrag）不是 suspend，弹簧动画与 snapTo 必须起在组合协程作用域里。
    val scope = rememberCoroutineScope()
    // 单节点态没有相邻节点可参照，横滑不产生对照语义：直接不挂手势，避免与竖滚竞争。
    val panEnabled = nodes.size > 1
    // 平移余量上限：约一个卡片宽度，超出钳制，节点与卡片不被拖出屏幕。
    val panLimitPx = with(density) { 120.dp.toPx() }

    LazyColumn(
        modifier = if (panEnabled) {
            modifier.pointerInput(nodes.size) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        // 松手回弹到原位：轴体不保留拖拽偏移，避免节点 / 卡片停在偏出位置。
                        scope.launch {
                            axisPan.animateTo(
                                0f,
                                spring(dampingRatio = ChronoTokens.SPRING_DAMPING, stiffness = ChronoTokens.SPRING_STIFFNESS),
                            )
                        }
                    },
                    onDragCancel = {
                        // 手势被竖滚抢占 / 取消时同样回中，不留半吊偏移。
                        scope.launch {
                            axisPan.animateTo(
                                0f,
                                spring(dampingRatio = ChronoTokens.SPRING_DAMPING, stiffness = ChronoTokens.SPRING_STIFFNESS),
                            )
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val next = (axisPan.value + dragAmount).coerceIn(-panLimitPx, panLimitPx)
                        scope.launch { axisPan.snapTo(next) }
                    },
                )
            }
        } else {
            modifier
        },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 稳定 key 取年 / 干支 / 年标组合：时间轴刷新重排时行按压态不串位；节点无显式 id，
        // 组合键取状态内可回源字段，不用序号当 key。
        items(nodes.size, key = { index ->
            val s = nodes[index].state
            "${s.year}|${s.ganzhi}|${s.yearLabel}"
        }) { index ->
            val node = nodes[index]
            TimelineNodeRow(
                node = node,
                axisPanDp = with(density) { axisPan.value.toDp() },
                onClick = { onSelect?.invoke(index) },
            )
        }
    }
}

@Composable
private fun TimelineNodeRow(
    node: ChronoNode,
    axisPanDp: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        // 竖线 + 节点
        Column(
            modifier = Modifier
                .width(34.dp)
                .padding(top = 4.dp)
                .offset(x = axisPanDp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(if (node.selected) 12.dp else 9.dp)
                    .clip(CircleShape)
                    .background(
                        if (node.selected) ChronoTokens.brandGold else ChronoTokens.brandCopper
                    ),
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .width(1.dp)
                    .weight(1f)
                    .background(ComponentTokens.colorDivider),
            )
        }

        // 对照卡片（随轴体横向平移）
        Column(
            Modifier
                .weight(1f)
                .padding(start = 10.dp)
                .offset(x = axisPanDp),
        ) {
            NodeHeader(node)
            Spacer(Modifier.height(10.dp))
            if (node.state.rowsMissing) {
                FallbackRow(node.state.dayGanzhi)
            } else {
                node.state.rows.forEach { row -> ChronoRowItem(row) }
            }
        }
    }
}

@Composable
private fun NodeHeader(node: ChronoNode) {
    Column {
        BasicText(
            text = node.state.ganzhi,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 22.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        BasicText(
            text = node.state.yearLabel,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
        BasicText(
            text = node.state.agoText,
            style = TextStyle(color = ChronoTokens.textTertiary, fontSize = 12.sp),
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun ChronoRowItem(row: ChronoRow) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "${row.state} · ${row.title}",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = stringResource(R.string.chrono_nth_year, row.nthText),
            style = TextStyle(
                color = ChronoTokens.brandGold,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

@Composable
private fun FallbackRow(dayGanzhi: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ComponentTokens.bgSurface)
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = stringResource(R.string.chrono_rows_missing),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = stringResource(R.string.chrono_ganzhi_only, dayGanzhi),
            style = TextStyle(color = ChronoTokens.textTertiary, fontSize = 12.sp),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** 平移量取整到像素，避免亚像素抖动 */
internal fun panPxToDp(px: Float, density: Float): androidx.compose.ui.unit.Dp =
    androidx.compose.ui.unit.Dp(px.roundToInt() / density)
