package io.legado.app.core.novelty.curio.alias

/**
 * 别称归并决策回执（封闭分支；不抛异常、不返 `null`）。
 *
 * 为什么 sealed：归并结果必须穷尽——并入既有簇 / 独存保原样 / 拒收三类之外不留暗态；
 * 上层按分支处理，未归并条目原样保留并带留痕，不允许静默丢弃。
 */
sealed class AliasDecision {

    /**
     * 并入既有簇：新别称与某主键同族，归并后簇见 [cluster]。
     *
     * 重复别称（规范化后与簇内成员同字形）也落本态，簇成员不重复追加。
     */
    data class Merged(val cluster: Cluster) : AliasDecision()

    /**
     * 独存保原样：暂无同物异名可归并，条目原样保留。
     *
     * @param entry 独立成簇的条目本身。
     * @param trace 未归并留痕：说明为何独存（首入主键 / 无同键别称），供回源核对。
     */
    data class KeptAlone(val entry: AliasEntry, val trace: List<String>) : AliasDecision()

    /**
     * 拒收：别称规范化不通过（空名 / 超长 / 非法符号等），不落任何簇。
     *
     * @param raw 调用方传入的原始串，便于上层回源定位坏数据。
     * @param reason 拒收原因，对应名称包决策分支。
     */
    data class Rejected(val raw: String, val reason: String) : AliasDecision()
}
