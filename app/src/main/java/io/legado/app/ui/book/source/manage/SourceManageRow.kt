package io.legado.app.ui.book.source.manage

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.BookSourceCheckState
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** 左滑删除露出阈值（dp 折算到像素偏移由拖拽增量直接累计）。 */
private const val SWIPE_DELETE_THRESHOLD = -120f

/**
 * 落文 · 书源只读清单行（零操作壳）。
 *
 * 行内只呈现：可用状态点（金=可用 / 灰=不可用）、书源名称(分组)、JS / 发现角标；左滑露出删除条。
 * 不展示规则代码，不提供编辑 / 更多 / 启停开关入口。角标仍按 `hasJs` 条件拼装，无角标不留占位槽位。
 */
@Composable
fun SourceManageRow(
    source: BookSourcePart,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    val available = source.enabled && source.checkStatus != BookSourceCheckState.FAILED
    val offsetX = remember { Animatable(0f) }
    // 手势回调是非协程 lambda，Animatable 的 snapTo / animateTo 是 suspend，必须挂到本作用域协程里跑。
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
    ) {
        // 后置删除条：左滑露出，点击由阈值触发 [onDelete]。
        Box(
            Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(palette.warn)),
            contentAlignment = Alignment.CenterEnd,
        ) {
            BasicTextLine(
                text = stringResource(R.string.delete),
                style = TextStyle(
                    color = Color(palette.paperBase),
                    fontFamily = FontFamily.Serif,
                    fontSize = 14.sp,
                ),
                modifier = Modifier.padding(end = 20.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .clip(RoundedCornerShape(16.dp))
                .background(Color(palette.paperRaised))
                .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(16.dp))
                .pointerInput(source.bookSourceUrl) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, delta ->
                            scope.launch { offsetX.snapTo(offsetX.value + delta) }
                        },
                        onDragEnd = {
                            if (offsetX.value < SWIPE_DELETE_THRESHOLD) onDelete()
                            scope.launch { offsetX.animateTo(0f) }
                        },
                    )
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AvailabilityDot(available)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BasicTextLine(
                    text = source.getDisPlayNameGroup(),
                    style = TextStyle(
                        color = Color(palette.textPrimary),
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                    ),
                )

                val badges = mutableListOf<String>()
                if (source.hasJs) badges += stringResource(R.string.js_source_badge)
                if (source.hasExploreUrl) {
                    badges += if (source.enabledExplore) {
                        stringResource(R.string.tag_explore_enabled)
                    } else {
                        stringResource(R.string.tag_explore_disabled)
                    }
                }
                if (badges.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        badges.forEach { badge ->
                            BasicTextLine(
                                text = badge,
                                style = TextStyle(
                                    color = Color(palette.gold2),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Serif,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 可用状态点：可用=暖金，不可用=灰。 */
@Composable
private fun AvailabilityDot(available: Boolean) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(10.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (available) Color(palette.gold1) else Color(palette.textTertiary),
            ),
    )
}

/** 轻量文本行：统一 Serif 与默认行高，避免散落 TextStyle。 */
@Composable
private fun BasicTextLine(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        style = style,
        modifier = modifier,
    )
}
