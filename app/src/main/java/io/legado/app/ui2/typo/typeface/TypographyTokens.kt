package io.legado.app.ui2.typo.typeface

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.font.FontRole

/**
 * 五角色字体标识（规格切片-14「字体系统」逐字落地）。
 *
 * 五个角色与 [FontRole] 一一对应：正文 / 标题 / 注音小字 / 数字年份 / 等宽编号。
 * 本枚举只做 Compose 排版层的角色键；资产候选、体积红线、加载编排、兜底决策仍在
 * io.legado.app.ui.font（FontRole / FontRegistry / InkFontLoader）内收口，本层不重复造资产契约。
 */
enum class TypeRole { BODY, TITLE, LABEL, NUMBER, MONO }

/**
 * 族兜底类别，对齐 [io.legado.app.ui.font.FontFallbackKind]。
 *
 * 解析层按本枚举取 [InkFonts] 的对应槽位；内置子集未注入时各槽位已回落系统
 * serif / sans / sans-tabular / mono，本枚举值本身即「无字体资源时的合法兜底档」。
 */
enum class FamilyHint { SERIF, SERIF_BOLD, SANS, SANS_TABULAR, MONO }

/**
 * 单个字体角色的排版 token（族选择 + 字号 + 字重 + 字距 + OpenType 特性）。
 *
 * @param role 角色键。
 * @param fontRoleName 对齐 [FontRole] 枚举名，便于注册表 / 清单回查，不许本地另起别名。
 * @param familyHint 兜底族类别；解析层据此映射 [InkFonts] 槽位。
 * @param designSizeSp 设计基准字号（sp）；注音小字固定 10sp（规格），其余角色可被皮肤阶梯覆盖。
 * @param weight 字重。
 * @param letterSpacingEm 字距（em 语义，相对字号）；0 表示不额外加字距。
 * @param featureTags OpenType 特性标签；数字角色为 `tnum`（等宽数字，Tabular Nums）。
 * @param specNote 规格原文口径，留档便于回源对照。
 */
data class TypeRoleToken(
    val role: TypeRole,
    val fontRoleName: String,
    val familyHint: FamilyHint,
    val designSizeSp: Float,
    val weight: FontWeight,
    val letterSpacingEm: Float,
    val featureTags: List<String> = emptyList(),
    val specNote: String,
) {
    /** 特性设置串（CSS font-feature-settings 口径，供 [TextStyle.fontFeatureSettings] 取用）。 */
    val featureSettings: String
        get() = featureTags.joinToString(" ") { "'$it' on" }
}

/**
 * 落文 · 五角色字体 token 单源（切片-14）。
 *
 * 为什么再收一层：ui.font 模块管「资产能不能装上、装不上回落谁」，不管 Compose
 * TextStyle 的字号 / 字重 / 字距 / 特性；本对象把五角色的排版取值收口成唯一真值，
 * 各调用方只引用 token，禁止在组件内再写散落的 FontFamily 字面量或 sp 副本。
 *
 * 体积红线转发 [InkTokens.FONT_SUBSET_MAX_KB]（≤200KB），不在本层另立常量。
 */
object TypographyTokens {

    /** 正文（宋体）Noto Serif SC；font-display: swap；预载首屏子集 ≤ 200KB。 */
    val BODY: TypeRoleToken = TypeRoleToken(
        role = TypeRole.BODY,
        fontRoleName = FontRole.BODY_SERIF.name,
        familyHint = FamilyHint.SERIF,
        designSizeSp = 16f,
        weight = FontWeight.Normal,
        letterSpacingEm = 0.02f,
        specNote = "正文（宋体）Noto Serif SC，font-display: swap，预载首屏子集 ≤ 200KB",
    )

