package io.legado.app.core.skin.palette

/**
 * 色板槽位枚举：底 / 面 / 主文 / 次文 / 描线 / 强调 / 警示，共七槽。
 *
 * 为什么只收这七槽：core 派生层只产出渲染主链路必需的角色色；既有 SkinPalette 的二十余细槽
 * （墨阶、金阶、粒子、辉光等）归 ui2 层消费，本件不重复展开。槽位顺序即色板遍历顺序，
 * 自检清单与回落表都按这份名单对齐。
 *
 * @property roleKey 稳定角色键，序列化 / 统计缺槽时用它，不依赖枚举序名。
 * @property label 中文角色名，仅用于审计展示，不参与取色。
 */
enum class PaletteSlot(
    val roleKey: String,
    val label: String,
) {
    /** 纸面底色：最大面积背景。 */
    BACKGROUND("background", "底"),

    /** 浮起面：卡片 / 面板叠在底之上。 */
    SURFACE("surface", "面"),

    /** 主文：正文一级文字。 */
    TEXT_PRIMARY("textPrimary", "主文"),

    /** 次文：辅助说明 / 二级文字。 */
    TEXT_SECONDARY("textSecondary", "次文"),

    /** 描线：细线 / 分隔 / 轮廓。 */
    STROKE("stroke", "描线"),

    /** 强调：accent 色，按钮 / 选中态 / 金笔点题。 */
    ACCENT("accent", "强调"),

    /** 警示：warn 色，提醒 / 异常态。 */
    WARN("warn", "警示");

    companion object {
        /** 全量槽位，顺序固定；测试与回落表按此名单核对，不允许缺槽。 */
        val ALL: List<PaletteSlot> = values().toList()

        /** 角色键反查；未知键回 null，由调用方决定回落，本件不猜角色。 */
        fun byRoleKey(key: String): PaletteSlot? = values().firstOrNull { it.roleKey == key }
    }
}
