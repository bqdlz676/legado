package io.legado.app.core.text.layout.assembly

/**
 * 阶段函数：吃阶段输入，回阶段产出。
 *
 * 为什么是函数注入而不是接口继承：各阶段内核在兄弟包里独立成件，装配器只按槽位
 * 索取一个可调用对象；函数式槽位让单测可以直接塞夹具，不必为每阶段造实现类。
 */
typealias StageHandler = (StageInput) -> StageOutput

/**
 * 阶段输入：初始一页输入 + 流水载体。
 *
 * @property initial 装配入口的原始输入，原样透传给每个阶段，不被改写。
 * @property payload 前序阶段累积的松散键值表；阶段只读载体，产出经 [StageOutput.payload] 回写。
 */
data class StageInput(
    val initial: AssemblyInput,
    val payload: Map<String, Any>,
)

/**
 * 总装装配器：把各排版内核按 [AssemblyStage.declaredOrder] 串成一条可执行流水线。
 *
 * 接线口径：
 * 1. 每个阶段由一个注入函数 [StageHandler] 提供；装配器本身不含任何排版算法。
 * 2. 前一阶段产出的 [StageOutput.payload] 合并进流水载体，作为后一阶段 [StageInput.payload]；
 *    初始载体由 [AssemblyInput] 按 [Keys] 键位种子化。
 * 3. 某阶段未注入函数：记入 [AssemblyReport.skipped]，流水继续，不影响后续阶段。
 * 4. 某阶段抛异常：装配器捕获，记 `failedStage`，降级为「只保留前序成果」，
 *    剩余阶段不再执行并登记为跳过。
 *
 * 为什么用松散 Map 传参（[StageInput.payload] 与 [StageOutput.payload]）：
 * 兄弟包的输入 / 输出模型由各单独立约定，装配层若为每阶段声明强类型契约，
 * 任何一个兄弟包改型都会反过来要求总装层同步编译；松散传参把耦合压到键名层面，
 * 阶段可独立替换、缺键由下游按默认兜底。代价是键名漂移无编译期拦截，
 * 故键名集中在 [Keys] 声明，QA 阶段与单测按键位核对。
 */
class Assembler(
    private val handlers: Map<AssemblyStage, StageHandler>,
) {

    /** 流水载体键名常量；新增交接字段先在此登记，避免各阶段自造别名导致键名漂移。 */
    object Keys {
        /** 初始正文文本（String）。 */
        const val TEXT = "assembly.text"

        /** 初始样式表（Map<String, Any>）。 */
        const val STYLE = "assembly.style"

        /** 初始版式表（Map<String, Any>）。 */
        const val PAGE_SPEC = "assembly.pageSpec"

        /** 初始注文表（List<Map<String, Any>>）。 */
        const val NOTES = "assembly.notes"

        /** 初始浮动元素表（List<Map<String, Any>>）。 */
        const val FLOATS = "assembly.floats"

        /** 初始插图表（List<Map<String, Any>>）。 */
        const val FIGURES = "assembly.figures"

        /** 初始语言环境（Locale）。 */
        const val LOCALE = "assembly.locale"

        /** 归类阶段产出的语义块表。 */
        const val CLASSIFIED = "assembly.classified"

        /** 断行阶段产出的行表。 */
        const val LINES = "assembly.lines"

        /** 对齐阶段产出的行表（调整后）。 */
        const val JUSTIFIED = "assembly.justified"

        /** 分页阶段产出的页表。 */
        const val PAGES = "assembly.pages"

        /** 批注阶段产出的批注锚点表。 */
        const val ANNOTATIONS = "assembly.annotations"

        /** 家具阶段产出的版心外构件表。 */
        const val FURNITURE = "assembly.furniture"

        /** 质检阶段产出的问题表。 */
        const val ISSUES = "assembly.issues"
    }

    /** 执行总装；同一输入重复调用结果一致（除各阶段自填的耗时计数外无随机、无状态残留）。 */
    fun assemble(input: AssemblyInput): AssemblyReport {
        val records = mutableListOf<StageRecord>()
        val executed = mutableListOf<AssemblyStage>()
        val skipped = mutableListOf<AssemblyStage>()
        val priorOutputs = LinkedHashMap<AssemblyStage, StageOutput>()
        // 前序阶段自报跳过的下游阶段：装配器如实 honor，报告里记跳过即不执行，避免口径两张皮。
        val externallySkipped = mutableSetOf<AssemblyStage>()
        var carrier: Map<String, Any> = seedPayload(input)

        for (stage in AssemblyStage.declaredOrder) {
            if (stage in externallySkipped) {
                skipped += stage
                continue
            }
            val handler = handlers[stage]
            if (handler == null) {
                skipped += stage
                continue
            }

            val startedNanos = System.nanoTime()
            val output: StageOutput = try {
                handler(StageInput(input, carrier))
            } catch (_: Throwable) {
                // 降级：失败阶段与后续阶段都不再跑；前序成果原样保留，剩余阶段登记跳过。
                val rest = AssemblyStage.declaredOrder.dropWhile { it != stage }.drop(1)
                skipped += rest
                return AssemblyReport(
                    ok = false,
                    executed = executed.toList(),
                    records = records.toList(),
                    skipped = dedupe(skipped),
                    failedStage = stage,
                    priorOutputs = priorOutputs.toMap(),
                )
            }
            val elapsedMs = (System.nanoTime() - startedNanos) / 1_000_000L

            executed += stage
            priorOutputs[stage] = output
            records += StageRecord(stage, elapsedMs, output)
            externallySkipped += output.skipped
            skipped += output.skipped
            carrier = carrier + output.payload
        }

        return AssemblyReport(
            ok = true,
            executed = executed.toList(),
            records = records.toList(),
            skipped = dedupe(skipped),
            failedStage = null,
            priorOutputs = priorOutputs.toMap(),
        )
    }

    /** 初始载体：把入口输入按 [Keys] 种子化；缺字段的空默认值同样落键，下游可判空态。 */
    private fun seedPayload(input: AssemblyInput): Map<String, Any> = mapOf(
        Keys.TEXT to input.text,
        Keys.STYLE to input.style,
        Keys.PAGE_SPEC to input.pageSpec,
        Keys.NOTES to input.notes,
        Keys.FLOATS to input.floats,
        Keys.FIGURES to input.figures,
        Keys.LOCALE to input.locale,
    )

    /** 跳过清单按流水线顺序去重，保留首次出现位置。 */
    private fun dedupe(list: List<AssemblyStage>): List<AssemblyStage> {
        val seen = LinkedHashSet<AssemblyStage>()
        for (item in list) seen += item
        return seen.toList()
    }
}