    /** 标题思源宋体 SemiBold；首屏阻塞；swap 过渡，不允许 FOIT。 */
    val TITLE: TypeRoleToken = TypeRoleToken(
        role = TypeRole.TITLE,
        fontRoleName = FontRole.TITLE_SERIF.name,
        familyHint = FamilyHint.SERIF_BOLD,
        designSizeSp = 18f,
        weight = FontWeight.SemiBold,
        letterSpacingEm = 0.01f,
        specNote = "标题 思源宋体 SemiBold，首屏阻塞、swap 不允许 FOIT",
    )

    /** 注音小字 Noto Sans SC Light 10sp；延迟加载。 */
    val LABEL: TypeRoleToken = TypeRoleToken(
        role = TypeRole.LABEL,
        fontRoleName = FontRole.LABEL_SANS.name,
        familyHint = FamilyHint.SANS,
        designSizeSp = FontRole.LABEL_SANS_SIZE_SP.toFloat(),
        weight = FontWeight.Light,
        letterSpacingEm = 0.02f,
        specNote = "注音小字 Noto Sans SC Light 10sp，延迟加载",
    )

    /** 数字 / 年份 Inter Tabular Nums；极小子集 only numbers；tnum 等宽数字特性。 */
    val NUMBER: TypeRoleToken = TypeRoleToken(
        role = TypeRole.NUMBER,
        fontRoleName = FontRole.NUMBER_TABULAR.name,
        familyHint = FamilyHint.SANS_TABULAR,
        designSizeSp = 13f,
        weight = FontWeight.Normal,
        letterSpacingEm = 0f,
        featureTags = listOf("tnum"),
        specNote = "数字/年份 Inter Tabular Nums，极小子集 only numbers",
    )

    /** 等宽（ID / 编号）JetBrains Mono；按需加载。 */
    val MONO: TypeRoleToken = TypeRoleToken(
        role = TypeRole.MONO,
        fontRoleName = FontRole.MONO.name,
        familyHint = FamilyHint.MONO,
        designSizeSp = 12f,
        weight = FontWeight.Normal,
        letterSpacingEm = 0f,
        specNote = "等宽（ID/编号）JetBrains Mono，按需加载",
    )

    /** 五角色全表，供遍历校验 / 契约测试。 */
    val all: List<TypeRoleToken> = listOf(BODY, TITLE, LABEL, NUMBER, MONO)

    /** 正文首屏子集体积红线（KB），转发 [InkTokens.FONT_SUBSET_MAX_KB]。 */
    const val SUBSET_MAX_KB: Double = InkTokens.FONT_SUBSET_MAX_KB

    /**
     * 解析角色对应的 Compose 族：优先内置子集槽位；缺失 / 超体积 / 损坏 / 未初始化时，
     * [InkFonts] 各取用侧已回落系统 serif / sans / mono，不崩、不出空白字。
     */
    fun resolveFamily(token: TypeRoleToken): FontFamily = when (token.familyHint) {
        FamilyHint.SERIF -> InkFonts.composeFamily
        FamilyHint.SERIF_BOLD -> InkFonts.composeTitleFamily
        FamilyHint.SANS -> InkFonts.composeSansFamily
        FamilyHint.SANS_TABULAR -> InkFonts.composeNumberFamily
        FamilyHint.MONO -> InkFonts.composeMonoFamily
    }

    /**
     * 由角色拼一套基础 [TextStyle]；颜色、行高由调用方按皮肤 / 场景覆盖，
     * 族 / 字重 / 字距 / 数字特性一律来自 token，调用点不再内联。
     *
     * @param sizeSp 覆盖字号；缺省取 token 设计字号。
     */
    fun toTextStyle(
        token: TypeRoleToken,
        color: Color,
        sizeSp: Float = token.designSizeSp,
    ): TextStyle = TextStyle(
        color = color,
        fontFamily = resolveFamily(token),
        fontSize = sizeSp.sp,
        fontWeight = token.weight,
        letterSpacing = (sizeSp * token.letterSpacingEm).sp,
        fontFeatureSettings = token.featureSettings,
    )
}
