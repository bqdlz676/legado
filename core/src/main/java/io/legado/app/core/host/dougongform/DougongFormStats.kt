package io.legado.app.core.host.dougongform

/**
 * 单层跳头的分解记录。
 *
 * 为什么把每一跳单独记一行：总宽、总高是叠加量，逐跳分解后才能核对哪一跳挑出最远、
 * 哪一层压得最重；排序与渲染也可以直接拿这一行用，不必再回宿主层重算。
 */
data class DougongTiaoBreakdown(
    /** 跳序：1 起算，第 1 跳为最外一跳。 */
    val tiaoIndex: Int,
    /** 该跳跳头外挑长度（寸）。 */
    val tiaoLength: Double,
    /** 该跳叠压的拱高（寸）。 */
    val archHeight: Double,
    /** 累计到此跳为止的挑出宽度（寸）。 */
    val cumulativeWidth: Double
)

/**
 * 斗拱铺作推算结果。
 *
 * 结果对象与输入模型分开：模型只描述图样填写值，结果承载推算结论与状态。
 * 分开后调用方可以分别缓存原始录入与推算结论，不会互相覆盖。
 * 非法入参时回确定的零值对象，字段齐全，绝不返回 null。
 */
data class DougongFormStats(
    /** 原始录入的外跳数，回查用；非法时原样保留。 */
    val chuTiao: Int,
    /** 原始录入的材等编号，回查用；非法时原样保留。 */
    val caiDeng: Int,
    /** 铺作层数（铺作数）；非法入参落 0。 */
    val layers: Int,
    /** 跳头承托宽度（寸）；非法入参落 0.0。 */
    val supportWidth: Double,
    /** 铺作总高（寸）；非法入参落 0.0。 */
    val totalHeight: Double,
    /** 材等名分回显文本，恒非空。 */
    val caiName: String,
    /** 承托宽度折合分°；非法入参落 0.0。 */
    val widthFen: Double,
    /** 总高折合分°；非法入参落 0.0。 */
    val heightFen: Double,
    /** 斗口折合分°；非法入参落 0.0。 */
    val kouFen: Double,
    /** 材等分档号：1 大式、2 中式、3 小式、0 未定档。 */
    val sizeClass: Int,
    /** 材等分档名回显，恒非空。 */
    val sizeClassName: String,
    /** 高宽比：总高 / 承托宽；宽为 0 时落 0.0，避免除零出 NaN。 */
    val heightWidthRatio: Double,
    /** 挑出等级回显：不出跳为“坐斗”，三跳以上为“重挑”，其余为“单挑”。 */
    val loadGrade: String,
    /** 逐跳分解表；不出跳时为空表，非法入参也为空表，不回 null。 */
    val breakdown: List<DougongTiaoBreakdown>,
    /** 错误码：0 合法；1 出跳数越界；2 材等越界；3 双项越界。 */
    val errorCode: Int
) {

    // 合法判定只看错误码；渲染层拿这个布尔决定要不要提示录入有误。
    val valid: Boolean
        get() = errorCode == ERR_OK

    companion object {
        const val ERR_OK = 0
        const val ERR_CHU_TIAO = 1
        const val ERR_CAI_DENG = 2
        const val ERR_BOTH = 3

        // 非法回退对象：宽高、层数落零，分解表落空表，名分回“未知材等”。
        // 为什么全部落确定值而不是留空：下游排序、渲染拿到的必须是完整对象，
        // 空指针或缺字段会让空态兜底再兜一层，成本更高。
        fun invalid(chuTiao: Int, caiDeng: Int, code: Int): DougongFormStats =
            DougongFormStats(
                chuTiao = chuTiao,
                caiDeng = caiDeng,
                layers = 0,
                supportWidth = 0.0,
                totalHeight = 0.0,
                caiName = DougongFormModel.caiNameOf(caiDeng),
                widthFen = 0.0,
                heightFen = 0.0,
                kouFen = 0.0,
                sizeClass = 0,
                sizeClassName = DougongFormModel.sizeClassNameOf(caiDeng),
                heightWidthRatio = 0.0,
                loadGrade = "未定",
                breakdown = emptyList(),
                errorCode = code
            )

        // 合法结果的统一装配口：宿主层只填推算量，组装都走这里，字段口径一致。
        fun ok(
            chuTiao: Int,
            caiDeng: Int,
            layers: Int,
            supportWidth: Double,
            totalHeight: Double,
            widthFen: Double,
            heightFen: Double,
            kouFen: Double,
            sizeClass: Int,
            sizeClassName: String,
            heightWidthRatio: Double,
            loadGrade: String,
            breakdown: List<DougongTiaoBreakdown>
        ): DougongFormStats =
            DougongFormStats(
                chuTiao = chuTiao,
                caiDeng = caiDeng,
                layers = layers,
                supportWidth = supportWidth,
                totalHeight = totalHeight,
                caiName = DougongFormModel.caiNameOf(caiDeng),
                widthFen = widthFen,
                heightFen = heightFen,
                kouFen = kouFen,
                sizeClass = sizeClass,
                sizeClassName = sizeClassName,
                heightWidthRatio = heightWidthRatio,
                loadGrade = loadGrade,
                breakdown = breakdown,
                errorCode = ERR_OK
            )
    }
}
