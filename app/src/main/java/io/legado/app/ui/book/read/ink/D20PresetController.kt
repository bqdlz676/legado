package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * D20 主题 · 组合层状态与色板（X63）。
 *
 * 〔分层〕[D20ThemePreset] 是纯数据 Long 色值（可进 JVM 单测算对比度）；本件把预设翻译成
 * Compose [Color] 色板 [D20Palette]，经 [LocalD20Palette] 向下游底栏 / 提示行 / 文字面广播；
 * 控制器 [D20PresetController] 持有当前预设，选择即回写偏好键，重进 App 保持。
 *
 * 〔单源口径〕控制器是 object 单例（对照 `InkSoundPool.currentMode` 模式）：面板、底栏、渲染
 * 都订阅同一位当前预设，不各自缓存第二份；持久化走 [D20PresetPrefStore] 单键。
 *
 * 〔表面色派生〕底栏 / 顶栏 / 面板的表面色不另立第四套值：亮档纸色朝墨色压暗 8%，
 * 暗档纸色朝暖白提亮 6%，保证栏面与纸面同色系、不出现割裂色块；分隔线取墨色 8%。
 */

/** 解析后的可绘制色板（Compose 侧，全部由当前预设派生）。 */
@Stable
data class D20Palette(
    /** 页面 / 壳背景纸色。 */
    val paper: Color,
    /** 正文墨色。 */
    val ink: Color,
    /** 金饰（描边 / 金线 / 辉光）。 */
    val gold: Color,
    /** 次阶文字。 */
    val muted: Color,
    /** 栏 / 面板表面色（纸色同色系派生）。 */
    val surface: Color,
    /** 细分隔线（墨色 8%）。 */
    val divider: Color,
    /** 是否深色档。 */
    val isDark: Boolean,
)

/** 预设 → 组合色板；表面色按同色系派生，分隔线取墨色 8%。 */
fun D20ThemePreset.toPalette(): D20Palette {
    val paperColor = Color(paper)
    val inkColor = Color(ink)
    // 暗档表面朝本预设夜墨（暖白）提亮 6%；亮档朝墨压暗 8%。提亮目标取预设墨色本身，
    // 不再手挑夜读浅字 hex，避免表面色与正文墨色分成两套夜色。
    val surfaceLong = if (isDark) {
        blendLong(paper, ink, 0.06f)
    } else {
        blendLong(paper, ink, 0.08f)
    }
    return D20Palette(
        paper = paperColor,
        ink = inkColor,
        gold = Color(gold),
        muted = Color(muted),
        surface = Color(surfaceLong),
        divider = inkColor.copy(alpha = 0.08f),
        isDark = isDark,
    )
}

/** 控制器单例：持有当前预设，[select] 即时切换并落盘偏好键。 */
@Stable
object D20PresetController {

    var current: D20ThemePreset by mutableStateOf(
        D20ThemePresets.byId(D20PresetPrefStore.readPresetId()),
    )
        private set

    /** 选择预设：同预设冗余调用幂等空操作；新预设即时更新状态并回写偏好键。 */
    fun select(preset: D20ThemePreset) {
        if (preset == current) return
        current = preset
        D20PresetPrefStore.writePresetId(preset.id)
    }
}

/** 记住当前预设色板；壳层提供给 local，下游栏 / 文字面只读本 local，不各自缓存第二份颜色。 */
@Composable
fun rememberD20Palette(): D20Palette = D20PresetController.current.toPalette()

/**
 * 向下游广播当前色板；默认值是默认预设色板（壳未提供控制器时也不出空色）。
 */
val LocalD20Palette = compositionLocalOf { D20ThemePresets.DEFAULT.toPalette() }

/** 两色 Long 按 t 线性混合（逐通道，夹 0..255）；t=0 取 base，t=1 取 target。 */
private fun blendLong(base: Long, target: Long, t: Float): Long {
    val tb = t.coerceIn(0f, 1f)
    val a = (base ushr 24 and 0xFF)
    val channels = LongArray(3)
    for (i in 0..2) {
        val shift = 16 - i * 8
        val bc = (base ushr shift and 0xFF).toFloat()
        val tc = (target ushr shift and 0xFF).toFloat()
        channels[i] = (bc + (tc - bc) * tb).toInt().toLong()
    }
    return (a shl 24) or (channels[0] shl 16) or (channels[1] shl 8) or channels[2]
}
