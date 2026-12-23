package io.legado.app.core.sky.anomaly.omen

/**
 * 星象观测记录与异象等级（批号 W617 · 纯 JVM 纯数据；不可变、无随机、无系统钟）。
 *
 * 一条 [OmenWitness] 汇聚若干可观测特征：流星数、彗星、客星、交食、所犯宿、色泽、
 * 云掩程度、目击人数。全缺数据由 [OmenWitness.Empty] 表达，判定层恒给兜底短句，不抛异常。
 */
data class OmenWitness(
    val meteorCount: Int,
    val cometVisible: Boolean,
    val novaFlash: Boolean,
    /** 交食类别：0 无交食，1 月食，2 日食；其余值按无交食兜底。 */
    val eclipseKind: Int,
    /** 所犯宿名（如「角宿」）；空串表示未记录分野。 */
    val mansionFocus: String,
    /** 星象色泽：赤 / 白 / 黄 / 黑；空串表示未记录色泽。 */
    val colorTint: String,
    /** 云掩程度：0.0 晴空无掩，1.0 浓云蔽星；越界值在判定层夹回 [0,1]。 */
    val cloudCover: Double,
    /** 同见人数：佐证强度；负数按 0 兜底。 */
    val witnessCount: Int,
) {
    companion object {
        /** 全缺记录：所有特征落默认值，判定层落 [OmenLevel.NO_RECORD] 兜底文案。 */
        val Empty: OmenWitness = OmenWitness(
            meteorCount = 0,
            cometVisible = false,
            novaFlash = false,
            eclipseKind = 0,
            mansionFocus = "",
            colorTint = "",
            cloudCover = 0.0,
            witnessCount = 0,
        )

        /** 是否全缺：与 [Empty] 各字段逐一比对；空白宿名 / 色泽不视为有效记录。 */
        fun isEmpty(witness: OmenWitness): Boolean =
            witness.meteorCount <= 0 &&
                !witness.cometVisible &&
                !witness.novaFlash &&
                witness.eclipseKind == 0 &&
                witness.mansionFocus.isBlank() &&
                witness.colorTint.isBlank() &&
                witness.cloudCover <= 0.0 &&
                witness.witnessCount <= 0
    }
}

/** 异象等级（label 为中文定级名，供上层直接展示；等级序即严重度升序）。 */
enum class OmenLevel(val label: String) {
    /** 无记录：观测特征全缺，落「暂无星象记录」兜底。 */
    NO_RECORD("无记录"),

    /** 星象平和：有记录但无显著异动。 */
    CALM("星象平和"),

    /** 小异：轻度异动，宜省察。 */
    OMEN_MINOR("小异"),

    /** 大异：明显天象警兆。 */
    OMEN_GRAVE("大异"),

    /** 星变：非常之变，当戒慎。 */
    OMEN_CRITICAL("星变"),
}
