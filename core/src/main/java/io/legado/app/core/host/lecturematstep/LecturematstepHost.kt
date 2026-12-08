// 文件：LecturematstepHost.kt
// 职责：五阶落阶判定执行层；称谓映射、序号印证、规模交叉判定，非标准归属写死归低阶。
package io.legado.app.core.host.lecturematstep

import kotlin.math.min

/**
 * 讲学层级落阶宿主。
 * 为什么判定规则全部写死在 Host：归并口径属史料制度注记，不允许运行时临时推断；
 * 适用条件：称谓可为标准名、旧称别名或非标准称谓，序号可缺省，规模可为未记。
 */
class LecturematstepHost {

    /**
     * 主入口：由原始模型落阶。
     * 为什么先校验后映射：空白称谓与超界序号先短路回错误码，避免映射表拿非法键去查；
     * 合法后依次走称谓映射、序号印证、规模交叉，最终取保守低阶。
     */
    fun resolve(raw: LecturematstepModel): LecturematstepStats {
        val issue = validate(raw)
        if (issue != LecturematstepIssue.OK) {
            return LecturematstepStats.invalid(issue, explain(issue))
        }

        // 称谓先去首尾空白：史料誊录常带空格，trim 后再查表，避免别名漏配
        val trimmed = raw.trimmedName

        // 第一步：称谓映射。标准名直归，别名对应，非标准称谓按归属表或兜底低阶写死归入
        val nameMapping = mapName(trimmed)
        val nameTier = nameMapping.tier
        var attributed = nameMapping.attributed
        var reason = nameMapping.reason

        // 第二步：序号印证。序号在 1 至 5 时作为第二依据；未给序号则不参与比较
        val noTier = if (raw.tierNo in LecturematstepTier.MIN_TIER..LecturematstepTier.MAX_TIER) raw.tierNo else 0

        // 第三步：合并称谓阶与序号阶。两者都给且冲突时取低阶：
        // 为什么取低阶：品级认定宜守不宜攻，疑则从下，避免把低阶书院拔高为府学
        val finalTier = when {
            nameTier != 0 && noTier != 0 -> {
                val merged = min(nameTier, noTier)
                // 序号把称谓阶压低时，归并标记置真，理由补充序号印证
                if (merged != nameTier) {
                    attributed = true
                    reason = "称谓阶与序号阶不一致，按保守口径归低阶"
                }
                merged
            }
            nameTier != 0 -> nameTier
            else -> noTier
        }

        // 第四步：规模落阶。席数归入对应规模段，仅作交叉印证，不单独决定最终阶次
        val sizeTier = tierBySeats(raw.seats)

        // 第五步：注记。规模与称谓阶不一致时写明，供注记层提示史料品级存疑；
        // 一致时给出位次与阶边界口径
        val note = when {
            sizeTier != 0 && sizeTier != finalTier ->
                "称谓落${LecturematstepTier.sequenceLabel(finalTier)}，席数规模近${LecturematstepTier.nameOf(sizeTier)}，存品级出入"
            sizeTier != 0 ->
                "称谓与席数规模同属${LecturematstepTier.nameOf(finalTier)}，口径互证"
            else ->
                "按五阶口径落定，阶边界为座席规模段"
        }

        return LecturematstepStats.ok(
            tierNo = finalTier,
            sizeTierNo = sizeTier,
            attributed = attributed,
            attributionKind = nameMapping.kind,
            reason = reason,
            note = note
        )
    }

    /**
     * 称谓到阶次的映射结果。
     * 为什么分三档：标准名无需归并；别名可识别但需标旧称；归属表与兜底属非标准归并。
     */
    private fun mapName(name: String): NameMapping {
        // 标准称谓直归：与五阶名逐一精确比对，attributed 为假
        val standard = standardTierOf(name)
        if (standard != 0) {
            return NameMapping(standard, false, "直归", "标准称谓直归五阶")
        }

        // 别名对应：旧称在别名表中查到，落阶与标准名一致，attributed 标真
        val alias = LecturematstepModel.ALIAS_TO_TIER[name]
        if (alias != null) {
            return NameMapping(alias, true, "别名", "旧称别名对应标准阶次")
        }

        // 非标准低阶归属：先查写死的归属表（如县学归书院），依据见模型层注释
        val lower = LecturematstepModel.LOWER_ATTRIBUTION[name]
        if (lower != null) {
            return NameMapping(lower, true, "低阶归属", "非标准称谓按归最近低阶规则归入")
        }

        // 兜底：称谓不在标准五阶与别名表内，按规则归最近低阶即最低阶蒙馆；
        // 为什么不归中间任一阶：无品级线索时不得臆断，从最低阶守起，留待史料复核
        return NameMapping(
            LecturematstepTier.MENGGUAN,
            true,
            "兜底待核",
            "称谓无可识别品级，归最近低阶蒙馆待复核"
        )
    }

    /**
     * 标准名比对。
     * 为什么用精确匹配：阶名是制度专名，不收模糊包含，避免"书院讲学"这类短语误命中书院阶
     */
    private fun standardTierOf(name: String): Int = when (name) {
        "蒙馆" -> LecturematstepTier.MENGGUAN
        "社学" -> LecturematstepTier.SHEXUE
        "书院" -> LecturematstepTier.SHUYUAN
        "府学" -> LecturematstepTier.FUXUE
        "国子监" -> LecturematstepTier.GUOZIJIAN
        else -> 0
    }

    /**
     * 座席规模落阶。
     * 为什么规模段与阶次一一对应：席数是品级最直观的旁证；段边界与 Stats.boundsOf 保持一致。
     * 适用条件：席数为 0 表示未记规模，回 0 不参与印证。
     */
    private fun tierBySeats(seats: Int): Int = when {
        seats == 0 -> 0
        seats <= 20 -> LecturematstepTier.MENGGUAN
        seats <= 60 -> LecturematstepTier.SHEXUE
        seats <= 150 -> LecturematstepTier.SHUYUAN
        seats <= 300 -> LecturematstepTier.FUXUE
        else -> LecturematstepTier.GUOZIJIAN
    }

    /**
     * 入口校验。
     * 为什么先查空称谓：称谓与序号都缺时无从落阶；再查序号区间；最后查规模非负。
     */
    private fun validate(raw: LecturematstepModel): Int {
        if (raw.nameBlank && raw.tierNo == 0) {
            return LecturematstepIssue.EMPTY_NAME
        }
        if (!raw.tierNoInRange) {
            return LecturematstepIssue.TIER_NO_OUT_OF_RANGE
        }
        if (!raw.seatsNonNegative) {
            return LecturematstepIssue.SEATS_NEGATIVE
        }
        return LecturematstepIssue.OK
    }

    // 错误码注记文案：集中维护口径，避免同一码位写出两种解释
    private fun explain(code: Int): String = when (code) {
        LecturematstepIssue.EMPTY_NAME -> "称谓空白且未给序号，无从落阶"
        LecturematstepIssue.TIER_NO_OUT_OF_RANGE -> "层级序号超出 1 至 5 的标准区间"
        LecturematstepIssue.SEATS_NEGATIVE -> "座席规模为负，属讹录"
        else -> "层级输入未通过校验"
    }

    // 称谓映射的内部载体：阶次、是否归并、归并类别、落阶理由，仅供 Host 内部传递
    private data class NameMapping(
        val tier: Int,
        val attributed: Boolean,
        val kind: String,
        val reason: String
    )
}
