package io.legado.app.core.host.pierweight

/**
 * 待排序桥段：编号、跨径（米）、荷载（吨）。
 *
 * 为什么跨径与荷载分开存：双权重排序需要分别做归一化再加权，
 * 揉成一个分数会丢掉贡献分解，无法回答“这条靠前是因为长还是因为重”。
 */
data class PierWeightItem(
    val id: String,
    val spanM: Double,
    val loadTons: Double
) {
    /** 条目是否合法：两项都有限且非负；校验失败的条目不进入归一化基准。 */
    fun isValid(): Boolean = spanM.isFinite() && loadTons.isFinite() &&
        spanM >= 0.0 && loadTons >= 0.0
}

/**
 * 双权重方案：跨径权重 wSpan 与荷载权重 wLoad。
 *
 * 两套以上权重可切：内置均衡、跨径主导、荷载主导三套；
 * 宿主在加权前会把权重归一到和为 1，避免外部构造的方案直接改变总分量纲。
 */
data class PierWeightScheme(
    val name: String,
    val wSpan: Double,
    val wLoad: Double
) {
    companion object {
        /** 均衡方案：跨径与荷载各半，默认排序口径。 */
        val BALANCED = PierWeightScheme("balanced", 0.5, 0.5)

        /** 跨径主导：长跨优先，适用按跨越能力排序。 */
        val SPAN_FIRST = PierWeightScheme("span_first", 0.7, 0.3)

        /** 荷载主导：重车优先，适用按承重能力排序。 */
        val LOAD_FIRST = PierWeightScheme("load_first", 0.3, 0.7)

        /** 内置方案全集，切换入口遍历此表。 */
        val ALL = listOf(BALANCED, SPAN_FIRST, LOAD_FIRST)

        /** 方案适用说明，按方案名索引，供方案选择界面展示。 */
        val DESCRIPTIONS = mapOf(
            "balanced" to "跨径与荷载等权，适合默认综合排序",
            "span_first" to "抬高跨径权重，适合按跨越能力排序",
            "load_first" to "抬高荷载权重，适合按承重能力排序"
        )
    }
}

/**
 * 单条排序得分：总分与两段贡献分开记录。
 *
 * 贡献分解口径：spanPart 为跨径归一化后乘跨径权重的分量，
 * loadPart 为荷载归一化后乘荷载权重的分量，两者之和等于 score。
 */
data class PierWeightScore(
    val id: String,
    val rank: Int,
    val score: Double,
    val spanPart: Double,
    val loadPart: Double
) {
    /** 跨径分量占总分比例；总分为 0 时回退 0.5，避免除零与空比例歧义。 */
    fun spanShare(): Double = if (score <= 0.0) 0.5 else spanPart / score

    /** 荷载分量占总分比例；与跨径分量互补。 */
    fun loadShare(): Double = 1.0 - spanShare()
}

/** 排序结果：TopK 列表、所用方案名与错误码打包返回。 */
data class PierWeightResult(
    val code: Int,
    val message: String,
    val schemeName: String,
    val top: List<PierWeightScore>,
    val total: Int
) {
    /** 排序是否成功；统计层只聚合 code 等于 OK 的结果。 */
    fun isOk(): Boolean = code == Companion.OK

    companion object {
        /** 批次合法，排序完成。 */
        const val OK = 0

        /** 输入列表为空：无可排序对象，返回空 TopK。 */
        const val ERR_EMPTY = 1

        /** 存在非法条目：非有限或负值，整批拒绝以保证排序口径一致。 */
        const val ERR_INVALID_ITEM = 2
    }
}
