package io.legado.app.core.a2.variant2

/**
 * 异体映射画像只读快照。
 *
 * @param links 已入账异体对条数
 * @param conflicts 一异体二正体冲突次数
 * @param standards 已登记正体数（去重）
 * @param variants 已登记异体数（去重）
 * @param maxClosure 历次闭包展开最大节点数；无展开为 0
 * @param avgClosure 历次闭包展开平均节点数；无展开为 0.0
 */
data class VariantStats2(
    val links: Long,
    val conflicts: Long,
    val standards: Long,
    val variants: Long,
    val maxClosure: Int,
    val avgClosure: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游对 null 快照拆字段。 */
        val Empty: VariantStats2 = VariantStats2(0, 0, 0, 0, 0, 0.0)

        /** 由累计计数与闭包尺寸表装配快照；无展开时最大与均值归零不除零。 */
        fun snapshot(
            links: Long,
            conflicts: Long,
            standards: Long,
            variants: Long,
            closureSizes: List<Int>,
        ): VariantStats2 {
            val max = closureSizes.maxOrNull() ?: 0
            val avg = if (closureSizes.isEmpty()) 0.0 else closureSizes.average()
            return VariantStats2(
                links = links,
                conflicts = conflicts,
                standards = standards,
                variants = variants,
                maxClosure = max,
                avgClosure = avg,
            )
        }
    }
}

/**
 * 可变累加器：登记支路与闭包支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么正体 / 异体分别去重计数：一对多映射里正体数小于异体数是正常形态，分列后
 * 上层才能看出映射扇出；合并成一个「标识数」会丢掉这条结构信号。
 */
class VariantStats2Recorder {

    private var links = 0L
    private var conflicts = 0L
    private val standards = mutableSetOf<String>()
    private val variants = mutableSetOf<String>()
    private val closureSizes = mutableListOf<Int>()

    /** 上报一次登记回执；OK 入账并登记双向标识，CONFLICT 只计冲突。 */
    fun recordLink(link: VariantLink2) {
        when (link.verdict) {
            MapVerdict2.OK -> {
                links++
                standards.add(link.standard)
                variants.add(link.variant)
            }
            MapVerdict2.CONFLICT -> conflicts++
            MapVerdict2.INVALID -> Unit
        }
    }

    /** 上报一轮闭包展开；记录节点尺寸供最大 / 均值画像。 */
    fun recordClosure(result: ClosureResult) {
        closureSizes.add(result.nodes.size)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): VariantStats2 = VariantStats2.snapshot(
        links = links,
        conflicts = conflicts,
        standards = standards.size.toLong(),
        variants = variants.size.toLong(),
        closureSizes = closureSizes,
    )
}
