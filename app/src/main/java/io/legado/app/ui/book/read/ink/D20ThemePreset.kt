package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * D20 阅读底色预设（X63）：四套成体系东方阅读底色，每套四值——纸色 / 墨色 / 金饰 / 次阶。
 *
 * 〔契约关系〕亮档预设四值不抄旧卡片契约 / 旧 ink token 的裸色值，统一从固定内置皮肤
 * [BuiltinSkins] 的色板槽位派生：纸色取 [SkinPalette.paperBase]、墨色取 [SkinPalette.textPrimary]、
 * 金饰取 [SkinPalette.gold1]、次阶取 [SkinPalette.textSecondary]。夜档预设不走暗皮肤槽位：
 * 四值由 [NightPaper.derive] 从日纸纸底 / 墨色按同色相压明度算式派生（见下 [nightPreset]），
 * 不手挑暗底 hex。本件不另立第二套色值源，色值全部为 0xAARRGGBB Long（纯 JVM 可算对比度，不碰 Compose）。
 *
 * 〔颗粒口径〕颗粒强度不在预设注册表落字段：derive 核心 [NightPalette.grainAlpha] 仍是夜纸颗粒
 * 真源值；预设侧旧镜像字段零消费，已删除，避免留一个没人读的字段。将来接颗粒层时从 derive 取值。
 *
 * 〔分层约束〕本件是纯数据注册表，不持 Context / View，也不读 `LocalSkin.current`：
 * CompositionLocal 只允许在 @Composable / 组合期由调用方求值；纯数据件取固定内置皮肤色板，
 * 不挂组合上下文。当前皮肤的实际覆盖由组合层控制器在组合期传入。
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
    /** 是否深色档：决定表面色派生方向。 */
    val isDark: Boolean,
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

    /**
     * 由固定内置皮肤色板装配一套预设：纸 / 墨 / 金 / 次阶取自绑定皮肤槽位，本件不内联裸 hex。
     * 为什么走内置皮肤而不是写死色值：换肤只改皮肤色板一处，预设跟随，避免同一纸面出现两套值。
     */
    private fun preset(
        skin: SkinSpec,
        id: String,
        label: String,
        isDark: Boolean,
    ): D20ThemePreset {
        // 纸 / 墨 / 金 / 次阶一一对应色板语义槽；槽位名即语义，渲染层不再各自判深浅。
        val p = skin.palette
        return D20ThemePreset(
            id = id,
            label = label,
            paper = p.paperBase,
            ink = p.textPrimary,
            gold = p.gold1,
            muted = p.textSecondary,
            isDark = isDark,
        )
    }

    /**
     * 夜档预设工厂：夜纸四色不由暗皮肤手挑，而由日纸纸底 / 墨色按 [NightPaper] 算式派生。
     * 为什么这样派生：同色相压明度能保证夜纸与日纸是同一张纸，不会夜读时换一种纸感；
     * 正文 / 次阶 / 金饰的对比度由算式按 WCAG 反解到门槛，不再靠手挑 hex 对账。
     */
    private fun nightPreset(
        id: String,
        label: String,
    ): D20ThemePreset {
        // 入参取日纸真源（纸底 / 正文墨 / 暖金）；金饰槽随日金色相，只抬到 ≥3:1。
        val derived = NightPaper.derive(
            dayPaper = ComponentPalette.BG_PAGE,
            dayInk = ComponentPalette.TEXT_PRIMARY,
            accentHint = ComponentPalette.BRAND_GOLD,
        )
        return D20ThemePreset(
            id = id,
            label = label,
            paper = derived.paper,
            ink = derived.ink,
            gold = derived.accent,
            muted = derived.secondary,
            isDark = true,
        )
    }

    /** 绢帛暖白：亮档基线，绑定宣纸素白内置皮肤；烛光 / 暗角 ON。 */
    val SILK_WARM_WHITE: D20ThemePreset = preset(
        skin = BuiltinSkins.ricePaperPure,
        id = "silk_warm_white",
        label = "绢帛暖白",
        isDark = false,
    )

    /** 夜读墨黑：日纸同色相派生夜纸；烛光 / 暗角 OFF。 */
    val NIGHT_INK_BLACK: D20ThemePreset = nightPreset(
        id = "night_ink_black",
        label = "夜读墨黑",
    )

    /**
     * 青灯石青：暗釉青灰页；绑定青瓷夜雨内置皮肤取青灰金 / 次阶。
     *
     * 〔已知例外 · 明暗口径〕本预设四值取自暗釉皮肤槽 [BuiltinSkins.celadonNightRain]
     * （皮肤 isDark=true），预设档位列 [D20ThemePreset.isDark] 与皮肤元数据是两件事：
     * 皮肤 isDark 仅供全局壳高光 alpha / 纸背阴影分支使用；阅读页明暗派生以预设 isDark 为准。
     * 待皮肤批次落地亮青瓷槽（方案 A）或产品核定暗釉定位（方案 B）后消除本例外。
     */
    val LAMP_STONE_BLUE: D20ThemePreset = preset(
        skin = BuiltinSkins.celadonNightRain,
        id = "lamp_stone_blue",
        label = "青灯石青",
        isDark = false,
    )

    /** 宣纸旧黄：旧纸黄底 + 深褐墨；绑定宣纸素白内置皮肤；仿古纸色，不加荧光白。 */
    val AGED_XUAN_PAPER: D20ThemePreset = preset(
        skin = BuiltinSkins.ricePaperPure,
        id = "aged_xuan_paper",
        label = "宣纸旧黄",
        isDark = false,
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
