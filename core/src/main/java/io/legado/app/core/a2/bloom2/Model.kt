package io.legado.app.core.a2.bloom2

/**
 * 三态标记（包内自声明，不跨包引用）：
 * - PLAIN：参数合法，正常设计 / 添加 / 查询。
 * - ASSUMED：空布隆基线态；未入账任何条目时的空快照口径。
 * - CLAMPED：越界钳制态；预期条数 ≤0 钳为 1，误判率越界夹回 (0,1) 内最近合法值。
 * - INVALID：非法条目态；空 / 纯空白条目留痕，不入位图。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 查询回执：PROBABLE 为位图全 1（可能在，存在误判）；ABSENT 为必有一位 0（一定不在）。 */
enum class Probe2 { PROBABLE, ABSENT }

/**
 * 布隆规格：位图位宽 [bits] 与哈希路数 [hashCount] 由预期条数与目标误判率推导。
 * @param bits 位图位宽 m
 * @param hashCount 哈希路数 k
 * @param expected 预期入账条数（钳制后口径）
 * @param targetFpp 目标误判率（钳制后口径，0..1）
 */
data class BloomSpec2(
    val bits: Int,
    val hashCount: Int,
    val expected: Int,
    val targetFpp: Double,
)

/** 设计回执：规格 + 参数三态标记。 */
data class DesignedBloom2(val spec: BloomSpec2, val mark: Mark2)

/**
 * 布隆只读快照：取快照时刻冻结一帧；位图置位比例、入账条数、估算误判率同一帧对账。
 * @param bits 位图位宽
 * @param hashCount 哈希路数
 * @param addedCount 成功入账条目次数（重复添加幂等置位，调用次数照计）
 * @param setBits 已置位的位数
 * @param estimatedFpp 按置位比例估算的误判率
 */
data class BloomSnapshot2(
    val bits: Int,
    val hashCount: Int,
    val addedCount: Int,
    val setBits: Int,
    val estimatedFpp: Double,
)
