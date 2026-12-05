package io.legado.app.ui.map.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.SpeakerMode
import io.legado.app.ui.map.host.SpeakerState

/**
 * FU-704 喇叭三态持久化视觉层（乙-7 人物与沙盘，挂载沙盘页 / 设置页）。
 *
 * 〔三态〕[SpeakerMode.ON] 开 / [SpeakerMode.MUTED] 静音 / [SpeakerMode.FOLLOW_SYSTEM]
 * 跟随系统；模式持久化由 host 侧 `SpeakerStateStore` 收口，本件只读 [SpeakerState]。
 * 〔显式优先〕用户显式选择后，系统音量变化**不得覆盖**该选择；方案以
 * [SpeakerPlan.overrideLocked] 回读锁定口径，未显式跟随系统时不锁定。
 *
 * 〔边界〕本件不直连 SoundPool、不触 SharedPreferences；播放应用与持久化归装配层。
 */

/** FU-704 喇叭三态视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object SpeakerStateVisualPlan {

    /** 三态排布顺序。 */
    val MODE_ORDER: List<SpeakerMode> = listOf(SpeakerMode.ON, SpeakerMode.MUTED, SpeakerMode.FOLLOW_SYSTEM)

    /** 开态图标（F-32：🔊）。 */
    const val GLYPH_ON: String = "🔊"

    /** 静音态图标（F-32：🔈）。 */
    const val GLYPH_MUTED: String = "🔈"

    /** 跟随系统态图标（F-32：🔇）。 */
    const val GLYPH_FOLLOW: String = "🔇"

    /** 单态入口视图模型（不可变）。 */
    data class SpeakerEntry(
        val mode: SpeakerMode,
        val label: String,
        val glyph: String,
        val active: Boolean,
    )

    /** 喇叭排布决策（不可变）。 */
    data class SpeakerPlan(
        val activeMode: SpeakerMode,
        val activeLabel: String,
        val entries: List<SpeakerEntry>,
        val explicit: Boolean,
        val systemVolume: Float?,
        val persisted: Boolean,
        val overrideLocked: Boolean,
        val errorMessage: String?,
    )

    /** 由 host 不可变快照推导三态排布。 */
    fun plan(state: SpeakerState): SpeakerPlan {
        val entries = entries(state)
        return SpeakerPlan(
            activeMode = state.mode,
            activeLabel = label(state.mode),
            entries = entries,
            explicit = state.explicit,
            systemVolume = state.systemVolume,
            persisted = state.persisted,
            overrideLocked = overrideLocked(state),
            errorMessage = null,
        )
    }

    /** 三态入口；顺序固定 [MODE_ORDER]，激活行命中当前模式。 */
    fun entries(state: SpeakerState): List<SpeakerEntry> =
        MODE_ORDER.map { mode ->
            SpeakerEntry(
                mode = mode,
                label = label(mode),
                glyph = glyph(mode),
                active = state.mode == mode,
            )
        }

    /** 模式中文标签。 */
    fun label(mode: SpeakerMode): String = when (mode) {
        SpeakerMode.ON -> "开"
        SpeakerMode.MUTED -> "静音"
        SpeakerMode.FOLLOW_SYSTEM -> "跟随系统"
    }

    /** 模式图标。 */
    fun glyph(mode: SpeakerMode): String = when (mode) {
        SpeakerMode.ON -> GLYPH_ON
        SpeakerMode.MUTED -> GLYPH_MUTED
        SpeakerMode.FOLLOW_SYSTEM -> GLYPH_FOLLOW
    }

    /** 显式优先锁定：显式选择已生效时，系统音量变化不覆盖已选模式。 */
    fun overrideLocked(state: SpeakerState): Boolean = state.explicit

    /** 激活入口回读。 */
    fun activeEntry(plan: SpeakerPlan): SpeakerEntry =
        plan.entries.first { it.mode == plan.activeMode }
}

/**
 * FU-704 喇叭三态 Composable。
 *
 * @param state host 侧不可变快照。
 * @param onSelect 切换模式意图回调；持久化与音量应用归装配层。
 */
@Composable
fun SpeakerStateView(
    state: SpeakerState,
    modifier: Modifier = Modifier,
    onSelect: (SpeakerMode) -> Unit = {},
) {
    val plan = SpeakerStateVisualPlan.plan(state)
    Column(modifier = modifier.fillMaxWidth()) {
        plan.entries.forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(entry.mode) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                BasicText(text = entry.glyph)
                BasicText(
                    text = "　${entry.label}" + if (entry.active) " ·" else "",
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
