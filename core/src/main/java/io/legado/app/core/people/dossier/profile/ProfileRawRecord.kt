package io.legado.app.core.people.dossier.profile

/**
 * 人物档案原始记录（接线层入库前的未规范化输入；本包只做纯规则校验与归一，不读写存储）。
 *
 * 为什么单独建模：上游来源（书目、摘录、人工补录）字段宽窄不一、分隔符混用、年份带
 * 「约／不详／问号」等字样；先以原始串入包，规范化结果另落 [DossierProfile]，
 * 原始串不被就地改写，便于回源对照。
 *
 * @param recordId 档案稳定标识；空白落 [ProfileVerdict.Invalid]，无法回源。
 * @param name 姓名原文；空白落 Invalid（姓名是档案主键，不允许兜底成「不详」）。
 * @param courtesyText 字／号原文；多个字号允许混用分隔符，由规则件拆分归一。
 * @param dynasty 朝代原文；缺失记缺字段，不报错。
 * @param birthText 生年原文；可空串／「不详」，缺失由规则件兜底标签。
 * @param deathText 卒年原文；口径同 [birthText]。
 * @param sourceRefs 来源出处标识清单；空清单记缺字段，多源交叉留痕用。
 */
data class ProfileRawRecord(
    val recordId: String,
    val name: String,
    val courtesyText: String,
    val dynasty: String,
    val birthText: String,
    val deathText: String,
    val sourceRefs: List<String>,
)
