package io.legado.app.ui.components.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 全局「减少动效」开关（D-4 单点注入）。
 *
 * 为什么需要 Local：此前系统 reduce-motion 判定散落在壳根 [MainActivity] 与书架
 * `ShelfMotionGate` 两处 helper，其他 Compose 屏 / 弹窗不显式取 helper 就不会跟随系统
 * 「移除动画」。壳根在 [androidx.compose.runtime.CompositionLocalProvider] 注入一次
 * （系统档 OR 皮肤 reduced 档），组件经 [rememberReduceMotion] 读取，不再逐弹簧透传布尔。
 *
 * 缺省 false：未提供层级（预览 / 单测）保留动效，不静默永久关动画。
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** 组合期读取当前减少动效档。 */
@Composable
fun rememberReduceMotion(): Boolean = LocalReduceMotion.current
