package io.legado.app.port

/**
 * [io.legado.app.core.port.BenchSuitePort] 调用方改造点登记（FU-504）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径复核
 * （R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类名与旧 bench 编排件
 * 类名；消费方只经端口取 [io.legado.app.core.port.BenchItem] 清单，单项 FAILED 一并上报。
 *
 * 清单来源：2026-12-05 基线 `grep -n "fun run(): BenchReport\\|FRAME_BUDGET_MS\\|COLD_BUDGET_MS"
 * app/src/test --include=*.kt`；条目路径相对仓库根，行号为基线命中行。
 */
object BenchSuitePortCallSite {

    /** 一条调用点登记。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单；按气泡热路径 → 翻页帧 → 组件动画 → 搜索排序顺序登记。 */
    val sites: List<Site> = listOf(
        Site(
            location = "app/src/test/java/io/legado/app/help/bubble/BubbleBenchmarkTest.kt:52",
            consumes = "io.legado.app.core.port.BenchSuitePort",
            legacyConcrete = "BubbleBenchmarkTest 冷 / 热路径独立计时与 COLD/WARM_BUDGET_MS 断言",
            note = "气泡热路径专项；接入后单项失败归集为 FAILED，不拖垮其余专项计时。",
        ),
        Site(
            location = "app/src/test/java/io/legado/app/ui/book/read/ink/InkBudgetBenchmarkTest.kt:29",
            consumes = "io.legado.app.core.port.BenchSuitePort",
            legacyConcrete = "InkBudgetBenchmarkTest 翻页帧 / 气泡热路径对照 InkTokens 预算断言",
            note = "翻页帧 16ms 预算专项；预算常量归 InkTokens，端口不补第二套阈值。",
        ),
        Site(
            location = "app/src/test/java/io/legado/app/ui/components/ComponentBenchmark.kt:33",
            consumes = "io.legado.app.core.port.BenchSuitePort",
            legacyConcrete = "ComponentBenchmark.run(): BenchReport 组件动画 / 模型层编排",
            note = "组件动画专项；清单按注册序稳定排出，调用方不得静默剔除 FAILED 项。",
        ),
        Site(
            location = "app/src/test/java/io/legado/app/ui/main/search/SearchBenchmark.kt:44",
            consumes = "io.legado.app.core.port.BenchSuitePort",
            legacyConcrete = "SearchBenchmark.run(): SearchBenchReport 排序 / 高亮 / 过渡编排",
            note = "搜索模型阶段专项；计时字段统一毫秒口径，纳秒差值须换算后回传。",
        ),
    )
}
