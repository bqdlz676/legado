package io.legado.app.help.data

import android.content.Context
import io.legado.app.core.data.source.AssetSource
import java.io.InputStream

/**
 * 内置资产源：APK 里的 `assets/` 目录。
 *
 * 为什么单独成件：数据包层（`PackAssetSource`）要求「包优先、内置回落」两段式，
 * 内置这一段必须能被替换（单测注入假源、未来可换成「外置 sd 卡预置库」），
 * 所以不直接到处调 `context.assets`，而是先落成接缝实现。
 *
 * 缺件口径：不抛异常，一律返 null / false / -1，让上层走「需要下载」而不是崩。
 */
class BuiltinAssetSource(private val context: Context) : AssetSource {

    private val assets get() = context.applicationContext.assets

    override fun open(path: String): InputStream? = runCatching {
        assets.open(path)
    }.getOrNull()

    override fun exists(path: String): Boolean = runCatching {
        // assets 没有 exists；用 open 探测后立刻关流，避免句柄泄漏。
        assets.open(path).use { true }
    }.getOrDefault(false)

    override fun bytes(path: String): Long = runCatching {
        assets.openFd(path).use { it.length }
    }.getOrDefault(-1L)
}
