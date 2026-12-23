package io.legado.app.core.people.dossier.profile

/**
 * 规范化后的人物档案视图（不可变纯数据；归一件只读入参、不就地改字段）。
 *
 * @param recordId 档案标识，回源用。
 * @param name 归一后姓名（去首尾空白、压内部空白）。
 * @param courtesyNames 拆分去重后的字号清单，保序；无字号为空表。
 * @param dynasty 归一朝代；缺失填 [ProfileRule.UNKNOWN_LABEL]。
 * @param birthYear 生年数值；缺列为 null（不抛、不兜底成 0）。
 * @param deathYear 卒年数值；口径同 [birthYear]。
 * @param birthLabel 生年可读标签：有数值为「N 年」，缺失为「不详」。
 * @param deathLabel 卒年可读标签；口径同 [birthLabel]。
 * @param missingFields 规范化时缺失的软字段清单（字号／朝代／生卒／来源）。
 * @param sourceRefs 去重保序后的来源标识。
 * @param recordedAt 接线层传入的时间戳（毫秒）；本件不读系统时钟，0 表示未登记。
 */
data class DossierProfile(
    val recordId: String,
    val name: String,
    val courtesyNames: List<String>,
    val dynasty: String,
    val birthYear: Int?,
    val deathYear: Int?,
    val birthLabel: String,
    val deathLabel: String,
    val missingFields: List<String>,
    val sourceRefs: List<String>,
    val recordedAt: Long,
)

/**
 * 档案校验归一封闭结论，三态穷尽：
 * - [Valid] 字段齐全且合法，档案可直接入库视图。
 * - [Incomplete] 合法但有软字段缺失（年份／朝代／字号／来源），档案可用，缺项留痕。
 * - [Invalid] 主键缺失或年份互斥／越界，整版拒绝，交接线层先修数据。
 */
sealed class ProfileVerdict {
    /** 字段齐全合法。 */
    data class Valid(val profile: DossierProfile) : ProfileVerdict()

    /** 合法但有软字段缺失；[missing] 为缺项字段键清单。 */
    data class Incomplete(val profile: DossierProfile, val missing: List<String>) : ProfileVerdict()

    /** 不可受理；[reason] 说明非法项。 */
    data class Invalid(val reason: String) : ProfileVerdict()
}
