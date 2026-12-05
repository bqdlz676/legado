package io.legado.app.port

import android.content.Context
import io.legado.app.core.port.BookSamplePort
import io.legado.app.core.port.SampleRef

/**
 * [BookSamplePort] 的唯一生产实现：桥到随包 `assets/books/` 内的内置古籍样本。
 *
 * 为什么放在 app 层：本类是全仓唯一允许触碰平台 `assets` 句柄的样本端口实现；core 侧
 * 功能器官只依赖 [BookSamplePort] 接口，不接触 assets / filesDir 等平台标识（R4：调用方
 * grep 不到实现类名）。
 *
 * 被调用既有 API 回源（grep 命中行，禁止编造方法名）：
 *  - `assets.list(dir)` 列举内置书目目录：
 *    `app/src/main/java/io/legado/app/help/DefaultData.kt:93`
 *    `val names = appCtx.assets.list("books") ?: emptyArray()`
 *  - 仅取 `.txt` 样本条目：
 *    `app/src/main/java/io/legado/app/help/DefaultData.kt:95`
 *    `if (!n.endsWith(".txt")) continue`
 *  - `assets.open(path)` 打开样本读取流：
 *    `app/src/main/java/io/legado/app/help/DefaultData.kt:98`
 *    `appCtx.assets.open("books/$n").use { ins ->`
 *  - 按流读字节：
 *    `app/src/main/java/io/legado/app/service/ExportBookService.kt:922`
 *    `appCtx.assets.open("epub/fonts.css").readBytes(),`
 *
 * 失败口径：列举 / 打开 / 读字节任一环节失败，在实现内收敛为显式失败态空列表，不外抛；
 * 兜底条目均带 [SampleRef.fallback] = `true`，与契约「首启无网走内置样本」对齐。
 */
class BookSamplePortAdapter(context: Context) : BookSamplePort {

    private val assets = context.assets

    override fun samples(): List<SampleRef> = runCatching {
        val names = assets.list("books") ?: emptyArray()
        names.filter { it.endsWith(".txt") }.map { name ->
            val bytes = assets.open("books/$name").use { it.readBytes() }
            SampleRef(
                id = name,
                title = name.removeSuffix(".txt"),
                bytes = bytes,
                fallback = true,
            )
        }
    }.getOrDefault(emptyList())
}
