package io.legado.app.port

import io.legado.app.core.port.BenchItem
import io.legado.app.core.port.BenchItemStatus
import io.legado.app.core.port.BenchSuitePort

/**
 * [BenchSuitePort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做六项专项的逐项独立计时与结果归集，不重写任何被调 bench 的预算阈值 /
 * 不掉帧判据（R3）。被调既有件锚点（开写前 grep 命中的真实件）：
 *  - `app/src/test/java/io/legado/app/help/bubble/BubbleBenchmarkTest.kt:25`
 *    `const val COLD_BUDGET_MS = 300L` —— 气泡冷路径既有预算常量。
 *  - `app/src/test/java/io/legado/app/ui/book/read/ink/InkBudgetBenchmarkTest.kt:29`
 *    翻页帧耗时对照 `InkTokens.FRAME_BUDGET_MS`（16ms）既有帧预算断言。
 *  - `app/src/test/java/io/legado/app/ui/components/ComponentBenchmark.kt:33`
 *    `fun run(): BenchReport` —— 组件动画 / 模型层既有 bench 编排件。
 *  - `app/src/test/java/io/legado/app/ui/main/search/SearchBenchmark.kt:44`
 *    `fun run(): SearchBenchReport` —— 搜索排序 / 高亮既有 bench 编排件。
 *
 * 隔离口径：每条专项独立 `try / catch`，单项抛错只把该项记为 [BenchItemStatus.FAILED]
 * 并留痕原因，其余单项照常跑完收录；禁止一条失败中断整套清单。计时以 `System.nanoTime()`
 * 差值换算毫秒回传，字段口径见 [BenchItem.elapsedMs]。
 *
 * 〔未命中显式失败〕六项专项的生产装配槽位尚无先例挂接：本适配器不冒充整套 bench 已接线，
 * [suiteWired] 显式为 `false`；[tasks] 为空时 [run] 返回空清单，不崩、不伪造耗时样本。
 * 后续接线单把既有 bench 件逐项登记进 [tasks] 即可，本类不自造 bench 算法。
 */
class BenchSuitePortAdapter(
    private val tasks: List<BenchTask> = emptyList(),
) : BenchSuitePort {

    /** 整套专项是否已接通真实 bench 件；未接通显式为 `false`（TODO(R3)）。 */
    val suiteWired: Boolean = false

    /** 已登记专项数；供装配层留痕，空表表示尚未挂接。 */
    val registeredTaskCount: Int get() = tasks.size

    override fun run(): List<BenchItem> {
        return tasks.map { task ->
            val startNano = System.nanoTime()
            try {
                task.block()
                val elapsedMs = (System.nanoTime() - startNano) / 1_000_000.0
                BenchItem(
                    id = task.id,
                    label = task.label,
                    elapsedMs = elapsedMs,
                    status = BenchItemStatus.OK,
                )
            } catch (t: Throwable) {
                val elapsedMs = (System.nanoTime() - startNano) / 1_000_000.0
                BenchItem(
                    id = task.id,
                    label = task.label,
                    elapsedMs = elapsedMs,
                    status = BenchItemStatus.FAILED,
                    errorMessage = t.message ?: t.javaClass.simpleName,
                )
            }
        }
    }
}

/**
 * 一条专项 bench 登记项（装配层把既有 bench 件按序登记进来）。
 *
 * @param id 单项稳定标识，跨次运行不变。
 * @param label 单项人类可读名。
 * @param block 单项执行体；抛错由适配器归集为 FAILED，不向上穿透。
 */
data class BenchTask(
    val id: String,
    val label: String,
    val block: () -> Unit,
)
