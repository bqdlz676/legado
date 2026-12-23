package io.legado.app.ui.book.read.ink

import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui2.typo.typeface.TypographyTokens
import kotlinx.coroutines.delay

/** 形变预览中段插值系数：壳层按相位取半程过渡态，真实逐帧进度由后续动画单接入。 */
private const val MORPH_PREVIEW_T: Float = 0.5f

/** 路径视口边长（假定 SVG path 坐标落在 0..100 视口内，绘制时按槽位等比缩放）。 */
private const val PATH_VIEWPORT: Float = 100f

/**
 * 字源演变全屏 Canvas（规格 §6）。
 *
 * 竖排五字形从上到下落位；进入自动播放：甲骨文出现 → 停顿 [ETYMOLOGY_HOLD_MS]
 * → 金文淡入并变形成过渡态 → 停顿 → 小篆 → 隶书 → 楷书；每段形变 [ETYMOLOGY_MORPH_MS]。
 * 手指上下滑慢看 / 跳阶段；右下「播放」按钮重播。无字形数据落 [ETYMOLOGY_EMPTY_TEXT]
 * 兜底 + 返回，不崩不白屏。
 *
 * 本层只持渲染与手势：序列 / 相位 / 时长全走纯状态机 [EtymologyPlayback]，
 * 几何插值走纯工具 [PathMorph]；颜色与间距只取 [ComponentTokens] / [TypographyTokens]。
 *
 * @param token 字头；[source] 取五时代字形，灌库单替换 [EmptyEtymologySource] 为真实出口。
 * @param onBack 返回字词 Sheet。
 */
@Composable
internal fun EtymologyCanvasScreen(
    token: String,
    onBack: () -> Unit,
    source: EtymologySource = EmptyEtymologySource,
) {
    val glyphs = remember(token) { assembleEtymology(source, token) }
    val playback = remember(glyphs.size) { EtymologyPlayback(glyphs.size) }

    // 时钟拍节：停顿拍走 holdMs，形变拍走 morphMs；时长取状态机常量，不在组件内另造魔法数。
    LaunchedEffect(playback.finished, playback.stage, playback.phase) {
        if (playback.finished) return@LaunchedEffect
        delay(if (playback.phase == EtymologyPhase.HOLD) playback.holdMs else playback.morphMs)
        playback.advance()
    }

    BackHandler { onBack() }

    if (glyphs.isEmpty()) {
        EtymologyEmptyState(onBack)
        return
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, drag ->
                        // 上滑（drag < 0）快进跳阶段；下滑慢看回上一阶段。
                        // 注：纵向检测器回调的 dragAmount 为单轴 Float（非 Offset），向下滑为正、上滑为负，不可取 .y。
                        if (drag < 0f) playback.skipStage() else playback.stepBack()
                    },
                )
            },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(ComponentTokens.spaceLg),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            glyphs.forEachIndexed { index, glyph ->
                EtymologyGlyphSlot(
                    glyph = glyph,
                    active = index == playback.stage,
                    morphPoints = morphPreview(glyphs, index, playback),
                )
            }
        }

        InkButton(
            text = "播放",
            onClick = { playback.replay() },
            variant = InkButtonVariant.GHOST,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(ComponentTokens.spaceLg),
        )
    }
}

/** 单个时代字形槽位：active 槽位墨色，其余弱化色；路径为空落时代名占位，不留白槽。 */
@Composable
private fun EtymologyGlyphSlot(
    glyph: EtymologyGlyph,
    active: Boolean,
    morphPoints: List<Pair<Float, Float>>,
) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        // 轮廓点表按字形 / 入参缓存：PathMorph.pointsOf 的正则提取不随重绘重跑。
        val points = remember(glyph.svgPath, morphPoints) {
            morphPoints.ifEmpty { PathMorph.pointsOf(glyph.svgPath) }
        }
        // 槽位路径复用：单槽位内 reset 后重建，避免每次重绘新建 Path。
        val path = remember { Path() }
        Canvas(Modifier.size(ComponentTokens.space2Xl * 4)) {
            if (points.isNotEmpty()) {
                val scale = minOf(size.width, size.height) / PATH_VIEWPORT
                path.reset()
                points.forEachIndexed { i, p ->
                    val x = p.first * scale
                    val y = p.second * scale
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path,
                    color = if (active) ComponentTokens.textPrimary else ComponentTokens.textTertiary,
                    style = Stroke(
                        width = ComponentTokens.borderWidth.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
        BasicText(
            text = glyph.eraNote,
            style = TypographyTokens.toTextStyle(TypographyTokens.LABEL, ComponentTokens.textSecondary),
        )
    }
}

/** 无字形数据兜底：文案 + 返回按钮；不猜字形、不留空白态。 */
@Composable
private fun EtymologyEmptyState(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
        ) {
            BasicText(
                text = ETYMOLOGY_EMPTY_TEXT,
                style = TypographyTokens.toTextStyle(TypographyTokens.BODY, ComponentTokens.textTertiary),
            )
            InkButton(
                text = "返回",
                onClick = onBack,
                variant = InkButtonVariant.GHOST,
            )
        }
    }
}

/**
 * 形变预览点列：仅当前阶段且处于 MORPH 相位时，取本时代与下一时代路径的半程插值；
 * 其余槽位返回空表，由槽位自绘本时代路径。
 */
private fun morphPreview(
    glyphs: List<EtymologyGlyph>,
    index: Int,
    playback: EtymologyPlayback,
): List<Pair<Float, Float>> {
    if (index != playback.stage || playback.phase != EtymologyPhase.MORPH) return emptyList()
    val next = glyphs.getOrNull(index + 1) ?: return emptyList()
    return PathMorph.morphPoints(glyphs[index].svgPath, next.svgPath, MORPH_PREVIEW_T)
}
