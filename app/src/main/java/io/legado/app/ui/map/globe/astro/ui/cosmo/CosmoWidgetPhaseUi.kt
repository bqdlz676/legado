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
import io.legado.app.ui.map.globe.astro.cosmo.CosmoWidgetPhase
import io.legado.app.ui.map.globe.astro.cosmo.alphaOf
import io.legado.app.ui.map.globe.astro.cosmo.phaseOf
import io.legado.app.ui.map.globe.astro.cosmo.textOf

/**
 * 三挂件四态的 Compose 侧接线（判定逻辑与 alpha 表在 cosmo 包，纯 JVM 可测；这里只负责读交互源）。
 *
 * 为什么拆两层：`phaseOf` 可用单测断言，`collectIs*AsState` 不行。把能测的部分移出 Compose，
 * 验收时才有可跑的证据，而不是“我看着像对的”。
 */

/** 把交互源接成挂件四态；禁用时仍返回 DISABLED，不依赖手势是否被挂上。 */
@Composable
internal fun rememberCosmoPhase(
    enabled: Boolean,
    source: MutableInteractionSource,
): CosmoWidgetPhase {
    val pressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    return phaseOf(enabled, pressed, hovered)
}

/** 建一个只在本件内复用的交互源（避免三挂件之间互相点亮）。 */
@Composable
internal fun rememberCosmoInteraction(): MutableInteractionSource = remember { MutableInteractionSource() }

/** 当前态的 alpha 乘子；挂件统一从这里取，禁止各处自算。 */
internal fun CosmoWidgetPhase.alpha(): Float = alphaOf(this)

/** 当前态的读屏标签。 */
internal fun CosmoWidgetPhase.label(): String = textOf(this)

/**
 * 交互修饰：悬停 + 可选点击。enabled=false 时两者都不挂，手势直接穿透——
 * “禁用态不响应点击”是结构保证，而不是回调里判空；判空仍会吃掉点击事件，下层就收不到了。
 */
@Composable
internal fun Modifier.cosmoInteractive(
    source: MutableInteractionSource,
    enabled: Boolean,
    onClick: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    val hovered = this.hoverable(source)
    return if (onClick == null) {
        hovered
    } else {
        hovered.clickable(
            interactionSource = source,
            indication = null,
            onClick = onClick,
        )
    }
}
