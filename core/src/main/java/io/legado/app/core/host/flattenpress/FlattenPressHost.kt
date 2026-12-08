package io.legado.app.core.host.flattenpress

/**
 * 书页熨平施压判定（纯 JVM 整数；不涉及时钟与平台类）。
 * 压力区间 0–1000；页多压小阈值：页数大于 200 且每页受压小于 2 判需加压。
 */
class FlattenPressHost {

    private val maxPressure = 1000
    private val densePageLine = 200
    private val weakPerPageLine = 2
    private val perPageFloor = 2

    /** 每页受压：页数为 0 时除数归零，结果记 0，避免除零。 */
    fun perPageOf(pressure: Int, pages: Int): Int = if (pages == 0) 0 else pressure / pages

    /** 页多压小：页数超过密集线且每页受压低于弱压线；页数为 0 不判加压。 */
    fun needMoreOf(pressure: Int, pages: Int): Boolean {
        if (pages == 0) return false
        val perPage = perPageOf(pressure, pages)
        return pages > densePageLine && perPage < weakPerPageLine
    }

    /**
     * 建议压力：需加压时按每页起步受压反推（页数乘起步受压），封顶 1000；
     * 页数为 0 记 0；压力匹配时保留实测压力。
     */
    fun suggestOf(pressure: Int, pages: Int): Int {
        if (pages == 0) return 0
        if (!needMoreOf(pressure, pages)) return pressure
        val target = pages * perPageFloor
        return if (target > maxPressure) maxPressure else target
    }

    /**
     * 主判定：压力小于 0 或大于 1000，或页数小于 0 → Failed；
     * 压力等于 0 → Empty；需加压 → Degraded；其余 → Ready。
     * 先判整体越界再算每页受压，避免负页数或越界压力混进整除与加压阈值比较。
     */
    fun judge(pressure: Int, pages: Int): FlattenPressModel {
        if (pressure < 0 || pressure > maxPressure || pages < 0) {
            return FlattenPressModel(
                pressure = pressure,
                pages = pages,
                perPage = 0,
                needMore = false,
                suggested = 0,
                state = FlattenPressState.Failed,
            )
        }
        val perPage = perPageOf(pressure, pages)
        val needMore = needMoreOf(pressure, pages)
        val state = when {
            pressure == 0 -> FlattenPressState.Empty
            needMore -> FlattenPressState.Degraded
            else -> FlattenPressState.Ready
        }
        return FlattenPressModel(
            pressure = pressure,
            pages = pages,
            perPage = perPage,
            needMore = needMore,
            suggested = suggestOf(pressure, pages),
            state = state,
        )
    }
}
