package io.legado.app.core.host.maskfaceform

// 傩戏面具形态测算：本文件只装数据契约与口径常量，不做任何平台调用。
// 为什么把口径常量集中在这里：边界一旦散落在 Host 计算处，后续改阈值时
// 容易出现各处不一致；集中成锚点后，Host 与 Stats 共用同一套数值，可逐字回源。

/** 错误码定义：0 为通过，其余为各类越界。
 *  为什么用错误码而不是抛异常：演出排期链路要求坏数据也能落到确定结果上，
 *  不能因为一具面具录入异常就中断整批测算；调用方按错误码分流即可。 */
object MaskfaceFormCode {
    const val OK = 0
    const val INVALID_SIZE = 1      // 高宽非正，或超出极巨 / 极微档
    const val BAD_EYE_SPACING = 2    // 眼孔距为负，或大于面宽
    const val BAD_JOINT = 3         // 关节数为负
    const val BAD_ROD = 4           // 杆长为负或非有限值
    const val NOT_FINITE = 5        // 任一浮点参数为 NaN 或无穷
    const val TOO_VAST = 6          // 高宽超过极巨上限
    const val TOO_TINY = 7          // 高宽为正但低于极微下限
}

/** 输入契约：面具高、面宽、两眼孔距、傀儡关节数、主杆长。
 *  适用条件：单位约定同为厘米；本包只算相对比值，不做单位换算。
 *  关节数用 Int，因为关节是可数构件，不存在半节关节。 */
data class MaskfaceFormSpec(
    val height: Double,
    val width: Double,
    val eyeSpacing: Double,
    val jointCount: Int,
    val rodLength: Double
)

/** 输出契约：覆盖比＝眼孔距 / 面宽；眼孔位比＝眼孔距 / 面高；
 *  自由度＝经档位截断后的关节数；杆长配比＝杆长 / 面高。
 *  note 保留傩戏 / 影戏流派注记，便于上层在面具档案里区分戏种。 */
data class MaskfaceFormResult(
    val coverageRatio: Double,
    val eyeRatio: Double,
    val freedom: Int,
    val rodRatio: Double,
    val errorCode: Int,
    val note: String
) {
    /** 是否通过校验：Host 之外的排序链路只靠这个布尔量放行，不重读错误码。 */
    val isValid: Boolean
        get() = errorCode == MaskfaceFormCode.OK
}

/** 口径锚点：极巨 / 极微阈值、自由度档位上限与流派注记。
 *  极微阈值取毫米级以下，用来兜住录入时漏写小数点的脏数据。
 *  为什么上限取 1.0e6：超过这个量级已不可能是实物面具，属录入串栏。 */
object MaskfaceFormAnchor {
    const val VAST = 1.0e6
    const val TINY = 1.0e-6
    const val MAX_FREEDOM = 12
    const val NOTE_NUO = "傩戏"
    const val NOTE_SHADOW = "影戏"

    // 覆盖比分档阈值：小于窄档为眼孔窄，介于两阈值之间为适中，超过宽档为眼孔宽。
    const val COVER_NARROW = 0.25
    const val COVER_WIDE = 0.55

    // 杆长配比分档阈值：短于短档为杆短，介于两阈值之间为等称，超过长档为杆长。
    const val ROD_SHORT = 0.8
    const val ROD_LONG = 1.4

    /** 依据眼孔距与面宽的相对关系给流派注记：
     *  眼孔距偏宽记傩戏（面具脸谱宽厚），偏窄记影戏（侧影镂空）。
     *  适用条件：仅作档案注记，不参与比值计算；边界带内默认傩戏。 */
    fun noteOf(eyeSpacing: Double, width: Double): String {
        if (width <= 0.0) return NOTE_NUO
        val ratio = eyeSpacing / width
        return if (ratio < 0.35) NOTE_SHADOW else NOTE_NUO
    }
}

/** 单项校验审计标记：每个布尔量对应一条校验，便于档案页逐项亮灯。
 *  为什么审计与结果分开：结果面向排序，审计面向录入纠错，两类读者诉求不同。 */
data class MaskfaceFormAudit(
    val finiteOk: Boolean,
    val sizeOk: Boolean,
    val eyeOk: Boolean,
    val jointOk: Boolean,
    val rodOk: Boolean
) {
    /** 五项全过才算审计通过；任一项失败都可回溯到具体标记。 */
    val allOk: Boolean
        get() = finiteOk && sizeOk && eyeOk && jointOk && rodOk
}

/** 比值分档标签：把连续比值翻成排练可读的短词，不参与数值计算。 */
object MaskfaceFormLevel {

    /** 覆盖比标签：窄 / 适中 / 宽；非法零值归窄档展示。 */
    fun coverageLabel(ratio: Double): String {
        return when {
            ratio < MaskfaceFormAnchor.COVER_NARROW -> "窄"
            ratio > MaskfaceFormAnchor.COVER_WIDE -> "宽"
            else -> "适中"
        }
    }

    /** 杆长配比标签：短 / 等称 / 长；配比为负时归短档。 */
    fun rodLabel(ratio: Double): String {
        return when {
            ratio < MaskfaceFormAnchor.ROD_SHORT -> "短"
            ratio > MaskfaceFormAnchor.ROD_LONG -> "长"
            else -> "等称"
        }
    }
}
