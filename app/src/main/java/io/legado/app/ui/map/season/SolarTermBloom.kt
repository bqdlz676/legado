package io.legado.app.ui.map.season

import io.legado.app.core.world.Season
import io.legado.app.core.world.SolarTerm

/**
 * 大观园物候阶段：春桃、夏荷、秋菊、冬雪四组关键帧。
 *
 * 口径（规格 MAP-SEASON-01「大观园春桃夏荷秋菊冬雪映射二十四节气」）：
 * 每个阶段挂一个花卉素材键与直显名；素材键供管线取帧，直显名供卡片展示，两列互不推导。
 */
enum class BloomStage(
    /** 阶段 wire 键，小写蛇形，供装配侧对齐。 */
    val wire: String,
    /** 物候直显名。 */
    val label: String,
    /** 花卉关键帧素材键。 */
    val flowerToken: String,
    /** 归属气象季节。 */
    val season: Season,
) {
    /** 春桃：立春至谷雨。 */
    PEACH("peach", "春桃", "peach_blossom", Season.SPRING),

    /** 夏荷：立夏至大暑。 */
    LOTUS("lotus", "夏荷", "lotus", Season.SUMMER),

    /** 秋菊：立秋至霜降。 */
    CHRYSANTHEMUM("chrysanthemum", "秋菊", "chrysanthemum", Season.AUTUMN),

    /** 冬雪：立冬至大寒。 */
    SNOW("snow", "冬雪", "snowflake", Season.WINTER);
}

/**
 * 二十四节气 → 大观园物候阶段注册表（纯 JVM，有序）。
 *
 * 完整映射表（与实现同源，按农历时序排列，每季六节）：
 * - 春桃 PEACH：立春、雨水、惊蛰、春分、清明、谷雨
 * - 夏荷 LOTUS：立夏、小满、芒种、夏至、小暑、大暑
 * - 秋菊 CHRYSANTHEMUM：立秋、处暑、白露、秋分、寒露、霜降
 * - 冬雪 SNOW：立冬、小雪、大雪、冬至、小寒、大寒
 *
 * 节气枚举顺序复用 core [SolarTerm]，本件不另立一份节气清单，避免两份表漂移。
 */
object SolarTermBloom {

    /** 节气 → 物候阶段；由 core 季节归属一次性派生，查表不分支。 */
    private val termToStage: Map<SolarTerm, BloomStage> =
        SolarTerm.entries.associateWith { stageForSeason(it.season) }

    /** 归属某季节的阶段唯一对应。 */
    private fun stageForSeason(season: Season): BloomStage = when (season) {
        Season.SPRING -> BloomStage.PEACH
        Season.SUMMER -> BloomStage.LOTUS
        Season.AUTUMN -> BloomStage.CHRYSANTHEMUM
        Season.WINTER -> BloomStage.SNOW
    }

    /** 二十四节气全表，按农历时序排列，固定 24 项。 */
    fun terms(): List<SolarTerm> = SolarTerm.entries

    /** 节气总数：固定 24。 */
    fun count(): Int = SolarTerm.entries.size

    /** 按节气查物候阶段。 */
    fun stageOf(term: SolarTerm): BloomStage = termToStage.getValue(term)

    /** 按季节查物候阶段。 */
    fun stageFor(season: Season): BloomStage = stageForSeason(season)

    /**
     * 按节气直显名查阶段；大小写与前后空白不敏感。
     * 认不出回落 [BloomStage.PEACH]（内置默认春桃阶段），不抛穿透、不塞错配物象。
     */
    fun byLabel(name: String?): BloomStage {
        val raw = name?.trim().orEmpty()
        return SolarTerm.entries.firstOrNull { it.label == raw }
            ?.let { termToStage[it] }
            ?: BloomStage.PEACH
    }

    /** 按节气 wire 键查阶段；认不出返 null，由调用侧决定是否回落。 */
    fun byWire(wire: String?): BloomStage? {
        val term = SolarTerm.fromWire(wire) ?: return null
        return termToStage[term]
    }

    /** 按节气序号查阶段；越界回落春桃。序号从 0 起，对应 [terms] 排列。 */
    fun byIndex(index: Int): BloomStage {
        val term = SolarTerm.entries.getOrNull(index) ?: return BloomStage.PEACH
        return termToStage.getValue(term)
    }
}
