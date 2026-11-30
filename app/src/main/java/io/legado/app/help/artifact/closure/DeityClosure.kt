package io.legado.app.help.artifact.closure

import io.legado.app.help.artifact.entry.ArtifactEntry
import io.legado.app.help.artifact.provider.ArtifactSeedSource
import io.legado.app.help.artifact.provider.InMemoryArtifactSeedSource
import io.legado.app.help.bubble.contract.Action

/**
 * 切片-27 §九 双向闭环策略（C-33 正向筛神 / C-34 反向定位 / C-37 闭环兜底）。
 *
 * 唯一映射源：道相五方锚点 / 节气盘 / 消息卦条只挂 A 组 18–27 十条五帝五神；
 * 其余 36 条（祀典群神、九歌神系、道教骨架、民间骨架）只在阅读侧气泡 / 名物卡可达，
 * 不占球面、不出「观」反跳。本层不造第二张神 ↔ 锚点映射表，锚点坐标单源在此。
 *
 * 纯 JVM：不 import Android / Compose；锚点坐标为方位示意（tier3，冲突 15），
 * 中央黄帝 / 后土复用既有中原锚点 34N/112E，不造第六锚点。
 */
object DeityClosure {

    /** 道相反跳相位键（§9.2.2 extra `phase=cosmo`）。 */
    const val PHASE_COSMO: String = "cosmo"

    /** 神仙类别 wire（D16 第 18 类；动作 type 固定 "deity"，不带四体系 wire）。 */
    const val DEITY_TYPE: String = "deity"

    /** 既有中原锚点纬度（冲突 15；中央土组高亮落点，不新造锚点）。 */
    const val CENTRAL_LAT: Double = 34.0

    /** 既有中原锚点经度（冲突 15）。 */
    const val CENTRAL_LNG: Double = 112.0

    /** 闭环十条：deity-18 … deity-27（五帝五神；种子序与 §八 清单逐字对齐）。 */
    val CLOSURE_IDS: Set<String> = (18..27).map { "deity-$it" }.toSet()

    /**
     * 五方方位示意锚点（tier3「方位示意」，不画扇区衬底）：
     * 东 (34.0,117.0) / 南 (30.0,112.0) / 中 (34.0,112.0) / 西 (34.0,107.0) / 北 (38.0,112.0)。
     */
    private val ANCHORS: Map<String, ClosureAnchor> = mapOf(
        "东" to ClosureAnchor("东", 34.0, 117.0),
        "南" to ClosureAnchor("南", 30.0, 112.0),
        "中" to ClosureAnchor("中", CENTRAL_LAT, CENTRAL_LNG),
        "西" to ClosureAnchor("西", 34.0, 107.0),
        "北" to ClosureAnchor("北", 38.0, 112.0),
    )

    /** 是否闭环条目（18–27）；非闭环条目不占道相锚点、不出「观」反跳。 */
    fun isClosureDeity(id: String): Boolean = id in CLOSURE_IDS

    /** 按方位取五方示意锚点；方位缺失 / 非法返回 null，不回退猜方位。 */
    fun anchorFor(direction: String?): ClosureAnchor? = ANCHORS[direction]

    /**
     * 按 deityId 回查条目；种子为内置内存表，断网可查（§9.3.2）。
     * 查不到返回 null，由调用方落 Missing 兜底，不造占位条目。
     */
    fun entryById(
        deityId: String,
        seedSource: ArtifactSeedSource = InMemoryArtifactSeedSource,
    ): ArtifactEntry? =
        runCatching { seedSource.entriesFor(DEITY_TYPE).firstOrNull { it.id == deityId } }
            .getOrNull()

    /**
     * 正向（§9.1.4）：仅闭环十条产出详情动作 `OpenArtifact(deityId, "deity")`；
     * 其余条目返回 null——道相锚点不挂；阅读侧气泡 / 名物卡可达性归 Provider 既有链。
     */
    fun forwardArtifact(entry: ArtifactEntry): Action.OpenArtifact? =
        if (isClosureDeity(entry.id)) Action.OpenArtifact(entry.id, DEITY_TYPE) else null

    /**
     * 反向（§9.2.1）：仅闭环十条可反跳道相；其余条目无「观」路由，
     * 卡面不出死按钮（§9.3.1 无命中不出「观」死按钮）。
     */
    fun viewRoute(entry: ArtifactEntry): DeityViewRoute? {
        if (!isClosureDeity(entry.id)) return null
        val anchor = anchorFor(entry.direction) ?: return null
        return DeityViewRoute(
            deityId = entry.id,
            phase = PHASE_COSMO,
            anchor = anchor,
            name = entry.name,
            direction = entry.direction,
            wuxing = entry.wuxing,
            yueLingMonth = entry.yueLingMonth,
        )
    }

    /** 反向路由按 deityId 直取；非闭环 / 查不到返回 null。 */
    fun viewRouteForId(
        deityId: String,
        seedSource: ArtifactSeedSource = InMemoryArtifactSeedSource,
    ): DeityViewRoute? = entryById(deityId, seedSource)?.let { viewRoute(it) }
}

/** 五方示意锚点（纯标量；tier3 方位示意，不挂城池标签）。 */
data class ClosureAnchor(
    val direction: String,
    val lat: Double,
    val lng: Double,
)

/**
 * 神仙卡「观」→ 道相反跳路由描述（纯 JVM 标量，不持对象引用；§7.6.3）。
 *
 * @param deityId      神仙条目主键（与 `OpenArtifact.artifactId` 同值，唯一映射源）。
 * @param phase       相位键，闭环固定 [DeityClosure.PHASE_COSMO]。
 * @param anchor      高亮五方锚点；中央组落既有中原锚点 34N/112E。
 * @param name        卡面神名（与道相标注逐字相等，C-34）。
 * @param direction   方位（东 / 南 / 中 / 西 / 北）。
 * @param wuxing      五行；道相五行筛神键。
 * @param yueLingMonth 月令月次；节气盘 / 卦条定位键。
 */
data class DeityViewRoute(
    val deityId: String,
    val phase: String,
    val anchor: ClosureAnchor,
    val name: String,
    val direction: String?,
    val wuxing: String?,
    val yueLingMonth: String?,
)
