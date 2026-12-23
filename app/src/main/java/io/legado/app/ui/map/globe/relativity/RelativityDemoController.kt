package io.legado.app.ui.map.globe.relativity

/**
 * 相对论四段序列演示 · 纯 JVM 状态机（不引 Android / Compose，单测可直驱）。
 *
 * 〔单一真值〕3D 地球仪 / 2D 平面两处视角绑定同一个本控制器实例：选中星、段序、暂停态、
 * 镜头模式全部只有一份真值，切换模式不换数、不重算。展示层只读本件派生的行视图。
 *
 * 〔读数口径〕四段面板数值一律查 [RelativitySatellite.clock] / derivation 段口径，
 * 前端不做狭义 / 广义频差复算：段1 参考钟恒零；段2 狭义分量；段3 广义分量；段4 净日差。
 */

/** 镜头模式：GLOBE 球面示意；PLANAR 平面墨卡托（只平移不旋转）。 */
enum class DemoMode { GLOBE, PLANAR }

/**
 * 一段面板行的不可变视图。
 *
 * @property lit 当前段序 ≤ 演示段序时点亮；其余段置灰待亮。
 * @property eccTermUsPerDay 偏心率周期起伏幅度（satellites.json clock.refEccTermUsPerDay）。
 * @property gpsFactoryOffset 段4 工厂频偏（derivation 段4，仅 GPS 示范口径）；非段4 null。
 * @property literatureReference 段4 文献参考值；非段4 null。
 * @property literatureDiff 段4 与文献差；非段4 null。
 */
data class StageRowView(
    val index: Int,
    val title: String,
    val symbol: String,
    val formula: String,
    val unit: String,
    val value: Double,
    val explain: String,
    val source: String,
    val lit: Boolean,
    val eccTermUsPerDay: Double,
    val gpsFactoryOffset: Double?,
    val literatureReference: Double?,
    val literatureDiff: Double?,
)

class RelativityDemoController(
    val dataset: RelativityDataset,
) {
    /** 当前选中卫星 id；缺省落 GPS（derivation 示范星），无 GPS 时落首颗。 */
    var selectedId: String = dataset.satellite("gps")?.id
        ?: dataset.satellites.firstOrNull()?.id
        ?: ""
        private set

    /** 当前段序 1..4。 */
    var stage: Int = 1
        private set

    /** 段内动画是否暂停；暂停只冻结推进，不改段序与读数。 */
    var paused: Boolean = false
        private set

    /** 镜头模式；3D / 2D 共用本控制器同一份段状态。 */
    var mode: DemoMode = DemoMode.GLOBE
        private set

    /** 覆盖层是否展开；帧节拍与暂停节拍据此停推。 */
    var open: Boolean = true
        private set

    /** 段内进度 0..1，驱动光锥 / 钟面错开 / 拖影 / 可见圈扩缩；暂停时冻结。 */
    var progress01: Float = 0f
        private set

    /** 当前选中卫星；缺件 null，展示层走兜底文案。 */
    val satellite: RelativitySatellite? get() = dataset.satellite(selectedId)

    /** 切换卫星：回到段1、解除暂停，避免带着上一颗星的段态进新星。 */
    fun select(id: String) {
        if (dataset.satellite(id) == null) return
        selectedId = id
        stage = 1
        paused = false
        progress01 = 0f
    }

    /** 下一段；段4 不再前进。 */
    fun nextStage() {
        if (stage < STAGE_COUNT) {
            stage++
            progress01 = 0f
        }
    }

    /** 回退一段；段1 不再后退。 */
    fun backStage() {
        if (stage > 1) {
            stage--
            progress01 = 0f
        }
    }

    /** 暂停 / 继续切换。 */
    fun togglePause() {
        paused = !paused
    }

    /** 切镜头模式；只改投影口径，段序 / 选中星 / 读数一字不动。 */
    fun switchMode(next: DemoMode) {
        mode = next
    }

    /**
     * 帧推进：未暂停时段内进度按 dtSec 走到 1 后停住；暂停 / 已到顶不推进。
     * 进度只驱动动效节奏，不回写任何 JSON 读数。
     */
    fun tick(dtSec: Float) {
        if (paused || !open) return
        if (progress01 >= 1f) return
        progress01 = (progress01 + dtSec / STAGE_DWELL_SEC).coerceIn(0f, 1f)
    }

    /**
     * 段读数（只查 JSON，不另算）：
     * 段1 地面参考钟恒零；段2 狭义 refSr；段3 广义 refGr；段4 净差 refNet。
     */
    fun stageValue(index: Int, sat: RelativitySatellite?): Double = when (index) {
        1 -> 0.0
        2 -> sat?.clock?.refSrUsPerDay ?: 0.0
        3 -> sat?.clock?.refGrUsPerDay ?: 0.0
        4 -> sat?.clock?.refNetUsPerDay ?: 0.0
        else -> 0.0
    }

    /** 四段面板行视图：3D / 2D 两处取同一份，保证同星同段数值逐位一致。 */
    fun rows(): List<StageRowView> {
        val sat = satellite
        return (1..STAGE_COUNT).map { index ->
            val meta = dataset.stage(index)
            val lit = index <= stage
            StageRowView(
                index = index,
                title = meta?.title ?: "第 $index 段",
                symbol = meta?.symbol ?: "",
                formula = meta?.formula.orEmpty(),
                unit = meta?.unit ?: "μs/日",
                value = stageValue(index, sat),
                explain = meta?.explain.orEmpty(),
                source = meta?.source.orEmpty(),
                lit = lit,
                eccTermUsPerDay = sat?.clock?.refEccTermUsPerDay ?: 0.0,
                gpsFactoryOffset = meta?.gpsFactoryOffsetUsPerDay,
                literatureReference = meta?.literatureReferenceUsPerDay,
                literatureDiff = meta?.literatureDiffUsPerDay,
            )
        }
    }

    /** 当前段行视图；无段口径回落段1 兜底。 */
    fun currentRow(): StageRowView = rows().firstOrNull { it.index == stage } ?: rows().first()

    /** 2D 轨迹上按进度取星下点；空轨迹 null，平面层走兜底不空白。 */
    fun trackPointAt(fraction: Float): RelativityTrackPoint? {
        val list = satellite?.subsats ?: return null
        if (list.isEmpty()) return null
        val clamped = fraction.coerceIn(0f, 1f)
        val idx = (clamped * (list.size - 1)).toInt().coerceIn(0, list.size - 1)
        return list[idx]
    }

    companion object {
        /** 四段序列固定段数（derivation.stages 长度口径）。 */
        const val STAGE_COUNT: Int = 4

        /** 单段演示 dwell 秒数：进度 0→1 的基准节奏；spring 收尾由 Compose 弹簧接管。 */
        const val STAGE_DWELL_SEC: Float = 6f
    }
}
