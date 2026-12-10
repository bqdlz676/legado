package io.legado.app.ui.font

/**
 * 字体子集体积预算裁决：输入模型、常量表与裁决分型（WB13）。
 *
 * 为什么存在：A8 性能红线要求「字体子集 ≤200KB」（`docs/落文-规矩总纲.md:51`）。
 * 本件只做纯计算裁决——给定一个待打包子集的规模与压缩后体积，裁定「可接受 /
 * 需裁剪到 N 字 / 拒绝」；不解析字体文件、不读文件系统、不持有平台类型、不读全局状态。
 * 字符级选入规划归 core 侧 `io.legado.app.core.font.FontSubsetBudget`，本件只对
 * 已成形的候选子集做体积预算裁决，两件职责不重叠（见报告冲突矩阵）。
 */
object FontSubsetBudget {

    /** A8 红线：字体子集压缩后体积上限（字节），口径出自 `docs/落文-规矩总纲.md:51`。 */
    const val BUDGET_BYTES: Long = 200L * 1024

    /**
     * 安全余量（兜底常量，规格未给数值）：[FontSubsetVerdict.Accepts] 余量低于此值记「贴线」。
     * 取值 16KB 为工程兜底，预留 woff2 打包对齐、度量表与渲染期快照偏差；不是规格红线，
     * 规格只给 200KB 上限本身。
     */
    const val SAFETY_MARGIN_BYTES: Long = 16L * 1024

    /**
     * 最小保留字形下限（字）：ASCII 可打印 95 字 + 六个全角常用标点的强制骨架计数。
     * 字形数已落入此下限附近时，裁字无法再让出体积，超限落拒绝分支。
     * 计数口径对齐 core 侧 `FontSubsetBudget.FORCED_CHARS`，本件只留计数、不复制字符表。
     */
    const val MINIMAL_GLYPH_FLOOR: Int = 101

    /** 压缩率合法下限（不含）：压缩后字节 / 原始字节必须大于 0。 */
    const val COMPRESSION_RATIO_LOWER: Double = 0.0

    /** 压缩率合法上限（含）：压缩后体积不可能大于原始体积。 */
    const val COMPRESSION_RATIO_UPPER: Double = 1.0
}

/**
 * 字形复杂度档：由调用方按轮廓密度显式给出，裁决器只留痕与回传，
 * 不内置「复杂度 → 字节系数」的经验折算。
 */
enum class GlyphComplexity {
    /** 简单轮廓：直线与少量曲线，笔画规整。 */
    SIMPLE,

    /** 中等轮廓：常规汉字笔画密度。 */
    MODERATE,

    /** 复杂轮廓：多闭合路径、嵌套与密集细节。 */
    COMPLEX,
}

/**
 * 裁决原因码：每个拒绝分支一枚显式码；不存在 null、不存在静默降级、不存在空白态。
 */
enum class BudgetReason {
    /** 字符集规模 ≤0：没有可裁决的字符，不产出空集假装成功。 */
    ZERO_CHARSET,

    /** 字形数为负：入参非法，交调用方修正数据源。 */
    NEGATIVE_GLYPH_COUNT,

    /** 压缩后字节为负：入参非法，字节计数不可为负。 */
    NEGATIVE_COMPRESSED_BYTES,

    /** 压缩率不在 (0, 1]：折算口径非法，拒绝估算。 */
    INVALID_COMPRESSION_RATIO,

    /** 裁字无空间：字形已到强制骨架下限，或单字均摊已超预算，裁字救不回体积。 */
    NO_TRIM_HEADROOM,
}

/**
 * 待裁决子集候选（不可变输入快照）。
 *
 * @param charsetSize 字符集规模（去重后码点数）；≤0 落 [BudgetReason.ZERO_CHARSET]。
 * @param glyphCount 已收录字形数；<0 落 [BudgetReason.NEGATIVE_GLYPH_COUNT]。
 * @param compressedBytes 打包压缩后字节数；<0 落 [BudgetReason.NEGATIVE_COMPRESSED_BYTES]。
 * @param hasCff 是否 CFF/OTF 轮廓（false 为 TrueType 轮廓）；仅作轮廓类别留痕，不参与经验折算。
 * @param complexity 字形复杂度档，见 [GlyphComplexity]。
 */
data class FontSubsetCandidate(
    val charsetSize: Int,
    val glyphCount: Int,
    val compressedBytes: Long,
    val hasCff: Boolean,
    val complexity: GlyphComplexity,
)

/**
 * 子集预算裁决结论（sealed 分型）：三档可裁定分支 + 带原因码的拒绝分支；
 * 每个边界都进显式分支，原因与明细随分支一并带回。
 */
sealed interface FontSubsetVerdict {

    /**
     * 可接受：压缩后体积在 A8 红线内。
     *
     * @param compressedBytes 候选压缩后字节数（原样回传）。
     * @param budgetBytes 本次裁定使用的预算上限（字节）。
     * @param marginBytes 估算余量 = 预算上限 − 压缩后字节；≥0。
     * @param isTight 余量低于 [FontSubsetBudget.SAFETY_MARGIN_BYTES] 记贴线，提醒接线侧留打包余量。
     * @param estimatedUncompressedBytes 估算原始字节 = 压缩后字节 ÷ 入参压缩率，仅供接线侧参考。
     * @param complexity 候选字形复杂度档（原样回传）。
     * @param hasCff 候选轮廓类别（原样回传）。
     */
    data class Accepts(
        val compressedBytes: Long,
        val budgetBytes: Long,
        val marginBytes: Long,
        val isTight: Boolean,
        val estimatedUncompressedBytes: Long,
        val complexity: GlyphComplexity,
        val hasCff: Boolean,
    ) : FontSubsetVerdict

    /**
     * 需裁剪：超限但仍有裁字空间，给出建议字符集上限。
     *
     * @param currentBytes 候选当前压缩后字节数。
     * @param budgetBytes 预算上限（字节）。
     * @param suggestedCharLimit 建议字符集上限（字），按当前每字均摊字节线性折算、向下取整。
     * @param bytesPerChar 当前每字均摊压缩字节（字节 / 字），供接线侧复核折算口径。
     * @param excessBytes 超出预算的字节数 = 当前字节 − 预算上限；>0。
     * @param estimatedUncompressedBytes 估算原始字节 = 压缩后字节 ÷ 入参压缩率，仅供接线侧参考。
     * @param charsetSize 候选字符集规模（原样回传）。
     * @param hasCff 候选轮廓类别（原样回传）。
     */
    data class NeedsSubset(
        val currentBytes: Long,
        val budgetBytes: Long,
        val suggestedCharLimit: Int,
        val bytesPerChar: Double,
        val excessBytes: Long,
        val estimatedUncompressedBytes: Long,
        val charsetSize: Int,
        val hasCff: Boolean,
    ) : FontSubsetVerdict

    /**
     * 拒绝：入参非法或裁字无空间，[reason] 为结构化原因码，[detail] 为可读说明。
     *
     * @param reason 拒绝原因码，见 [BudgetReason]。
     * @param detail 可读说明，带回触发分支的关键数值，便于上层定位数据源问题。
     * @param charsetSize 候选字符集规模（原样回传；非法时保留原值）。
     * @param glyphCount 候选字形数（原样回传；非法时保留原值）。
     * @param compressedBytes 候选压缩后字节数（原样回传；非法时保留原值）。
     */
    data class Rejected(
        val reason: BudgetReason,
        val detail: String,
        val charsetSize: Int,
        val glyphCount: Int,
        val compressedBytes: Long,
    ) : FontSubsetVerdict
}
