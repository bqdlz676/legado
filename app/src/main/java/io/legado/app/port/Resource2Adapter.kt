package io.legado.app.port

import android.content.Context
import io.legado.app.core.port.Resource2Port

/**
 * [Resource2Port] 的唯一生产实现：桥到 Android 应用 `assets`（只读打包资源）。
 *
 * 为什么放在 app 层：本类是全仓唯一允许触碰平台资源句柄的端口实现；core 侧功能器官只依赖
 * [Resource2Port] 接口，不接触 `assets` / `filesDir` 等平台标识（R4：调用方 grep 不到
 * 实现类名）。
 *
 * 被调用既有 API 回源（grep 命中行，禁止编造方法名）：
 *  - `assets.open(path)` 打开读取流：
 *    `app/src/main/java/io/legado/app/service/ExportBookService.kt:922`
 *    `appCtx.assets.open("epub/fonts.css").readBytes(),`
 *  - `assets.open(path).use { it.readBytes() }` 按流读字节：
 *    `app/src/main/java/io/legado/app/ui/font/AndroidFontSource.kt:29`
 *    `assets.open(assetPath).use { it.readBytes() }`
 *  - `assets.list(dir)` 列举目录条目：
 *    `app/src/main/java/io/legado/app/ui/font/AndroidFontSource.kt:20`
 *    `assets.list(dir)?.toList().orEmpty()`
 *
 * 说明：`filesDir` 是应用私有目录根，既有用法见
 * `app/src/main/java/io/legado/app/ui/rss/source/manage/RssSourceViewModel.kt:95`
 * `val path = "${context.filesDir}/shareRssSource.json"`；本适配器只读 assets，不向
 * filesDir 写入。所有读取异常在实现内收敛为失败态，不外抛给调用方。
 */
class Resource2Adapter(context: Context) : Resource2Port {

    private val assets = context.assets

    override fun readBytes(path: String): ByteArray? = runCatching {
        assets.open(path).use { it.readBytes() }
    }.getOrNull()

    override fun list(dir: String): List<String> = runCatching {
        assets.list(dir)?.toList().orEmpty()
    }.getOrDefault(emptyList())

    override fun exists(path: String): Boolean = runCatching {
        assets.open(path).use { true }
    }.getOrDefault(false)
}
