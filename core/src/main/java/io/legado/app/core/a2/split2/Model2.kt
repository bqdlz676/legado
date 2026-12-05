package io.legado.app.core.a2.split2

/**
 * 切点三态（纯计算内核，用枚举把状态从字符串散点收敛为类型约束）。
 *
 * 为什么三态必须显式声明：标题推定、长度回退、非法输入三种口径在统计画像里要分开对账；
 * 若只回一卷文本，上层无法区分“这一卷是按章节自然切出”还是“被字数阈值硬挤出来”。
 */
enum class CutBasis2 {

    /** 按标题正则推定切点，正文未触长度阈值。 */
    ASSUMED,

    /** 标题边界前已超长度阈值，按段落边界回退切段；或单段超长整段保留不腰斩。 */
    CLAMPED,

    /** 输入为空、正则非法或阈值非法，未产出有效分卷。 */
    INVALID,
}

/**
 * 一卷不可变快照。
 *
 * @param index 卷序（从 0 起，剔除空卷后重排）
 * @param title 卷标题；卷首未命中标题段时为空串
 * @param paragraphs 卷内段落（保序，已与前一卷做叠词消解）
 * @param charCount 卷内正文字数（按 trim 后长度计）
 * @param basis 本卷切点三态
 */
data class Volume2(
    val index: Int,
    val title: String,
    val paragraphs: List<String>,
    val charCount: Int,
    val basis: CutBasis2,
)

/**
 * 一趟分卷回执（不可变纯数据）。
 *
 * @param volumes 分卷结果；非法趟次为空表
 * @param rejected 归一后为空白、未进任何卷的段落原文
 * @param overlapTrimmed 相邻卷去重叠时裁掉的重复段数（保首：重复段留在前一卷）
 * @param basis 整趟三态；任一卷被钳制则整趟记 CLAMPED，全空记 INVALID
 */
data class Split2Outcome(
    val volumes: List<Volume2>,
    val rejected: List<String>,
    val overlapTrimmed: Int,
    val basis: CutBasis2,
)
