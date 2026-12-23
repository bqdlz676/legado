package io.legado.app.ui.map.crossing.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CompareSession
import io.legado.app.ui.map.crossing.model.CorpsDiff
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.SnapshotDiff
import io.legado.app.ui.map.crossing.model.TurnSnapshot

// ── B10 分支并列对比：双快照并排回放 + 逐回合差异标注 ──────────

/** 对比栏渲染态（纯 JVM 判定，供单测锁定；Composable 只按此态分支渲染）。 */
internal enum class CompareRender { PLACEHOLDER, EMPTY_NOTE, ROWS }

/** 快照 → 栏内渲染态：null 占位卡 / 空军队空注 / 否则逐军行。纯函数，不读 Compose 状态。 */
internal fun compareRenderMode(snapshot: TurnSnapshot?): CompareRender = when {
    snapshot == null -> CompareRender.PLACEHOLDER
    snapshot.corps.isEmpty() -> CompareRender.EMPTY_NOTE
    else -> CompareRender.ROWS
}

/**
 * 回合下标钳制纯函数：线长异步由 0 变非 0 时下标不得越界；maxTurns=0 时回落到 0，
 * 区间不反转（下限 [coerceAtLeast] 0）。壳层步进与读取共用本函数，口径只此一处。
 */
internal fun compareClampedIndex(raw: Int, maxTurns: Int): Int =
    raw.coerceIn(0, (maxTurns - 1).coerceAtLeast(0))

/**
 * 分支并列对比壳：按装配态 [CompareSession] 穷举渲染（§五「开一个分支跑到底，跟原历史线对比」）。
 *
 * 纯展示子组件：不持有引擎状态、不回写控制器；双栏共用同一回合下标，任一栏步进两栏同步。
 * 三态空态（无存档 / 存档失效 / 两线一致）各自出可读卡片，不留白屏、不崩。
 */
