package io.legado.app.help.audio.sound

import android.content.Context

/**
 * [SoundAssetResolver] 的 Android 实现：按资源名在 raw 资源表解析。
 *
 * 在位判定只看资源 id 是否非 0；解析不到即报缺失（[SoundAssetStatus.MISSING]），
 * 不抛异常、不记分散日志（验收判据 8：缺资产静默降级）。
 */
class AndroidSoundAssetResolver(context: Context) : SoundAssetResolver {

    private val appContext = context.applicationContext

    override fun rawResourceExists(rawName: String): Boolean =
        appContext.resources.getIdentifier(rawName, "raw", appContext.packageName) != 0
}
