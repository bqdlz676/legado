package io.legado.app.ui2.skin.spec

import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.model.SkinMaterial
import io.legado.app.ui2.skin.model.SkinMotion
import io.legado.app.ui2.skin.model.SkinPalette

/**
 * 三套内置皮肤：绢帛墨金（暗）、青瓷夜雨（暗）、宣纸素白（亮）。
 * 每套 26 个色槽一个不缺，颜色取向见各属性 KDoc。
 */
object BuiltinSkins {

    /**
     * 绢帛墨金：暗底绢帛，暖金描边，墨色五阶由沉到浮。
     *
     * 〔边界 · 不是阅读夜纸真源〕本皮肤是皮肤系统（26 槽）的默认暗皮肤，槽位服务皮肤层自身表面
     * （书架 / 面板 / 材质预览）与预设缺省回落；阅读页夜纸 / 夜墨唯一真源是 NightPaper.derive 经
     * D20 预设注册表下发，禁止把本槽位的 paperBase / textPrimary 当第二套阅读夜色取用。
     * 皮肤系统整体保留，不为夜纸统一裁掉。
     */
    val silkInkGold: SkinSpec = SkinSpec(
        id = SkinId("silk-ink-gold"),
        name = "绢帛墨金",
        isDark = true,
        palette = SkinPalette(
            ink1 = 0xFF0E0C08,
            ink2 = 0xFF1B1812,
            ink3 = 0xFF2E281D,
            ink4 = 0xFF453D2C,
            ink5 = 0xFF5E523B,
            gold1 = 0xFFD9B45C,
            gold2 = 0xFFB8913F,
            gold3 = 0xFF8A6A2A,
            paperBase = 0xFF2A2419,
            paperRaised = 0xFF38301F,
            paperSunken = 0xFF1F1B12,
            surfaceOverlay = 0x33000000,
            strokeHairline = 0x33D9B45C,
            strokeStrong = 0xFFB8913F,
            textPrimary = 0xFFF2E8D0,
            textSecondary = 0xFFC9BC9C,
            textTertiary = 0xFF8E8163,
            accent = 0xFFD9B45C,
            warn = 0xFFE08A4A,
            success = 0xFF7FA86A,
            info = 0xFF6E9BB8,
            scrim = 0xCC14100A,
            glowWarm = 0x66D9B45C,
            glowCool = 0x226E9BB8,
            particleInk = 0xFF2E281D,
            particleGold = 0xFFD9B45C,
        ),
        material = SkinMaterial(
            silkWeaveDensity = 0.6f,
            silkOpacity = 0.18f,
            blurRadius = 12f,
            blurEnabled = true,
            paperGrain = 0.25f,
            terrainRelief = 0.35f,
        ),
        motion = SkinMotion(
            springStiffness = 380f,
            springDamping = 0.7f,
            durationShort = 150,
            durationMedium = 250,
            durationLong = 400,
            particleBudget = 64,
            particleBudgetLowEnd = 24,
            blurBudgetLowEnd = false,
            reduced = false,
        ),
        type = SkinType(
            fontFamilyRes = "serif",
            scale = 1f,
            lineHeight = 1.6f,
            letterSpacing = 0.02f,
            displayWeight = 700,
            bodyWeight = 400,
        ),
    )