@Composable
fun BranchCompareShell(
    session: CompareSession,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    // 史载基线快照线：由壳层按战役身份缓存注入，只读不回写；null / 空表走原「无史实基线」提示句。
    baseline: List<TurnSnapshot>? = null,
) {
    Column(
        modifier = modifier
            .background(Color(CrossingTokens.bgPage).copy(alpha = 0.96f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "分支并列对比",
                style = TextStyle(
                    color = Color(CrossingTokens.textPrimary),
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            ShellButton("退出对比", enabled = true, onClick = onClose)
        }

        when (session) {
            is CompareSession.NeedArchive -> CompareSessionCard(
                title = "仅存当前一线，尚无分支存档可对照",
                body = "推演途中先「存档分支」，再与历史线并看；已存 ${session.archivedCount} 条，本线 ${session.currentTurns} 回合",
            )
            is CompareSession.Invalidated -> CompareSessionCard(
                title = session.reason,
                body = "该分支已不可用，可重置战局后另存新档",
            )
            is CompareSession.Ready -> ReadyCompareBody(session, baseline)
        }
    }
}

@Composable
private fun ReadyCompareBody(session: CompareSession.Ready, baseline: List<TurnSnapshot>?) {
    val safeLeft = session.left
    val safeRight = session.right
    val maxTurns = maxOf(safeLeft.size, safeRight.size)
    var rawIndex by remember { mutableStateOf(0) }
    val turnIndex = compareClampedIndex(rawIndex, maxTurns)

    val leftSnap = safeLeft.getOrNull(turnIndex)
    val rightSnap = safeRight.getOrNull(turnIndex)
    val diff = remember(turnIndex, safeLeft, safeRight) {
        SnapshotDiff.diff(leftSnap, rightSnap, session.warningsLeft, session.warningsRight)
    }

    if (session.identical) {
        BasicText(
            text = "两线推演一致，未见分歧",
            style = TextStyle(
                color = Color(CrossingTokens.brandGold),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompareColumn(
            title = "本线",
            snapshot = leftSnap,
            warnings = session.warningsLeft,
            status = diff.statusLeft,
            winner = diff.winnerLeft,
            diffMap = diff.corps.associateBy { it.corpsId },
            turnIndex = turnIndex,
            maxTurns = maxTurns,
            onStep = { delta -> rawIndex = compareClampedIndex(rawIndex + delta, maxTurns) },
            modifier = Modifier.weight(1f),
        )
        CompareColumn(
            title = "分支线",
            snapshot = rightSnap,
            warnings = session.warningsRight,
            status = diff.statusRight,
            winner = diff.winnerRight,
            diffMap = diff.corps.associateBy { it.corpsId },
            turnIndex = turnIndex,
            maxTurns = maxTurns,
            onStep = { delta -> rawIndex = compareClampedIndex(rawIndex + delta, maxTurns) },
            modifier = Modifier.weight(1f),
        )
    }

    // P3-15 史实对照注记：基线线由父壳按战役身份缓存注入（无头确定性回放），本件只读不重算；
    // 基线 null / 空表时只显示克制提示，不把「无史载」写成「史载一致」。既有「本线 × 分支线」
    // 双栏对比口径不动，注记只挂在其旁。玩家线推进后 session.left 变化，注记随 remember 键刷新；
    // 基线引用不变即不随玩家操作重算。
    val contrastNotes = remember(session.left, baseline) {
        ContrastNotesWire.assemble(player = session.left, baseline = baseline)
    }
    if (contrastNotes.notes.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
                .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = "史实对照注记",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            contrastNotes.notes.forEach { line ->
                BasicText(
                    text = "· $line",
                    style = TextStyle(
                        color = Color(CrossingTokens.textTertiary),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CompareSessionCard(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(CrossingTokens.textSecondary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = body,
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )
    }
}

@Composable
private fun CompareColumn(
    title: String,
    snapshot: TurnSnapshot?,
    warnings: List<String>?,
    status: BattleStatus?,
    winner: String?,
    diffMap: Map<String, CorpsDiff>,
    turnIndex: Int,
    maxTurns: Int,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(CrossingTokens.textPrimary),
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = if (snapshot != null) "回合 ${snapshot.turn}" else "— / ${maxTurns.coerceAtLeast(1)}",
                style = TextStyle(color = Color(CrossingTokens.brandGold), fontSize = 12.sp),
            )
            Spacer(Modifier.weight(1f))
            ShellButton("上一回合", enabled = turnIndex > 0, onClick = { onStep(-1) })
            Spacer(Modifier.width(6.dp))
            ShellButton("下一回合", enabled = maxTurns > 0 && turnIndex < maxTurns - 1, onClick = { onStep(1) })
        }

        // 告警行：台账为 null（旧档 / 降级装配未收集）显式写「未知」，不留空、不臆造空告警。
        BasicText(
            text = warnings?.let { "告警：" + (if (it.isEmpty()) "无" else it.take(2).joinToString("、")) } ?: "告警：未知",
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )
        // 战况行：档位 / 胜负归属随快照下发；缺侧占位时不臆造胜负。
        BasicText(
            text = "战况 ${status?.label() ?: "未知"}｜胜负 ${winner ?: "未定"}",
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )

        when (compareRenderMode(snapshot)) {
            CompareRender.PLACEHOLDER -> ComparePlaceholderCard()
            CompareRender.EMPTY_NOTE -> CompareEmptyNote()
            CompareRender.ROWS -> snapshot?.let { snap ->
                snap.corps.take(6).forEach { view ->
                    CompareCorpsRow(view, diffMap[view.id])
                }
            }
        }

        // 事件行：本侧最近两条；空事件明示「事件：无」，不留白。
        val sideEvents = snapshot?.events.orEmpty().takeLast(2)
        if (sideEvents.isEmpty()) {
            BasicText(
                text = "事件：无",
                style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
            )
        } else {
            sideEvents.forEach { entry ->
                BasicText(
                    text = "· ${entry.text}",
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

/** 空侧占位卡：绢帛茶玻面 + 细分隔线圆角，文案明示「该分支未推进」，不崩不白屏。 */
@Composable
private fun ComparePlaceholderCard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = "该分支未推进",
            style = TextStyle(
                color = Color(CrossingTokens.textSecondary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = "本回合无快照，等待该线推演后再对照",
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )
    }
}

@Composable
private fun CompareEmptyNote() {
    BasicText(
        text = "本回合无可视军队",
        style = TextStyle(
            color = Color(CrossingTokens.textTertiary),
            fontSize = 12.sp,
            fontFamily = InkFonts.composeFamily,
        ),
    )
}

@Composable
private fun CompareCorpsRow(view: CorpsView, diff: CorpsDiff?) {
    val highlighted = diff?.different == true
    // 差异高亮走 spring 淡入（禁固定 delay 硬切）：alpha 随弹簧逼近目标值，快速连点不跳帧。
    val highlightAlpha by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = springFor(SpringRole.REVEAL_HIGHLIGHT),
        label = "compare-row-highlight",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = Color(CrossingTokens.brandGold).copy(alpha = 0.35f + 0.65f * highlightAlpha),
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = view.name,
            style = TextStyle(
                color = pieceColor(view.role),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.width(64.dp),
        )
        BasicText(
            text = "兵力 ${view.strength.round1()}｜${view.morale.label()}",
            style = TextStyle(color = Color(CrossingTokens.textSecondary), fontSize = 11.sp),
            modifier = Modifier.weight(1f),
        )
        if (highlighted) {
            val diffValue = diff
            if (diffValue != null) {
                BasicText(
                    text = diffValue.fields.joinToString("·") { it.label },
                    style = TextStyle(color = Color(CrossingTokens.brandGold), fontSize = 11.sp),
                    modifier = Modifier.alpha(highlightAlpha),
                )
            }
        }
    }
}
