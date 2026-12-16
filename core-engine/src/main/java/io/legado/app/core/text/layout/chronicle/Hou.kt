package io.legado.app.core.text.layout.chronicle

import io.legado.app.core.chronicle.Hou72Facade

/**
 * 一候（七十二候之一）。
 *
 * @property termIndex 所属节气序位 0–23（立春起）。
 * @property houIndex 节气内候位 0 初候 / 1 次候 / 2 末候。
 * @property name 候名原文；缺失为 null，由 [label] 占位。
 * @property label 落定候名：原文或「第 N 候」占位。
 * @property unnamed 候名缺失，使用占位名。
 * @property startOffset 节气内起始日序偏移（含）。
 * @property endOffset 节气内结束日序偏移（不含）；每候五日，末候亦五日。
 */
data class Hou(
    val termIndex: Int,
    val houIndex: Int,
    val name: String?,
    val label: String,
    val unnamed: Boolean,
    val startOffset: Int,
    val endOffset: Int,
)

/** 候查询结论；越界时 [hou] 为 null。 */
data class HouMatch(val hou: Hou?, val invalid: Boolean)

/** 每候五日；一节气三候共十五日。 */
private const val HOU_DAYS = 5

/**
 * 候名单一来源投影：类加载时一次性取 [Hou72Facade] 静态表（底层即
 * `SolarTermPhenologyContract.Contract.PHENOLOGY` 常量表），热路径只读既有 List 下标，
 * 不每次新建集合；位次与 [Terms] 对齐：立春起逐节气、初候 / 次候 / 末候。
 */
private val BASE: List<Hou72Facade.TermHou> = Hou72Facade.allTerms()

/**
 * 异体字 / 异文保留登记：本层现行候名与 PHENOLOGY 单一来源表有两处不同，此处显式保留
 * Hou.kt 旧版原字，不随上游归一。
 *
 * 为什么不动字：排版层候名是已外露到视觉稿与旧版文案的文本，没有规格依据不做文案改写；
 * 异文归一（击 / 挚 / 鸷、生 / 降）留待物候表裁决另单。本层只登记差异、不改写既有输出。
 *
 * 键：(节气序位 0–23, 候位 0–2)；值：本层保留的候名原文。
 */
private val VARIANT_OVERRIDE: Map<Pair<Int, Int>, String> = mapOf(
    // 小暑三候：PHENOLOGY 作「鹰始挚」，《月令七十二候集解》作「鹰始击」，本层旧版作「鹰始鸷」。
    (10 to 2) to "鹰始鸷",
    // 立秋二候：PHENOLOGY 作「白露降」，本层旧版作「白露生」。
    (12 to 1) to "白露生",
)

/**
 * 候名落定：原文为空时用「第 N 候」占位并标 unnamed。
 *
 * 为什么占位名带序位：候名缺失不影响候位编排，下游排版仍能按序位落版，不留空白态。
 */
fun resolveLabel(name: String?, houIndex: Int): Pair<String, Boolean> {
    if (name == null) return "第 ${houIndex + 1} 候" to true
    return name to false
}

/**
 * 取指定节气内的一候；节气序位或候位越界判 [HouMatch.invalid]，不抛异常。
 * 候名先取单一来源投影，命中 [VARIANT_OVERRIDE] 的两处异文保留本层旧版原字。
 */
fun houOf(termIndex: Int, houIndex: Int): HouMatch {
    if (termIndex < 0 || termIndex >= BASE.size) return HouMatch(hou = null, invalid = true)
    if (houIndex < 0 || houIndex >= 3) return HouMatch(hou = null, invalid = true)
    val baseName = BASE[termIndex].houNames[houIndex]
    val rawName = VARIANT_OVERRIDE[termIndex to houIndex] ?: baseName
    val (label, unnamed) = resolveLabel(rawName, houIndex)
    val start = houIndex * HOU_DAYS
    return HouMatch(
        hou = Hou(
            termIndex = termIndex,
            houIndex = houIndex,
            name = rawName,
            label = label,
            unnamed = unnamed,
            startOffset = start,
            endOffset = start + HOU_DAYS,
        ),
        invalid = false,
    )
}
