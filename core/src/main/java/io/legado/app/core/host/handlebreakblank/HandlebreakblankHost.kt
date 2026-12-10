package io.legado.app.core.host.handlebreakblank

/**
 * 兜底门面：收退化输入，出确定兜底对象。Host 无可变状态，重复调用等值。
 * 适用条件：上游形制 / 分阶模块拿到可疑入参后先过本门面，再进正式计算。
 */
class HandlebreakblankHost {

    /** 单条兜底分流：转交 resolver，任何退化形态都返回非空结果。 */
    fun resolve(input: BlankInput): BlankResult {
        return BlankResolver.resolve(input)
    }

    /** 批量分流：逐条独立兜底，顺序保留。 */
    fun resolveAll(inputs: List<BlankInput>): List<BlankResult> {
        return inputs.map { resolve(it) }
    }

    /** 批次汇总：把兜底结果交给统计层盘点六类分布。 */
    fun summarize(results: List<BlankResult>): HandlebreakblankStats {
        return HandlebreakblankStats.from(results)
    }

    /** 幂等自检：同输入连兜两次，结果等值。 */
    fun resolveTwice(input: BlankInput): Pair<BlankResult, BlankResult> {
        val first = resolve(input)
        val second = resolve(input)
        return first to second
    }

    /** 结果摘要：转交 resolver 一句话说明，供日志落字。 */
    fun describe(result: BlankResult): String = BlankResolver.summarize(result)

    /** 复检判定：兜底后仍越界的条目交上游复检，其余放行。 */
    fun needsRecheck(result: BlankResult): Boolean = BlankResolver.needsRecheck(result)

    // 标准样篓：空态占位与演示参照共用这一组默认档
    fun sampleInput(): BlankInput = BlankInput(
        BlankBound.DEFAULT_DIAMETER,
        BlankBound.DEFAULT_HEIGHT,
        BlankBound.DEFAULT_STRIP
    )
}
