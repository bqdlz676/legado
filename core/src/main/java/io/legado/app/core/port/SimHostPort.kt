package io.legado.app.core.port

/**
 * FU-229 模拟宿主状态端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：沙盘 / 回放要逐回合推进并可按回合拖回溯源状态；若推进与历史快照散在
 * 视觉控制器里自存浮点时刻，纯 JVM 单测就无法固定「第 N 回合落了什么日志、带了哪些
 * 变更」做寻址断言。本端口把「回合快照 + 逐回合可寻址回放」抽象出去：生产实现桥到既有
 * 回放状态件，测试实现落内存历史表；调用方只认 [SimHostPort]。
 *
 * 口径（逐回合可寻址硬契约）：每推进一回合落一条带回合号的快照；[seek] 按回合号精确寻址，
 * 命中回该回合快照，未命中落显式失败态 [SimHostState.unresolved]，不外抛、不猜最近回合。
 *
 * 〔查重留痕〕全仓无既有 `*SimHostPort` / `*SimHostState`；既有宿主态端口
 * （`TurnHostPort` / `FoldHostPort` 等）承翻页 / 折叠快照，不逐回合寻址，不同域；
 * 按 R5 不挂 2 后缀。
 *
 * 〔纯度口径〕零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface SimHostPort {

    /** 当前宿主快照；不可变，消费侧只读它。 */
    fun snapshot(): SimHostState

    /**
     * 推进到指定回合，落一条带日志与变更的快照。
     *
     * @param round 回合号（非负整数）；与历史表键一一对应。
     * @param log 本回合日志条目（一句中文备注）；按推进序追加进日志链。
     * @param deltas 本回合产生的指标变更清单；口径同 [FactionMetricChange]。
     * @return 推进后的当前快照。
     */
    fun advance(round: Int, log: String, deltas: List<FactionMetricChange>): SimHostState

    /**
     * 按回合号精确寻址回放。
     *
     * @param round 目标回合号。
     * @return 该回合快照；未登记过的回合号落 [SimHostState.unresolved] 显式失败态。
     */
    fun seek(round: Int): SimHostState
}

/**
 * 模拟宿主回合快照（不可变 DTO，不携场景句柄）。
 *
 * @param round 回合号；寻址键。
 * @param log 截至本回合的日志链，按推进序稳定排列。
 * @param deltas 本回合指标变更清单；口径同 [FactionMetricChange]。
 * @param unresolved 显式未命中态：`true` = [seek] 未登记到该回合号，日志 / 变更为空。
 */
data class SimHostState(
    val round: Int,
    val log: List<String>,
    val deltas: List<FactionMetricChange>,
    val unresolved: Boolean = false,
)

/**
 * 内存假件：以回合号为键存历史快照表，纯函数式推演，非生产实现。
 *
 * 历史表按推进序保留；[seek] 精确命中，未命中返回未命中态，不回填最近回合。
 */
class FakeSimHostPort : SimHostPort {

    private val history: LinkedHashMap<Int, SimHostState> = LinkedHashMap()
    private var current: SimHostState = SimHostState(
        round = 0,
        log = emptyList(),
        deltas = emptyList(),
    )

    override fun snapshot(): SimHostState = current

    override fun advance(
        round: Int,
        log: String,
        deltas: List<FactionMetricChange>,
    ): SimHostState {
        val roundOnly = SimHostState(
            round = round,
            log = listOf(log),
            deltas = deltas,
        )
        val next = SimHostState(
            round = round,
            log = current.log + log,
            deltas = deltas,
        )
        history[round] = roundOnly
        current = next
        return next
    }

    override fun seek(round: Int): SimHostState {
        val hit = history[round] ?: SimHostState(
            round = round,
            log = emptyList(),
            deltas = emptyList(),
            unresolved = true,
        )
        current = hit
        return hit
    }
}
