package io.legado.app.port

/**
 * [io.legado.app.core.port.ImageExport2Port] 待改造调用点登记册（FU-221）。
 *
 * 口径（R3）：本件只登记「当前直调平台编码 API 出图、日后应改走端口」的位置，本轮不
 * 迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自仓内
 * 真实 grep 命中行，不虚构文件或行号。FU-257：分享卡 PNG 复用本端口，禁止另建一套导出。
 */
object ImageExport2PortCallSite {

    /** 一条待改造点：[file] 相对路径，[line] 现状行号，[before] 现状写法，[after] 目标写法。 */
    data class Entry(
        val file: String,
        val line: Int,
        val before: String,
        val after: String,
    )

    /** 全部待改造点；新增点追加到表尾，不删除历史登记。 */
    val entries: List<Entry> = listOf(
        Entry(
            file = "app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt",
            line = 1309,
            before = "if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {",
            after = "// PNG 编码改走 imageExport2Port.exportPng(raster)，产物字节由端口给出",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt",
            line = 1312,
            before = "val bytes = output.toByteArray()",
            after = "// 端口只产内存字节，不落盘；落盘 / 缓存由调用方负责",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/utils/SvgUtils.kt",
            line = 68,
            before = "val svg = SVG.getFromInputStream(inputStream)",
            after = "// 既有仅为 SVG 解码；exportSvg 矢量编码器落地后再登记对向调用点",
        ),
    )
}
