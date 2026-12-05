package io.legado.app.port

/**
 * [io.legado.app.core.port.BenchPort] 调用方改造点登记（FU-132）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径复核
 * （R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类名；消费方只经端口
 * 取 [io.legado.app.core.port.BenchResult]，基准未就位时按缺失态显式标注，不拿 0.0 打分。
 *
 * 清单来源：2026-12-05 基线 `grep -rn "wenFeng_benchmark" docs app/src --include=*.kt
 * --include=*.md`；基准实体文件尚未落盘，下列调用面均为待接线槽位。
 */
object BenchPortCallSite {

    /** 一条调用点登记。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单。 */
    val sites: List<Site> = listOf(
        Site(
            location = "书详情 / 单本文风测算入口（待接线，无既有生产调用面）",
            consumes = "io.legado.app.core.port.BenchPort",
            legacyConcrete = "无：基准 JSON（assets/wenFeng_benchmark.json）未就位，现无直连测算件",
            note = "基准常量只由装配层从 wenFeng_benchmark 读取，禁调用侧重算；缺失态结果须标注「基准未就位」。",
        ),
        Site(
            location = "导入新书单本现跑路径（待接线，规格见 docs/交接-语料R2.md:73）",
            consumes = "io.legado.app.core.port.BenchPort",
            legacyConcrete = "无：单本现跑不触发 100 部重跑，测算出口尚未挂接",
            note = "导入新书只跑单本比对；特征项口径（句长 / 虚词 / 用典 / 格律 / 韵脚 / 平仄）随基准 JSON 定稿。",
        ),
    )
}
