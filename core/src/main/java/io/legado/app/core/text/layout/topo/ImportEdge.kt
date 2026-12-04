package io.legado.app.core.text.layout.topo

/**
 * 一条包级依赖边：[fromPkg] 依赖 [toPkg]，[weight] 为依赖强度。
 *
 * 标记口径（三类缺陷各自留痕，互不覆盖）：
 * - [invalid]：任一端包名为空白；这条边不进邻接表，只在统计里留痕；
 * - [selfEdge]：两端相同；自环是接线缺陷，不参与正常入出度统计；
 * - [clamped]：[weight] ≤0 不能作权重，钳到 1 并留痕。
 *
 * 为什么标记与裁断分开：自检层要能对着残缺 import 清单兜底，缺陷边不抛、不吞，
 * 先留痕再由邻接表决定收不收。
 */
data class ImportEdge(
    val fromPkg: String,
    val toPkg: String,
    val weight: Int,
    val selfEdge: Boolean,
    val invalid: Boolean,
    val clamped: Boolean,
) {
    companion object {
        /** 工厂：空白判 invalid，自身相等判 selfEdge，非正权重钳 1 判 clamped。 */
        fun create(fromPkg: String, toPkg: String, weight: Int): ImportEdge {
            val invalid = fromPkg.isBlank() || toPkg.isBlank()
            val selfEdge = !invalid && fromPkg == toPkg
            val clamped = weight <= 0
            val safeWeight = if (clamped) 1 else weight
            return ImportEdge(fromPkg, toPkg, safeWeight, selfEdge, invalid, clamped)
        }
    }
}
