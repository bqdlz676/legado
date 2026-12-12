package io.legado.app.ui.map.globe.astro.ui.cosmo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * 道相三挂件的四态（悬停 / 按下 / 空闲 / 禁用）与降级静态档共用的一套极小状态件。
 *
 * 为什么抽出来而不是三件各写一遍：三挂件必须“三态各有可见差异”，若各写一套，
 * 差异会各不相同，观感一致性就没法验；状态判定本身是纯函数 [phaseOf]，可脱离 Compose 单测，
 * 这也是验收要求“三态可断言”唯一能在纯 JVM 里断言的部分。
 *
 * 为什么按下态取 DISABLED 之外的最低透明度而不是换色：颜色只许引 token（§4.3），
 * 换色意味着新增 token；用同一 token 的 alpha 表意，既不破 token 纪律，又能在暗底上看出按压反馈。
 */
enum class CosmoWidgetPhase {
    IDLE,
    HOVER,
    PRESSED,
    DISABLED,
}

/** 各态的可见差异（alpha 乘子）；禁用态同时不响应任何手势。 */
internal object CosmoPhaseVisual {
    const val ALPHA_IDLE: Float = 1f
    const val ALPHA_HOVER: Float = 1f
    const val ALPHA_PRESSED: Float = 0.86f
    const val ALPHA_DISABLED: Float = 0.38f

    /** 悬停时辉光半径放大比例：只在有辉光的件上生效（节气盘），别处无辉光即无差。 */
    const val HOVER_GLOW_SCALE: Float = 1.08f

    fun alphaOf(phase: CosmoWidgetPhase): Float = when (phase) {
        CosmoWidgetPhase.IDLE -> ALPHA_IDLE
        CosmoWidgetPhase.HOVER -> ALPHA_HOVER
        CosmoWidgetPhase.PRESSED -> ALPHA_PRESSED
        CosmoWidgetPhase.DISABLED -> ALPHA_DISABLED
    }

    /** 三态是否两两可区分（验收判据的可计算形式）。 */
    fun isDistinguishable(): Boolean {
        val values = CosmoWidgetPhase.entries.map { alphaOf(it) }
        return values.toSet().size >= 3
    }
}

/**
 * 纯函数状态判定：禁用优先于一切（禁用手势后不该再出现按下 / 悬停态）。
 * 按下优先于悬停：按压是更短促、更需要即时反馈的意图。
 */
fun phaseOf(enabled: Boolean, pressed: Boolean, hovered: Boolean): CosmoWidgetPhase = when {
    !enabled -> CosmoWidgetPhase.DISABLED
    pressed -> CosmoWidgetPhase.PRESSED
    hovered -> CosmoWidgetPhase.HOVER
    else -> CosmoWidgetPhase.IDLE
}

/** 把交互源接成挂件四态；禁用时仍然返回 DISABLED，不依赖手势是否被挂上。 */
@Composable
internal fun rememberCosmoPhase(
    enabled: Boolean,
    source: MutableInteractionSource,
): CosmoWidgetPhase {
    val pressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    return phaseOf(enabled, pressed, hovered)
}

/** 读屏可念的态名：三态必须有语义差异，否则视障用户只能靠猜（辅助功能要求）。 */
internal fun CosmoWidgetPhase.textOf(): String = when (this) {
    CosmoWidgetPhase.IDLE -> "可操作"
    CosmoWidgetPhase.HOVER -> "悬停"
    CosmoWidgetPhase.PRESSED -> "按下"
    CosmoWidgetPhase.DISABLED -> "不可操作"
}

/** 建一个只在本件内复用的交互源（避免挂件之间互相点亮）。 */
@Composable
internal fun rememberCosmoInteraction(): MutableInteractionSource = remember { MutableInteractionSource() }

/**
 * 交互修饰：悬停 + 可选点击。enabled=false 时两者都不挂，手势直接穿透，
 * 这样“禁用态不响应点击”是结构保证而非靠回调里判空——回调判空仍会吃掉点击事件。
 */
@Composable
internal fun Modifier.cosmoInteractive(
    source: MutableInteractionSource,
    enabled: Boolean,
    onClick: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    val hovered = this.hoverable(source)
    return if (onClick == null) hovered else hovered.clickable(
        interactionSource = source,
        indication = null,
        onClick = onClick,
    )
}
