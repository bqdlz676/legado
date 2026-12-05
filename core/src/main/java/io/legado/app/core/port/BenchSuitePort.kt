package io.legado.app.core.port

/**
 * FU-504 六项专项 bench 编排端口（core 纯 JVM 接缝；接口只给方法签名与 KDoc 契约，零实现）。
 *
 * 为什么需要它：翻页帧、气泡热路径、模型排序、组件动画等专项性能此前各自散在 JUnit bench
 * 测试内独立计时；一旦生产编排直调某一具体 bench 件，换实现、打桩空跑、在纯 JVM 单测里
 * 断言「单项失败是否拖垮其余单项」都做不到。本端口把「跑全套专项、拿回各单项独立计时结果」
 * 抽象出去：生产装配接既有 bench 件链，测试装配接内存假实现，调用方只认 [BenchSuitePort]
 * 接口，不持有任何具体 bench 实现类名（R4）。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做编排入口，禁重写被调计时 / 预算逻辑，R3）：
 *  - `app/src/test/java/io/legado/app/help/bubble/BubbleBenchmarkTest.kt:25`
 *    `const val COLD_BUDGET_MS = 300L` —— 气泡冷路径既有预算常量。
 *  - `app/src/test/java/io/legado/app/ui/book/read/ink/InkBudgetBenchmarkTest.kt:29`
 *    翻页帧耗时断言对照 `InkTokens.FRAME_BUDGET_MS`（16ms）既有帧预算。
 *  - `app/src/test/java/io/legado/app/ui/components/ComponentBenchmark.kt:33`
 *    `fun run(): BenchReport` —— 组件动画 / 模型层既有 bench 编排件。
 *  - `app/src/test/java/io/legado/app/ui/main/search/SearchBenchmark.kt:44`
 *    `fun run(): SearchBenchReport` —— 搜索排序 / 高亮既有 bench 编排件。
 *
 * 边界：
 *  - 六项 bench 各独立计时；单项抛错只记为该单项 [BenchItemStatus.FAILED]，其余单项照常
 *    收录结果，禁止一条失败中断整套清单（测试覆盖此隔离口径）。
 *  - 本层不重算预算阈值 / 不掉帧判据；预算常量归既有 bench 件与 InkTokens 口径，不补第二套。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface BenchSuitePort {

    /**
     * 跑全套专项 bench，返回各单项独立计时结果清单。
     *
     * @return 单项结果清单；顺序按注册序稳定排出。单项失败不影响其余收录，调用方不得静默
     *   剔除 FAILED 项，须把失败项一并上报留痕。
     */
    fun run(): List<BenchItem>
}

/** 单项结果状态：正常出结果 / 单项失败；禁上层另造第三类状态。 */
enum class BenchItemStatus {
    /** 单项正常跑完并给出计时。 */
    OK,

    /** 单项抛错或未出结果；耗时记该单项已跑部分，失败原因入 [BenchItem.errorMessage]。 */
    FAILED,
}

/**
 * 单条 bench 结果（纯 DTO，不携带平台句柄）。
 *
 * 计时口径（接缝类最常见缺陷：把纳秒当毫秒回传）：
 *  - [elapsedMs] 一律为毫秒口径（Double）；实现层内部可用 `System.nanoTime()` 差值换算，
 *    回传前必须 `/ 1_000_000.0`，不得把纳秒 / 微秒原值塞进本字段。
 *  - 区间 `elapsedMs >= 0.0`；失败项已跑耗时如实留痕，不置负值。
 *
 * @param id 单项稳定标识（注册序键，跨次运行不变）。
 * @param label 单项人类可读名。
 * @param elapsedMs 独立计时耗时，毫秒口径，见计时口径说明。
 * @param status 结果状态，见 [BenchItemStatus]。
 * @param errorMessage 失败原因留痕；[BenchItemStatus.OK] 恒为 `null`。
 */
data class BenchItem(
    val id: String,
    val label: String,
    val elapsedMs: Double,
    val status: BenchItemStatus,
    val errorMessage: String? = null,
)
