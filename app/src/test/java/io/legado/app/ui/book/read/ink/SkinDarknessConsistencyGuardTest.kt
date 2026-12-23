package io.legado.app.ui.book.read.ink

import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 皮肤槽 ↔ 预设明暗一致性守卫（纯 JVM，不碰 Android / Compose）。
 *
 * 〔守卫口径〕经 `preset()` 工厂绑定内置皮肤槽装配的预设，绑定皮肤的 `isDark` 与预设自身
 * `isDark` 应同向；方向不一致即注册表层错配，本守卫断言红。夜档预设 `NIGHT_INK_BLACK`
 * 由 `NightPaper.derive` 派生，不经皮肤槽，不在本守卫范围。
 *
 * 〔已登记例外 · 豁免清单〕`lamp_stone_blue`（青灯石青）：四值取自暗釉槽
 * [BuiltinSkins.celadonNightRain]（皮肤 isDark=true），预设档位仍为亮档 isDark=false。
 * 与决议表裁定 1（C+ 最小止损：不翻标记、不换槽）一致；待皮肤批次落地亮青瓷槽（方案 A）
 * 或产品核定暗釉定位（方案 B）后，从 [documentedExceptions] 移除该条目并转为同向断言。
 * 依据：`reports/决议表-皮肤明暗与AGED-20261216.md` §2.3 / §2.4。
 */
class SkinDarknessConsistencyGuardTest {

    /**
     * 预设 id → 走皮肤槽装配时绑定的内置皮肤（镜像 `preset(skin = ...)` 装配关系）。
     * 夜档派生预设（`nightPreset()`）不进本表。
     */
    private val skinBoundByPresetId: Map<String, SkinSpec> = mapOf(
        "silk_warm_white" to BuiltinSkins.ricePaperPure,
        "lamp_stone_blue" to BuiltinSkins.celadonNightRain,
        "aged_xuan_paper" to BuiltinSkins.ricePaperPure,
    )

    /**
     * 已登记明暗例外：预设 id → 登记口径（皮肤 isDark 与预设 isDark）。
     * 新增例外必须先在决议表登记裁定口径后再入本表；方案 A/B 落地后逐条移除。
     */
    private val documentedExceptions: Map<String, Pair<Boolean, Boolean>> = mapOf(
        // 裁定 1 · 孤例：暗釉槽被亮档预设借用；皮肤 true / 预设 false，暂不翻转、不换槽。
        "lamp_stone_blue" to (true to false),
    )

    /** 不经皮肤槽的夜档派生预设 id（NightPaper.derive 链路），守卫跳过。 */
    private val nightDerivedPresetIds: Set<String> = setOf("night_ink_black")

    @Test
    fun `皮肤槽预设与绑定皮肤明暗同向 豁免清单外不允许错配`() {
        D20ThemePresets.ALL.forEach { preset ->
            if (preset.id in nightDerivedPresetIds) return@forEach
            val skin = requireNotNull(skinBoundByPresetId[preset.id]) {
                "预设 ${preset.id} 的皮肤槽装配未登记进守卫镜像表"
            }
            val exception = documentedExceptions[preset.id]
            if (exception != null) {
                val (skinDark, presetDark) = exception
                assertEquals("例外 ${preset.id} 皮肤明暗标记漂移", skinDark, skin.isDark)
                assertEquals("例外 ${preset.id} 预设明暗标记漂移", presetDark, preset.isDark)
                assertTrue("例外 ${preset.id} 错配方向应与登记口径一致", skin.isDark != preset.isDark)
            } else {
                assertEquals("预设 ${preset.id} 与绑定皮肤明暗错配（应同向）",
                    preset.isDark, skin.isDark)
            }
        }
    }

    @Test
    fun `豁免清单只登记决议表裁定的青灯石青孤例`() {
        // 防止新错配被随手塞进豁免清单；除已登记例外外，其余皮肤槽预设必须同向。
        assertEquals(
            "豁免清单出现未登记例外；新增例外须先回决议表裁定",
            setOf("lamp_stone_blue"),
            documentedExceptions.keys,
        )
    }

    @Test
    fun `镜像表覆盖全部走皮肤槽预设 夜档派生不进表`() {
        val skinSlotIds = D20ThemePresets.ALL
            .map { it.id }
            .filter { it !in nightDerivedPresetIds }
            .toSet()
        assertEquals("守卫镜像表与注册表皮肤槽条目不一致", skinSlotIds, skinBoundByPresetId.keys)
    }
}
