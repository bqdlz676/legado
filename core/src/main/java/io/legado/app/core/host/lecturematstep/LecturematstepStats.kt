// 文件：LecturematstepStats.kt
// 职责：落阶结果与阶边界的落盘对象；只承载判定结论与注记，不含映射流程。
package io.legado.app.core.host.lecturematstep

/**
 * 落阶结果。
 * 为什么结果对象带 attributed 标记：标准名直归、别名归并、非标准低阶归属三类情形都要可追溯，
 * 注记层凭此判断结论是否经过归并；禁止 null，越界情形回安全零值对象。
 */
data class LecturematstepStats(
    val tierNo: Int,            // 最终落阶序号，1 至 5；非法时回 0
    val tierName: String,       // 最终落阶标准称谓
    val sizeTierNo: Int,        // 按座席规模推得的阶次，供与称谓阶次交叉印证
    val lowerBound: Int,        // 本阶座席规模下界（含）
    val upperBound: Int,        // 本阶座席规模上界（含），最高阶记为 Int 上限
    val boundsText: String,      // 阶边界行文：区间写法，供史料注记直接引用
    val attributed: Boolean,     // 是否经别名识别或非标准低阶归并而来
    val attributionKind: String,  // 归并类别：直归 / 别名 / 低阶归属 / 兜底待核
    val reason: String,         // 落阶理由：标准直归 / 别名对应 / 低阶归属 / 规模印证
    val crossCheck: Boolean,     // 规模阶与称谓阶是否一致；规模未记时视为印证通过
    val sizeUnrecorded: Boolean,  // 座席规模是否未记：未记时不参与阶间印证
    val sequenceLabel: String,   // 位次说法：第一阶至第五阶
    val issueCode: Int,         // 错误码，0 为通过
    val note: String            // 史料注记文案，写明口径与兜底依据
) {
    // 是否有效：仅错误码为 0 时落阶结论可采用
    val valid: Boolean get() = issueCode == LecturematstepIssue.OK

    companion object {
        // 各阶座席规模边界。为什么用规模段作阶边界：史料常不记学名而记席数，
        // 规模段可把席数反推到阶次；段间不留空隙，边界值归上一段。
        fun boundsOf(tier: Int): Pair<Int, Int> = when (tier) {
            LecturematstepTier.MENGGUAN -> 1 to 20
            LecturematstepTier.SHEXUE -> 21 to 60
            LecturematstepTier.SHUYUAN -> 61 to 150
            LecturematstepTier.FUXUE -> 151 to 300
            LecturematstepTier.GUOZIJIAN -> 301 to Int.MAX_VALUE
            else -> 0 to 0
        }

        // 非法输入兜底对象：阶次归零、边界归零、称谓留空，注记写明错误原因
        fun invalid(code: Int, message: String): LecturematstepStats = LecturematstepStats(
            tierNo = 0,
            tierName = "",
            sizeTierNo = 0,
            lowerBound = 0,
            upperBound = 0,
            boundsText = "",
            attributed = false,
            attributionKind = "",
            reason = "",
            crossCheck = false,
            sizeUnrecorded = false,
            sequenceLabel = "",
            issueCode = code,
            note = message
        )

        // 合法落阶结果对象：由 Host 填齐阶次、边界、归并标记与印证结论
        fun ok(
            tierNo: Int,
            sizeTierNo: Int,
            attributed: Boolean,
            attributionKind: String,
            reason: String,
            note: String
        ): LecturematstepStats {
            val bounds = boundsOf(tierNo)
            // 规模未记（sizeTierNo 为 0）时不判出入，印证记通过；已记则两阶必须相同
            val crossCheck = sizeTierNo == 0 || sizeTierNo == tierNo
            // 边界行文：最高阶无上界记"以上"，其余写成闭区间
            val boundsText = if (bounds.second == Int.MAX_VALUE) {
                "${bounds.first} 以上"
            } else {
                "${bounds.first}–${bounds.second}"
            }
            return LecturematstepStats(
                tierNo = tierNo,
                tierName = LecturematstepTier.nameOf(tierNo),
                sizeTierNo = sizeTierNo,
                lowerBound = bounds.first,
                upperBound = bounds.second,
                boundsText = boundsText,
                attributed = attributed,
                attributionKind = attributionKind,
                reason = reason,
                crossCheck = crossCheck,
                sizeUnrecorded = sizeTierNo == 0,
                sequenceLabel = LecturematstepTier.sequenceLabel(tierNo),
                issueCode = LecturematstepIssue.OK,
                note = note
            )
        }
    }
}
