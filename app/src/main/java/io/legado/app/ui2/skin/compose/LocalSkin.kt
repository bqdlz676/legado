package io.legado.app.ui2.skin.compose

import androidx.compose.runtime.staticCompositionLocalOf
import io.legado.app.ui2.skin.spec.SkinRegistry

/**
 * 当前皮肤的 CompositionLocal。缺省回落到 [SkinRegistry.default]（绢帛墨金），
 * 未提供 skin 时不抛异常、不崩；组件一律经 `LocalSkin.current` 取色，禁止硬编码。
 */
val LocalSkin = staticCompositionLocalOf { SkinRegistry.default }
