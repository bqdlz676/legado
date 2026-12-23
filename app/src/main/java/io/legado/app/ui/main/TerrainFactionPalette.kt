package io.legado.app.ui.main

import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.globe.replay.FactionPalette

/**
 * 战役地形层 · 势力 / 阵容色 token 桥接（ui/main 独占）。
 *
 * 〔铁律〕势力色只从组件库 12 色 token 出口取，本层与渲染层都不许散落硬编码 hex；
 * 已知登记势力（马其顿 / 波斯 / 罗马 / 蒙古 …）走图例同表 [FactionPalette]，与沙盘 / 地球仪
 * 回放图例逐位一致；未登记势力按阵营序号在可上色 token 内确定性轮换，同一份战役两次出图
 * 取色逐位相同，不引入随机源。
 *
 * 〔与图例对齐〕[FactionPalette] 的私有登记表键名为本桥接层公开口径的子集；已知集在此按
 * 公开文档键名对齐一份只读名单，仅用于区分「已登记 / 待轮换」，第二套配色表不在此建立。
 */
object TerrainFactionPalette {

    /** 图例同表已登记势力键名（与 [FactionPalette] 私有登记表对齐；仅做归属判定，不另造色值）。 */
    private val KNOWN_FACTIONS: Set<String> = setOf(
        "macedon", "persia", "rome", "mongol", "carthage", "crusader", "viking",
        "spain", "arab", "ottoman", "byzantine", "frankish", "british", "egypt", "seljuk",
    )

    /**
     * 未登记势力轮换 token 表（全部取自 [ComponentTokens] 12 色出口）。
     * 顺序按视觉区分度排：朱砂 → 暖金 → 古铜 → 石青 → 灰褐 → 茶褐；超出 6 方循环复用。
     * 背景 / 遮罩 / 分隔线类 token 不上色，不进轮换表。
     */
    private val SIDE_TOKEN_CYCLE: List<Color> = listOf(
        ComponentTokens.textAccent,
        ComponentTokens.brandGold,
        ComponentTokens.brandCopper,
        ComponentTokens.stoneBlue,
        ComponentTokens.textTertiary,
        ComponentTokens.textSecondary,
    )

    /**
     * 阵营 → token 色。
     * @param sideId 阵营标识（对齐 sides[].id）；空串按未登记处理
     * @param ordinal 阵营序号（0 起）；未登记势力据此在轮换表内取色，负数回落首档
     */
    fun colorOf(sideId: String, ordinal: Int): Color {
        if (sideId.isNotBlank() && sideId in KNOWN_FACTIONS) {
            return Color(FactionPalette.tokenOf(sideId))
        }
        val index = if (ordinal < 0) 0 else ordinal
        return SIDE_TOKEN_CYCLE[index % SIDE_TOKEN_CYCLE.size]
    }

    /** 未登记阵营 / 中性落点的兜底 token：灰褐，不与朱砂 / 暖金抢视觉。 */
    fun neutralColor(): Color = ComponentTokens.textTertiary
}
