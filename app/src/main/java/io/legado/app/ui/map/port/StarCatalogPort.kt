package io.legado.app.ui.map.port

/**
 * FU-241 星表装载端口（乙-3 天球 D17 接缝，纯 JVM、零平台依赖）。
 *
 * 为什么需要它：`ui/map/host/SkyHost`（FU-234）依赖星表，但资产装载 / 解析栈在既有
 * 归档件内未暴露可替换接缝。本端口把「星表状态快照 + 按视场取样」抽象出去：生产实现接
 * assets / 离线金字塔，测试接内存种子表；宿主只按 [CatalogPhase] 三态（外加就绪态）走
 * 网格兜底 / 稀疏取样 / 失败原因分支。
 *
 * 三态口径（规格 §FU-234）：
 * - 未装载 → 空网格占位，`stars` 为空、不造星点；
 * - 装载中 → 稀疏取样 1/8（每 8 条保留第 1 条），仍画网格；
 * - 失败 → 网格 + 失败原因，原因非空可直接上屏；不抛异常穿透。
 */
interface StarCatalogPort {

    /** 取当前星表状态快照；状态分型与原因落在 [CatalogState]，不返回 `null` 兜底。 */
    fun load(): CatalogState

    /**
     * 按视场角与上限取样可见星点。
     *
     * @param fov 视场角（度）；越界由实现钳制，不抛穿透
     * @param maxCount 回表上限；`<= 0` 返回空表
     * @return 未装载 / 失败返回空表；装载中按 1/8 稀疏后再受视场带与上限约束；就绪态按视场带过滤后取上限
     */
    fun sampleByFov(fov: Float, maxCount: Int): List<StarPoint>
}

/**
 * 星点条目（纯数据快照，不携带平台图层句柄）。
 *
 * @param id 星表主键
 * @param raDeg 赤经（度，J2000 历元）
 * @param decDeg 赤纬（度，[-90, 90]）
 * @param magnitude 视星等，越小越亮
 */
data class StarPoint(
    val id: String,
    val raDeg: Double,
    val decDeg: Double,
    val magnitude: Double,
)

/** 星表状态分型：未装载 / 装载中 / 就绪 / 失败。 */
enum class CatalogPhase {
    /** 未装载：空网格占位，等待首次装载。 */
    UNLOADED,

    /** 装载中：已开始取数，先上 1/8 稀疏表。 */
    LOADING,

    /** 就绪：星表已齐，可按视场全量取样。 */
    READY,

    /** 失败：装载出错，网格兜底 + 原因上屏。 */
    FAILED,
}

/**
 * 星表状态快照（不可变纯数据）。
 *
 * @param phase 状态分型
 * @param reason 失败原因；仅 [CatalogPhase.FAILED] 非空，其余为 `null`
 * @param gridVisible 是否画等距网格兜底；三态（未装载 / 装载中 / 失败）均保留网格
 * @param stars 该态下可上屏的星点表；未装载 / 失败为空表，装载中为 1/8 稀疏表
 */
data class CatalogState(
    val phase: CatalogPhase,
    val reason: String?,
    val gridVisible: Boolean,
    val stars: List<StarPoint>,
) {

    companion object {

        /** 未装载：空网格，无星点、无原因。 */
        fun unloaded(): CatalogState = CatalogState(
            phase = CatalogPhase.UNLOADED,
            reason = null,
            gridVisible = true,
            stars = emptyList(),
        )

        /** 装载中：网格 + 1/8 稀疏星表。 */
        fun loading(sparse: List<StarPoint>): CatalogState = CatalogState(
            phase = CatalogPhase.LOADING,
            reason = null,
            gridVisible = true,
            stars = sparse,
        )

        /** 失败：网格 + 非空原因。 */
        fun failed(reason: String): CatalogState = CatalogState(
            phase = CatalogPhase.FAILED,
            reason = reason,
            gridVisible = true,
            stars = emptyList(),
        )

        /** 就绪：星表全量，网格不再占位。 */
        fun ready(stars: List<StarPoint>): CatalogState = CatalogState(
            phase = CatalogPhase.READY,
            reason = null,
            gridVisible = false,
            stars = stars,
        )
    }
}

/**
 * 内存确定性假实现：种子表 + 状态机控制口，供装配期与单测使用。
 *
 * 控制口（`beginLoading` / `markReady` / `markFailed` / `markUnloaded`）只服务测试与装配
 * 接线；生产实现把状态推进藏在真实装载链路里，不暴露这些口。
 *
 * 取样口径：
 * - 装载中：种子按 `index % 8 == 0` 稀疏取 1/8；
 * - 视场带：`|decDeg| ≤ fov/2`，`fov` 钳到 [1, 180]；
 * - 上限：先过滤再 `take(maxCount)`；`maxCount <= 0` 直接空表。
 */
class InMemoryStarCatalogPort(
    private val seed: List<StarPoint> = emptyList(),
) : StarCatalogPort {

    private var phase: CatalogPhase = CatalogPhase.UNLOADED
    private var failureReason: String? = null

    /** 进入装载中（稀疏 1/8）。 */
    fun beginLoading() {
        phase = CatalogPhase.LOADING
        failureReason = null
    }

    /** 装载完成，进入就绪态。 */
    fun markReady() {
        phase = CatalogPhase.READY
        failureReason = null
    }

    /** 装载失败，登记原因。 */
    fun markFailed(reason: String) {
        phase = CatalogPhase.FAILED
        failureReason = reason
    }

    /** 回到未装载初始态。 */
    fun markUnloaded() {
        phase = CatalogPhase.UNLOADED
        failureReason = null
    }

    override fun load(): CatalogState = when (phase) {
        CatalogPhase.UNLOADED -> CatalogState.unloaded()
        CatalogPhase.LOADING -> CatalogState.loading(seed.sparseEighth())
        CatalogPhase.READY -> CatalogState.ready(seed)
        CatalogPhase.FAILED -> CatalogState.failed(failureReason ?: "星表装载失败")
    }

    override fun sampleByFov(fov: Float, maxCount: Int): List<StarPoint> {
        if (maxCount <= 0) return emptyList()
        if (phase == CatalogPhase.UNLOADED || phase == CatalogPhase.FAILED) return emptyList()

        val halfBand = (fov.coerceIn(1f, 180f) / 2.0).toDouble()
        val pool = if (phase == CatalogPhase.LOADING) seed.sparseEighth() else seed
        return pool.filter { kotlin.math.abs(it.decDeg) <= halfBand }.take(maxCount)
    }

    private fun List<StarPoint>.sparseEighth(): List<StarPoint> =
        filterIndexed { index, _ -> index % SPARSE_DIVISOR == 0 }

    private companion object {
        const val SPARSE_DIVISOR = 8
    }
}
