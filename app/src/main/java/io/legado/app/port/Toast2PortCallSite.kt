package io.legado.app.port

/**
 * [io.legado.app.core.port.Toast2Port] 调用方改造点登记（FU-204）。
 *
 * 口径（R3）：本件不改既有文件，只登记「当前直调平台 Toast、日后应改走端口」的位置，
 * 供主控逐路径复核（R7）。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 * 验收（R4）：接线完成后调用方目录 grep 不到适配器类名；`grep -rn "Toast.makeText" app/src`
 * 只出现在端口实现类一处。
 */
object Toast2PortCallSite {

    /** 一条待改造点。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 待接线调用点清单。 */
    val sites: List<Site> = listOf(
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:289",
            consumes = "io.legado.app.core.port.Toast2Port",
            legacyConcrete = "Toast.makeText(this@InkReadActivity, ..., Toast.LENGTH_SHORT).show()",
            note = "生字本加入反馈；同文 500ms 内重复调用由端口去重压住。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:114",
            consumes = "io.legado.app.core.port.Toast2Port",
            legacyConcrete = "Toast.makeText(this, \"先打开一本书\", Toast.LENGTH_SHORT).show()",
            note = "未打开书籍的拦截提示；空白消息不投递平台。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:125",
            consumes = "io.legado.app.core.port.Toast2Port",
            legacyConcrete = "Toast.makeText(this@RelationActivity, ..., Toast.LENGTH_LONG)",
            note = "书源书正文未落盘的长提示；时长档位由接线层从 ms 映射。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:158",
            consumes = "io.legado.app.core.port.Toast2Port",
            legacyConcrete = "Toast.makeText(this@RelationActivity, ...)",
            note = "未抽到稳定人名的反馈；去重窗口径同 FU-204 500ms。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/utils/ToastUtils.kt:48",
            consumes = "io.legado.app.core.port.Toast2Port",
            legacyConcrete = "Toast.makeText(this, message, Toast.LENGTH_SHORT)（toastLegacy）",
            note = "既有扩展封装；接线后平台投递只保留在端口适配器一处，扩展件改调端口。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/utils/ToastUtils.kt:70",
            consumes = "io.legado.app.core.port.Toast2Port",
            legacyConcrete = "Toast.makeText(this, message, Toast.LENGTH_LONG)（toastLegacy）",
            note = "长时提示封装；同上，平台 makeText 收口到适配器。",
        ),
    )
}
