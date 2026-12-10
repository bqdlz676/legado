package io.legado.app.core.host.pinholeblank

/**
 * 兜底注记模型：六种残缺釜身输入各自落一个确定对象，不产 null、不抛异常。
 *
 * 为什么原始值与回退值同时保留：料单排查要回看残缺原貌，
 * 回退值只供下游工序先按中性形制排产，两套值不能互相覆盖。
 * 适用条件：所有字段非空；回退量取 Host 约定的中性釜身尺寸。
 */
data class PinHoleBlankModel(
    val caseCode: Int,          // 兜底档位码；0 为形制有效未兜底
    val caseLabel: String,      // 档位名：空釜身 / 零口径 / 负腹深 / 全 NaN / 极巨 / 极微
    val mouthDiameter: Double,  // 原始口径（可能为零、负或 NaN）
    val bellyDiameter: Double,  // 原始腹径
    val bellyDepth: Double,     // 原始腹深
    val recoveredMouth: Double,  // 兜底回退口径
    val recoveredBelly: Double,  // 兜底回退腹径
    val recoveredDepth: Double,  // 兜底回退腹深
    val originalFinite: Boolean, // 原始三值是否全为有限实数
    val recoveredVolume: Double, // 回退形制估算腔容积（立方毫米）
    val note: String            // 人读注记：兜底理由与回退取值
) {
    /** 是否命中六种兜底之一；有效形制为 false。 */
    val isRecovered: Boolean
        get() = caseCode != 0

    /** 原始尺寸是否含零值：空身与零口径档的二次辨识依据。 */
    val hasZeroDimension: Boolean
        get() = mouthDiameter == 0.0 || bellyDiameter == 0.0 || bellyDepth == 0.0
}
