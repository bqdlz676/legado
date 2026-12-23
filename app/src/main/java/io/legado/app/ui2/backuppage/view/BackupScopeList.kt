package io.legado.app.ui2.backuppage.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.backuppage.state.BackupScopeUi
import io.legado.app.ui2.backuppage.state.BackupScopeUi.Companion.KEY_BOOKS
import io.legado.app.ui2.backuppage.state.BackupScopeUi.Companion.KEY_COVERS
import io.legado.app.ui2.backuppage.state.BackupScopeUi.Companion.KEY_MARKS
import io.legado.app.ui2.backuppage.state.BackupScopeUi.Companion.KEY_PROGRESS
import io.legado.app.ui2.backuppage.state.BackupScopeUi.Companion.KEY_SETTINGS
import io.legado.app.ui2.backuppage.state.BackupScopeUi.Companion.KEY_SOURCES
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 备份范围六开关列表：行内不改草稿，点按经 [onToggle] 回传稳定键名，
 * 取值 / 计数 / 全空禁发由上层处理；颜色全取 [LocalSkin.current]。
 */
@Composable
fun BackupScopeList(
    scope: BackupScopeUi,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = listOf(
        RowSpec(KEY_BOOKS, "书架书籍", "书籍条目与简介", scope.books),
        RowSpec(KEY_PROGRESS, "阅读进度", "已读位置与章节", scope.progress),
        RowSpec(KEY_MARKS, "书签标注", "书签、批注与划线", scope.marks),
        RowSpec(KEY_SETTINGS, "阅读设置", "字体、排版与偏好", scope.settings),
        RowSpec(KEY_SOURCES, "书源规则", "书源与替换规则", scope.sources),
        RowSpec(KEY_COVERS, "书籍封面", "本地封面缓存", scope.covers),
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { row -> ScopeRow(row = row, onToggle = { onToggle(row.key) }) }
    }
}

/** 单行规格：稳定键、主副文案、当前开关态；不持 Compose 上下文。 */
private data class RowSpec(val key: String, val title: String, val subtitle: String, val on: Boolean)

@Composable
private fun ScopeRow(row: RowSpec, onToggle: () -> Unit) {
    val spec = LocalSkin.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(row.title, style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp))
            BasicText(row.subtitle, style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp))
        }
        ScopeToggle(on = row.on, onClick = onToggle)
    }
}

/** 自绘开关：轨道随态变色，knob 以弹簧位移在两端滑动。 */
@Composable
private fun ScopeToggle(on: Boolean, onClick: () -> Unit) {
    val spec = LocalSkin.current
    val density = LocalDensity.current
    val travelPx = with(density) { (TRACK_W - KNOB_DP - PAD_DP).dp.toPx() }
    val knobOffset by animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = spring(stiffness = spec.motion.springStiffness, dampingRatio = spec.motion.springDamping),
        label = "backup-scope-knob",
    )
    Box(
        Modifier
            .size(TRACK_W.dp, TRACK_H.dp)
            .background(
                color = if (on) Color(spec.palette.accent) else Color(spec.palette.paperSunken),
                shape = RoundedCornerShape(TRACK_H.dp / 2),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(horizontal = PAD_DP.dp)
                .graphicsLayer { translationX = knobOffset * travelPx }
                .size(KNOB_DP.dp)
                .background(Color(spec.palette.gold1), CircleShape),
        )
    }
}

private const val TRACK_W = 46
private const val TRACK_H = 26
private const val KNOB_DP = 20
private const val PAD_DP = 3
