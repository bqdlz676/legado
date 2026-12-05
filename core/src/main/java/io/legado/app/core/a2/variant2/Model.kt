package io.legado.app.core.a2.variant2

/**
 * 异体字映射内核（variant2）辅助件：登记回执、闭包节点与展开回执。
 *
 * 为什么冲突单独成枚举值：一异体挂二正体是数据脏值，不是普通未命中；上层要能把
 * CONFLICT 条目从可展示结果里剔出，而不是当成「没查到」静默跳过。
 */

/**
 * 登记回执。
 *
 * - OK：新入账或同对幂等重复登记。
 * - CONFLICT：该异体已挂别的正体，本次不覆写，先登关系保留。
 * - INVALID：空白标识或自环，不入索引、不计冲突。
 */
enum class MapVerdict2 { OK, CONFLICT, INVALID }

/**
 * 闭包节点在展开树中的层级。
 *
 * - SELF：闭包根节点自身，深度 0。
 * - DIRECT：与根直接相连，深度 1。
 * - TRANSITIVE：经中间节点传递可达，深度 ≥ 2。
 * - CONFLICT：节点在登记阶段即属一异体二正体的冲突项。
 * - INVALID：闭包输入非法，未展开。
 */
enum class ClosureKind2 { SELF, DIRECT, TRANSITIVE, CONFLICT, INVALID }

/**
 * 一条正异体登记记录。
 *
 * @param standard 正体
 * @param variant 异体
 * @param verdict 登记回执，见 [MapVerdict2]
 */
data class VariantLink2(
    val standard: String,
    val variant: String,
    val verdict: MapVerdict2,
)

/**
 * 闭包展开节点。
 *
 * @param token 字 / 词标识
 * @param kind 层级，见 [ClosureKind2]
 * @param depth 距根深度；根为 0
 */
data class ClosureNode(
    val token: String,
    val kind: ClosureKind2,
    val depth: Int,
)

/**
 * 闭包展开回执。
 *
 * @param root 闭包根标识
 * @param nodes 展开到的全部节点（含根），按 BFS 次序
 * @param conflicts 展开域内命中的冲突异体标识
 * @param invalid 输入空白，本轮未展开
 */
data class ClosureResult(
    val root: String,
    val nodes: List<ClosureNode>,
    val conflicts: List<String>,
    val invalid: Boolean,
)
