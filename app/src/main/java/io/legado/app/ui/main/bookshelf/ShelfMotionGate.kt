package io.legado.app.ui.main.bookshelf

import androidx.compose.runtime.Composable
import io.legado.app.ui.components.motion.rememberReduceMotion

/**
 * S-10 · 书架减少动效闸（D-4 收口后）。
 *
 * 〔口径变更〕系统档 + 皮肤 reduced 档的取或判定已上收到壳根 `LocalReduceMotion` 单点注入；
 * 本 helper 只转发 Local，不再在书架组合内重复读 `Settings.Global` 与 `LocalSkin`，
 * 避免两处判定漂移。调用方签名不变。
 */
@Composable
internal fun rememberShelfReduceMotion(): Boolean = rememberReduceMotion()
