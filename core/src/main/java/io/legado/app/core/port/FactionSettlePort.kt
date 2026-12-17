package io.legado.app.core.port

/**
 * FU-228 阵营结算端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：沙盘 / 地球仪回放要把「某阵营一次结算后的势力强弱变化」落成可回放回执；
 * 功能器官一旦直连势力多边形或角色裁决件，纯 JVM 单测就无法固定结算前后取值做对照断言。
 * 本端口把「阵营状态 → 数值变更回执」抽象出去：生产实现桥到既有势力件，测试实现落内存桩；
 * 调用方只认 [FactionSettlePort]，不直连具体势力类。
 *
 * 口径（回放硬契约）：每条数值变更必须同时给 before / after 两列，回放按两列对照，
 * 禁止只给增量或只给终值；查无阵营 / 空白 id 落显式失败态，不抛异常穿透。
 *
 * 〔查重留痕〕全仓无既有 `*FactionSettlePort`；`core/text/layout/columnsweep/Settle.kt`
 * 是列吸附裁决件（排版层，不同域），不并入；按 R5 不挂 2 后缀。
 *
 * 〔纯度口径〕零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface FactionSettlePort {

    /**
     * 对一次阵营状态做结算，产出数值变更回执。
     *
     * @param state 待结算阵营状态（阵营 id + 结算前各指标取值）。
     * @return 结算回执 [FactionDelta]；每条变更含 before / after 两列；失败落显式态。
     */
    fun settle(state: FactionState): FactionDelta
}

/**
 * 待结算阵营状态快照（不可变 DTO，不携势力句柄）。
 *
 * @param factionId 稳定阵营 id；空白串按无阵营处理。
 * @param metrics 结算前各指标取值（key 如 strength / territory / morale）。
 */
data class FactionState(
    val factionId: String,
    val metrics: Map<String, Int>,
)

/**
 * 单条指标变更回执；before / after 两列齐备是硬契约。
 *
 * @param key 指标名（如 strength / territory / morale）。
 * @param before 结算前取值；与 after 成对保留，回放按两列对照，不允许缺列。
 * @param after 结算后取值。
 */
data class FactionMetricChange(
    val key: String,
    val before: Int,
    val after: Int,
)

/**
 * 阵营结算回执（不可变 DTO）。
 *
 * @param factionId 结算阵营 id；失败态下可为空串。
 * @param changes 指标变更清单；每条含 before / after 两列，按结算登记序稳定返回。
 * @param failed 显式失败态：`true` = 未完成有效结算（空白 id / 查无阵营），[changes] 为空清单。
 */
data class FactionDelta(
    val factionId: String,
    val changes: List<FactionMetricChange>,
    val failed: Boolean = false,
)

/**
 * 内存假件：按注入结算函数推演，纯函数式，非生产实现。
 *
 * 空白阵营 id 按契约直接落显式失败态（不调用注入的结算函数）；其余状态原样委托。
 *
 * @param onSettle 结算函数；测试缝用，不做势力归并 / 角色裁决。参数不复用 `settle`
 *   这个名字：与成员 [settle] 同名时 Kotlin 把 `settle(state)` 解析成成员函数自身，
 *   调用即无限递归（StackOverflowError）。
 */
class FakeFactionSettlePort(
    private val onSettle: (FactionState) -> FactionDelta,
) : FactionSettlePort {

    override fun settle(state: FactionState): FactionDelta =
        if (state.factionId.isBlank()) {
            FactionDelta(state.factionId, emptyList(), failed = true)
        } else {
            onSettle(state)
        }
}
