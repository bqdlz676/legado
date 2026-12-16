package io.legado.app.core.text.layout.thinout

/**
 * 〔为什么需要本文件〕地图叠层要素（城邑点 / 路线节点 / 标注锚点）抽稀的最小值对象：
 * 携带身份、重要度、平面坐标与核心保留标记。本件只做归一化与合法性标注，不做分桶、
 * 打分或淘汰；纯 JVM、不读画布尺寸、不引平台 API。
 *
 * 〔归一化口径〕priority 越出 [0,1] 先钳到边界并标 [clamped]（留痕供上层核对）；
 * x / y 任一非有限值（NaN / ±∞）标 [invalid]，下游分桶与抽稀一律丢弃该要素，
 * 不把脏坐标塞进格网。[minKeep] 为 true 的是核心城邑，全链路永不被抽掉、永不被合并。
 */
data class Feature(
    val id: String,
    val priority: Double,
    val x: Double,
    val y: Double,
    val minKeep: Boolean,
    val clamped: Boolean = false,
    val invalid: Boolean = false,
) {

    companion object {
        /**
         * 归一化工厂：priority 钳到 [0,1] 并留痕；坐标非有限标 invalid。
         * 非法要素不就地删除（删除口径归分桶 / 抽稀层统一记账），只标态。
         */
        fun create(
            id: String,
            priority: Double,
            x: Double,
            y: Double,
            minKeep: Boolean,
        ): Feature {
            val clamped = priority < 0.0 || priority > 1.0
            val normalizedPriority = priority.coerceIn(0.0, 1.0)
            val invalid = !x.isFinite() || !y.isFinite()
            return Feature(id, normalizedPriority, x, y, minKeep, clamped, invalid)
        }
    }
}
