package io.legado.app.help.asset

import android.content.Context
import io.legado.app.core.data.source.AssetSource
import java.io.InputStream

/**
 * [AssetSource] 的 Android 宿主实现：从 Application 级 [android.content.res.AssetManager]
 * 读内置资产，供 core 装配层按路径取字节 / 判定在场 / 按前缀枚举清单。
 *
 * 装配参照：取上下文用 applicationContext，避免持有 Activity；平台类型只活在本件，
 * 不泄漏进 core 接缝。全程 runCatching：资产异常不外抛，读不到返 null / false / -1 /
 * 空表，由上层走兜底路径（缺数据不崩口径，对齐 [AssetSource] 其余实现）。
 */
internal class AndroidAssetSource(context: Context) : AssetSource {

    private val assets = context.applicationContext.assets

    override fun open(path: String): InputStream? = runCatching {
        assets.open(path)
    }.getOrNull()

    override fun exists(path: String): Boolean = runCatching {
        // 在场判定以能打开流为准：目录 / 缺件 open 抛异常即落空，不向上穿透。
        assets.open(path).use { true }
    }.getOrDefault(false)

    override fun bytes(path: String): Long = runCatching {
        // 内置子集走流内 available 即全长；压缩资产不用 openFd（参照 AndroidFontSource 口径）。
        assets.open(path).use { it.available().toLong() }
    }.getOrNull() ?: -1L
}
