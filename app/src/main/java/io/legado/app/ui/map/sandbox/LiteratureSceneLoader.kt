package io.legado.app.ui.map.sandbox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.legado.app.help.ExternalAssetResolver

/**
 * 名著场景资产装载薄适配（Android 侧，ui/map/sandbox 独占）。
 *
 * 纯 JVM 解析在 [SandboxSkeleton]；本类只负责开流 / 解码。缺件、解析失败、解码异常一律返 null，
 * 不抛给 Compose 层（GAP-P0-20261218-03 小单1：json 缺件/解析失败返 null 不崩；本链路只读内置
 * assets / 外置解包目录，不发网络请求，无网不白屏）。
 */
object LiteratureSceneLoader {

    /** 默认书景 key：未显式指定书景时回落大观园；其余书景经 [LiteratureBookCatalog] 登记后按 key 装载。 */
    const val DEFAULT_BOOK_KEY: String = "honglou"

    /** 装载场景；文件缺失 / 解析失败 / 任何异常 → null，调用方回落既有战役沙盘路径。 */
    fun load(context: Context, bookKey: String): LiteratureScene? =
        runCatching {
            val stream = ExternalAssetResolver.open(
                context,
                LiteratureSceneAdapter.sceneAssetPath(bookKey),
            ) ?: return@runCatching null
            SandboxSkeleton.load(stream, bookKey)
        }.getOrNull()

    /** 解码贴片位图；patchRef 为空 / 缺件 / 解码失败 → null，渲染层画占位槽不崩。 */
    fun patchBitmap(context: Context, patchRef: String?): Bitmap? {
        val path = LiteratureSceneAdapter.patchAssetPath(patchRef) ?: return null
        return runCatching {
            ExternalAssetResolver.open(context, path)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
}
