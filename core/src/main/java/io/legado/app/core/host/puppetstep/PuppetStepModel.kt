package io.legado.app.core.host.puppetstep

// 动幅五阶：把傀儡与皮影的动作幅度切成微、小、中、大、剧五档。
// 本文件装阶位契约、边界常量与错误码；落阶判定逻辑在 Host。

/** 错误码：0 通过；非有限值、负值、超量程分别成码。
 *  不抛异常的原因与面具包一致：记谱链路要求坏样本也落确定结果。 */
object PuppetStepCode {
    const val OK = 0
    const val NOT_FINITE = 1
    const val NEGATIVE = 2
    const val OVER_RANGE = 3
}

/** 阶位锚点：五档边界按升序排列，相邻边界之间为半开区间 [lower, upper)。
 *  归属写死：恰等于边界值的样本归上一阶（下限闭区间），
 *  例如 10.0 归“小”、30.0 归“中”、60.0 归“大”、85.0 归“剧”。
 *  为什么下限闭：动作幅度达到某档下沿即算该档力度，符合排练记谱习惯。 */
object PuppetStepAnchor {
    const val MIN = 0.0
    const val B1 = 10.0
    const val B2 = 30.0
    const val B3 = 60.0
    const val B4 = 85.0
    const val MAX = 100.0

    /** 阶名按档位升序，索引即档位序号，Stats 按索引对齐计数。 */
    val labels: List<String> = listOf("微", "小", "中", "大", "剧")

    /** 四条内边界，用于判定样本是否恰好压在分界线上。 */
    val boundaries: List<Double> = listOf(B1, B2, B3, B4)

    /** 各档力度权重：微档记 1，剧档记 5，供汇总做力度加权平均。 */
    val weights: List<Int> = listOf(1, 2, 3, 4, 5)

    /** 各档动作动词：与档位一一对应，记谱展示时替代干巴巴的序号。 */
    val verbs: List<String> = listOf("颤动", "挪动", "摆动", "挥动", "翻腾")
}

/** 单个阶位契约：lower / upper 描述该档在动幅量程内的闭开区间。
 *  weight 为力度权重，verb 为记谱动作动词。 */
data class PuppetStepTier(
    val index: Int,
    val label: String,
    val lower: Double,
    val upper: Double,
    val weight: Int,
    val verb: String
)

/** 落阶结果契约。boundaryHit 表示样本是否恰好等于某条内边界，
 *  排练复盘时可据此检查动作是否卡在档位分界上。 */
data class PuppetStepOutcome(
    val tierIndex: Int,
    val label: String,
    val lower: Double,
    val upper: Double,
    val boundaryHit: Boolean,
    val errorCode: Int
) {
    /** 校验通过标记：Host 之外的汇总链路只看这个布尔量。 */
    val isValid: Boolean
        get() = errorCode == PuppetStepCode.OK

    /** 力度权重：失败结果记 0，不参与力度加权。 */
    val weight: Int
        get() = if (isValid) PuppetStepAnchor.weights[tierIndex] else 0

    /** 动作动词：失败结果留空串。 */
    val verb: String
        get() = if (isValid) PuppetStepAnchor.verbs[tierIndex] else ""
}

/** 错误码中文注记：展示层据此给出录入提示，不在 Host 里拼文案。 */
object PuppetStepReason {
    fun of(code: Int): String {
        return when (code) {
            PuppetStepCode.NOT_FINITE -> "动幅非有限值"
            PuppetStepCode.NEGATIVE -> "动幅为负"
            PuppetStepCode.OVER_RANGE -> "动幅超量程"
            else -> ""
        }
    }
}

/** 阶目目录：按索引查阶位信息，越界查询返回空值或空串，不抛异常。
 *  为什么单列目录：Host 落阶与 Stats 复盘都要按索引读阶名动词，
 *  集中在这里避免两处各自写 when 分支导致口径漂移。 */
object PuppetStepCatalog {

    private fun tiers(): List<PuppetStepTier> = PuppetStepTierTable.tiers()

    /** 按索引取阶位；越界返回 null。 */
    fun tierOf(index: Int): PuppetStepTier? {
        val list = tiers()
        return if (index >= 0 && index < list.size) list[index] else null
    }

    /** 按索引取阶名；越界返回空串。 */
    fun labelOf(index: Int): String = tierOf(index)?.label ?: ""

    /** 按索引取动作动词；越界返回空串。 */
    fun verbOf(index: Int): String = tierOf(index)?.verb ?: ""

    /** 按索引取力度权重；越界返回 0。 */
    fun weightOf(index: Int): Int = tierOf(index)?.weight ?: 0
}

/** 阶位边界表：由锚点常量推导，避免 Host 与 Stats 各写一份区间。
 *  最末一档上界取 MAX 闭区间，其余档上界取下一档边界。 */
object PuppetStepTierTable {
    fun tiers(): List<PuppetStepTier> {
        val edges = listOf(
            PuppetStepAnchor.MIN,
            PuppetStepAnchor.B1,
            PuppetStepAnchor.B2,
            PuppetStepAnchor.B3,
            PuppetStepAnchor.B4,
            PuppetStepAnchor.MAX
        )
        val out = ArrayList<PuppetStepTier>(PuppetStepAnchor.labels.size)
        for (i in PuppetStepAnchor.labels.indices) {
            out.add(
                PuppetStepTier(
                    index = i,
                    label = PuppetStepAnchor.labels[i],
                    lower = edges[i],
                    upper = edges[i + 1],
                    weight = PuppetStepAnchor.weights[i],
                    verb = PuppetStepAnchor.verbs[i]
                )
            )
        }
        return out
    }
}
