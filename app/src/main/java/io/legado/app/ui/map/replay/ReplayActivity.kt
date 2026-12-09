package io.legado.app.ui.map.replay

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 战役回放独立页（W912 闭环入口）。
 *
 * 〔本页职责〕把已完整实现但此前外部零调用的 replay 层接成可点开的闭环：
 * 顶栏显示战役名 / 年代 / 回合进度；中部挂 [ReplayScreenHost] 自绘回放画面；
 * 底部一行播放 / 暂停、可拖动金线时间轴（拖动映射 [ReplayDirector.seek]）、重置。
 *
 * 〔与 GlobeScreenHost 地球仪宿主的分工〕地球仪宿主底部 [ReplayConsole] 是既有战役快照
 * 控制台；本页挂 replay 导演 + 棋子 / 箭头 / 交战效果完整推演链，两套互不串状态。
 *
 * 〔兜底口径〕回放数据管道尚未灌入批量战役，本页固定取 [SeedReplay.changping] 种子
 * （长平之战 · 前260 · 30 回合）；种子内置 8 棋子 / 4 阶段 / 3 事件，无 assets 依赖，
 * 离线可推演，不出现空白态。
 */
class ReplayActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ReplayReplayScreen(onBack = { finish() })
        }
    }
}

/**
 * 回放 Compose 壳：导演实例由本壳持有。导演无公开 reset 方法，重置时整体替换实例，
 * 即回到初始回合 / 初始士气 / 空告警台账；[ReplayScreenHost] 以实例为键挂接帧循环。
 */
@Composable
private fun ReplayReplayScreen(onBack: () -> Unit) {
    var director by remember { mutableStateOf(ReplayDirector(SeedReplay.changping)) }

    // 快照节拍：ReplayScreenHost 自有帧循环负责 director.update(dtMs)；本壳每帧只读回
    // turn / playing / progress 回填 Compose 状态驱动顶栏与底栏重组，不二次推进时钟，
    // 避免双泵倍速（二阶影响：两个 update 循环会把每回合 1.2s 压成 0.6s）。
    var turn by remember { mutableStateOf(0.0) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0.0) }

    LaunchedEffect(director) {
        while (true) {
            withFrameNanos {
                turn = director.turn
                playing = director.playing
                progress = director.progress()
            }
        }
    }

    // 底栏入场走 reveal spring（禁固定 delay 硬切）：面板从 0 透明度弹簧落位。
    val panelAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = ComponentTokens.revealSpring<Float>(),
        label = "replay-panel",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        ReplayScreenHost(director = director, modifier = Modifier.fillMaxSize())

        // 顶栏：返回 + 战役名 + 年代 + 回合 / 进度。
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "←",
                style = TextStyle(color = Color(ReplayTokens.textSecondary), fontSize = 18.sp),
                modifier = Modifier
                    .padding(end = 12.dp)
                    .pointerInput(Unit) { detectTapGestures { onBack() } },
            )
            BasicText(
                text = director.campaign.title,
                style = TextStyle(
                    color = Color(ReplayTokens.textPrimary),
                    fontSize = ReplayConfig.TITLE_SP.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = director.campaign.era,
                style = TextStyle(
                    color = Color(ReplayTokens.textTertiary),
                    fontSize = ReplayConfig.ERA_SP.sp,
                ),
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "回合 ${turn.toInt()}/${director.campaign.rounds} · ${(progress * 100).toInt()}%",
                style = TextStyle(
                    color = Color(ReplayTokens.brandGold),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }

        // 底部控制行：播放 / 暂停 + 可拖时间轴 + 重置；透明度由 spring 入场值驱动。
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
                .alpha(panelAlpha),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayPauseButton(director = director, playing = playing)
                Spacer(Modifier.width(12.dp))
                TimelineBar(
                    director = director,
                    progress = progress,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                )
                Spacer(Modifier.width(12.dp))
                ResetButton(onReset = { director = ReplayDirector(SeedReplay.changping) })
            }
        }
    }
}

/** 播放 / 暂停文字按钮：自绘 ▶ / ⏸，不用 Material 图标与 ripple；点击切 director 时钟态。 */
@Composable
private fun PlayPauseButton(director: ReplayDirector, playing: Boolean) {
    val label = if (playing) "⏸" else "▶"
    BasicText(
        text = label,
        style = TextStyle(color = Color(ReplayTokens.brandGold), fontSize = 16.sp),
        modifier = Modifier.pointerInput(director) {
            detectTapGestures {
                if (playing) director.pause() else director.play()
            }
        },
    )
}

/**
 * 可拖动金线时间轴：铜色底线 + 金色已走段 + 朱砂圆点；拖动 / 起拖即把横向位置折算
 * 回合数，调用 [ReplayDirector.seek] 瞬移跳帧（棋子、箭头、交战沿边状态由导演层重算）。
 */
@Composable
private fun TimelineBar(
    director: ReplayDirector,
    progress: Double,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.pointerInput(director) {
            detectDragGestures(
                onDragStart = { offset -> seekAt(offset.x, size.width.toFloat(), director) },
                onDrag = { change, _ -> seekAt(change.position.x, size.width.toFloat(), director) },
            )
        },
    ) {
        val frac = progress.toFloat().coerceIn(0f, 1f)
        val lineY = size.height / 2
        drawLine(
            color = Color(ReplayTokens.brandCopper),
            start = Offset(0f, lineY),
            end = Offset(size.width, lineY),
            strokeWidth = 1f,
        )
        drawLine(
            color = Color(ReplayTokens.brandGold),
            start = Offset(0f, lineY),
            end = Offset(size.width * frac, lineY),
            strokeWidth = 1f,
        )
        drawCircle(
            color = Color(ReplayTokens.textAccent),
            radius = 4f,
            center = Offset(size.width * frac, lineY),
        )
    }
}

/** 把横向像素位置折算回合并跳转；宽度 0 兜底为不动作，不除零。 */
private fun seekAt(x: Float, width: Float, director: ReplayDirector) {
    if (width <= 0f) return
    val fraction = (x / width).coerceIn(0f, 1f)
    // seek 入参为 Double 回合值；先把归一比例抬到 Double 再乘回合数，不在 Float 域折损精度。
    director.seek(fraction.toDouble() * director.campaign.rounds)
}

/** 重置按钮：换新导演实例回到初始态；文字 ↺ 走 tertiary 墨色，不抢播放主钮视觉。 */
@Composable
private fun ResetButton(onReset: () -> Unit) {
    BasicText(
        text = "↺",
        style = TextStyle(
            color = Color(ReplayTokens.textTertiary),
            fontSize = 16.sp,
        ),
        modifier = Modifier.pointerInput(Unit) { detectTapGestures { onReset() } },
    )
}