    /**
     * 青瓷夜雨：暗釉灰绿，雨雾冷光，描金退为青灰三线。
     *
     * 〔已知例外 · 被亮档预设借用〕本暗釉槽（isDark=true）被 LAMP_STONE_BLUE 亮档预设
     * （预设 isDark=false）借用取青灰金 / 次阶，明暗错配属已登记例外；豁免口径与根治路径见
     * D20ThemePreset.kt 的 LAMP_STONE_BLUE KDoc 与 reports/决议表-皮肤明暗与AGED-20261216.md
     * 裁定 1。本槽 isDark 必须跟随自身色板（深底浅字），禁止翻成 false；不换槽、不拆绑定。
     */
    val celadonNightRain: SkinSpec = SkinSpec(
        id = SkinId("celadon-night-rain"),
        name = "青瓷夜雨",
        isDark = true,
        palette = SkinPalette(
            ink1 = 0xFF0B110F,
            ink2 = 0xFF151F1C,
            ink3 = 0xFF22302B,
            ink4 = 0xFF33463F,
            ink5 = 0xFF476056,
            gold1 = 0xFF9DB8AE,
            gold2 = 0xFF7A968B,
            gold3 = 0xFF5A756B,
            paperBase = 0xFF1E2A26,
            paperRaised = 0xFF293833,
            paperSunken = 0xFF16201D,
            surfaceOverlay = 0x26101A17,
            strokeHairline = 0x339DB8AE,
            strokeStrong = 0xFF7A968B,
            textPrimary = 0xFFE4EFEA,
            textSecondary = 0xFFB7CBC2,
            textTertiary = 0xFF7E968D,
            accent = 0xFF9DB8AE,
            warn = 0xFFD99A6A,
            success = 0xFF86B88F,
            info = 0xFF82AFC4,
            scrim = 0xCC0E1714,
            glowWarm = 0x33D99A6A,
            glowCool = 0x5582AFC4,
            particleInk = 0xFF22302B,
            particleGold = 0xFF9DB8AE,
        ),
        material = SkinMaterial(
            silkWeaveDensity = 0.55f,
            silkOpacity = 0.15f,
            blurRadius = 10f,
            blurEnabled = true,
            paperGrain = 0.3f,
            terrainRelief = 0.3f,
        ),
        motion = SkinMotion(
            springStiffness = 320f,
            springDamping = 0.75f,
            durationShort = 160,
            durationMedium = 260,
            durationLong = 420,
            particleBudget = 56,
            particleBudgetLowEnd = 20,
            blurBudgetLowEnd = true,
            reduced = false,
        ),
        type = SkinType(
            fontFamilyRes = "serif",
            scale = 1f,
            lineHeight = 1.65f,
            letterSpacing = 0.015f,
            displayWeight = 600,
            bodyWeight = 400,
        ),
    )

    /** 宣纸素白：亮底暖白，淡墨细描，金墨仅作点题。 */
    val ricePaperPure: SkinSpec = SkinSpec(
        id = SkinId("rice-paper-pure"),
        name = "宣纸素白",
        isDark = false,
        palette = SkinPalette(
            ink1 = 0xFF1A1712,
            ink2 = 0xFF2E2922,
            ink3 = 0xFF4A4237,
            ink4 = 0xFF6E6354,
            ink5 = 0xFF9A8E7A,
            gold1 = 0xFFA8823C,
            gold2 = 0xFF8A6A2E,
            gold3 = 0xFF6B5223,
            paperBase = 0xFFF6F1E6,
            paperRaised = 0xFFFCF8EF,
            paperSunken = 0xFFEDE5D3,
            surfaceOverlay = 0x14000000,
            strokeHairline = 0x2DA8823C,
            strokeStrong = 0xFF8A6A2E,
            textPrimary = 0xFF221D15,
            textSecondary = 0xFF554C3D,
            textTertiary = 0xFF8A7E68,
            accent = 0xFFA8823C,
            warn = 0xFFB86432,
            success = 0xFF5E8A4E,
            info = 0xFF4E7E9E,
            scrim = 0x55EDE5D3,
            glowWarm = 0x33A8823C,
            glowCool = 0x224E7E9E,
            particleInk = 0xFF4A4237,
            particleGold = 0xFFA8823C,
        ),
        material = SkinMaterial(
            silkWeaveDensity = 0.5f,
            silkOpacity = 0.12f,
            blurRadius = 8f,
            blurEnabled = true,
            paperGrain = 0.2f,
            terrainRelief = 0.25f,
        ),
        motion = SkinMotion(
            springStiffness = 360f,
            springDamping = 0.7f,
            durationShort = 140,
            durationMedium = 240,
            durationLong = 380,
            particleBudget = 64,
            particleBudgetLowEnd = 24,
            blurBudgetLowEnd = false,
            reduced = false,
        ),
        type = SkinType(
            fontFamilyRes = "serif",
            scale = 1f,
            lineHeight = 1.7f,
            letterSpacing = 0.02f,
            displayWeight = 600,
            bodyWeight = 400,
        ),
    )

    /** 注册表消费的全量列表。 */
    val all: List<SkinSpec> = listOf(silkInkGold, celadonNightRain, ricePaperPure)
}
