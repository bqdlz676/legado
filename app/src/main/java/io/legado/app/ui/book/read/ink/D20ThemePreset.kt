package io.legado.app.ui.book.read.ink

import io.legado.app.core.compute.card.CardCommandBuilder

/**
 * D20 阅读底色预设（X63）：四套成体系东方阅读底色，每套四值——纸色 / 墨色 / 金饰 / 次阶。
 *
 * 〔契约关系〕默认预设「绢帛暖白」直取卡片契约四色（[CardCommandBuilder.COLOR_PAPER] /
 * [COLOR_INK] / [COLOR_GOLD] / [COLOR_MUTED]），与 `EasternTokens` 同一真值源；
 * 其余三套在同体系内派生适配：深色档金饰抬亮、次阶提亮保对比度，浅色档金饰压深保可读。
 * 本件不另立第二套色值源，色值全部为 0xAARRGGBB Long（纯 JVM 可算对比度，不碰 Compose）。
 *
 * 〔对比度口径〕WCAG 2.1 相对亮度对比度（[InkChromeContrast.contrastRatio]）：
 * 正文墨色门槛 AAA 7:1，次阶文字门槛 AA 4.5:1；金饰是描边 / 辉光用途（面板金边、进度金线），
 * 不承担正文文字，深色档单独抬亮避免夜纸上发暗，浅色档允许低于正文门槛。
 *
 * 〔不变式〕本件是纯数据注册表，不持 Context / View；未知 id 回落 [D20ThemePresets.DEFAULT]，
 * 不在此抛异常；既有 [ReaderTheme] 五档（纸白 / 护眼 / 暗色 / 纯黑 / 烛光）与 [D20ThemeState]
 * 夜档派生链路保留不动，本预设是其上的用户显式覆盖层。
 */
data class D20ThemePreset(
    /** 持久化与注册表用稳定 id（落偏好键，不改文案）。 */
    val id: String,
    /** 面板展示名（中文）。 */
    val label: String,
    /** 纸色（页面底色，0xAARRGGBB）。 */
    val paper: Long,
    /** 墨色（正文文字，0xAARRGGBB）。 */
    val ink: Long,
    /** 金饰（描边 / 金线 / 辉光，0xAARRGGBB）。 */
    val gold: Long,
    /** 次阶（次级文字 / 说明，0xAARRGGBB）。 */
    val muted: Long,
    /** 是否深色档：决定表面色派生方向与颗粒强度。 */
    val isDark: Boolean,
    /** 纸面颗粒强度（夜档更低，避免颗粒在深底上显脏）。 */
    val grainAlpha: Float,
) {

    /** 墨色 / 纸底对比度（WCAG，1..21）。 */
    val inkContrast: Double
        get() = InkChromeContrast.contrastRatio(ink.toArgbInt(), paper.toArgbInt())

    /** 次阶 / 纸底对比度。 */
    val mutedContrast: Double
        get() = InkChromeContrast.contrastRatio(muted.toArgbInt(), paper.toArgbInt())

    /** 金饰 / 纸底对比度（描边用途，非正文门槛）。 */
    val goldContrast: Double
        get() = InkChromeContrast.contrastRatio(gold.toArgbInt(), paper.toArgbInt())
}

/** 四套预设注册表：唯一取用处；面板遍历 [ALL]，持久化 id 经 [byId] 反查。 */
object D20ThemePresets {

    /** 绢帛暖白：契约四色基线；烛光 / 暗角 ON，颗粒日纸档。 */
    val SILK_WARM_WHITE: D20ThemePreset = D20ThemePreset(
        id = "silk_warm_white",
        label = "绢帛暖白",
        paper = CardCommandBuilder.COLOR_PAPER,
        ink = CardCommandBuilder.COLOR_INK,
        gold = CardCommandBuilder.COLOR_GOLD,
        muted = CardCommandBuilder.COLOR_MUTED,
        isDark = false,
        grainAlpha = InkTokens.NOISE_ALPHA,
    )

    /**
     * 夜读墨黑：暖调近黑底 + 暖白正文；金饰抬亮到 #D9B86A（契约金在黑底上偏暗，
     * 直接用会像断墨描边），次阶提暖灰；烛光 / 暗角 OFF，颗粒夜档。
     */
    val NIGHT_INK_BLACK: D20ThemePreset = D20ThemePreset(
        id = "night_ink_black",
        label = "夜读墨黑",
        paper = 0xFF161310L,
        ink = 0xFFF3ECDDL,
        gold = 0xFFD9B86AL,
        muted = 0xFFB0A592L,
        isDark = true,
        grainAlpha = InkTokens.NOISE_ALPHA * 0.6f,
    )

    /** 青灯石青：浅青灰纸 + 深石青墨；金饰压深到 #8A6A28（浅青底上亮金发飘），次阶青灰。 */
    val LAMP_STONE_BLUE: D20ThemePreset = D20ThemePreset(
        id = "lamp_stone_blue",
        label = "青灯石青",
        paper = 0xFFDDE8E3L,
        ink = 0xFF1E3A35L,
        gold = 0xFF8A6A28L,
        muted = 0xFF4F6B63L,
        isDark = false,
        grainAlpha = InkTokens.NOISE_ALPHA,
    )

    /** 宣纸旧黄：旧纸黄底 + 深褐墨；金饰压深，次阶棕褐；仿古纸色，不加荧光白。 */
    val AGED_XUAN_PAPER: D20ThemePreset = D20ThemePreset(
        id = "aged_xuan_paper",
        label = "宣纸旧黄",
        paper = 0xFFEFE2BDL,
        ink = 0xFF352617L,
        gold = 0xFF9A7428L,
        muted = 0xFF6B5836L,
        isDark = false,
        grainAlpha = InkTokens.NOISE_ALPHA,
    )

    /** 全部预设；顺序即面板陈列顺序。 */
    val ALL: List<D20ThemePreset> = listOf(
        SILK_WARM_WHITE,
        NIGHT_INK_BLACK,
        LAMP_STONE_BLUE,
        AGED_XUAN_PAPER,
    )

    /** 默认预设：绢帛暖白（契约基线，与 [ReaderTheme.DEFAULT] 同日纸口径）。 */
    val DEFAULT: D20ThemePreset = SILK_WARM_WHITE

    /**
     * 按 id 取预设；null / 空白 / 未登记 id / 损坏值一律回落 [DEFAULT]，不在此抛异常。
     * 这是偏好坏值的第二道兜底（第一道在 [D20PresetPrefStore.readPresetId] 挡空串）。
     */
    fun byId(id: String?): D20ThemePreset =
        ALL.firstOrNull { it.id == id?.trim() } ?: DEFAULT
}

/** ARGB Long → Int（取低 32 位），供对比度 / View 色值接口使用。 */
internal fun Long.toArgbInt(): Int = (this and 0xFFFFFFFFL).toInt()
