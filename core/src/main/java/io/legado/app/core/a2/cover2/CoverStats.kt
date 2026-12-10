package io.legado.app.core.a2.cover2

/**
 * 封面内核统计快照（纯 JVM，只读不可变）。
 * 为什么统计与适配分件：单次裁剪回执是即时几何结论，统计是跨多次适配的累计回显
 * （各模式用了几回、多少裁剪夹边 / 版本缺省 / 非法尺寸、平均缩放比几成）；累计放
 * [Recorder]，出账时拷成 [Snapshot]，外部拿不到可变状态。
 */
object CoverStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param fitCount 计入的适配次数。
     * @param perMode 各模式命中次数（模式 → 次数）；无记录为空表。
     * @param clampedCount 裁剪框越界被夹回边界的次数。
     * @param assumedCount 版本缺省（键标 assumed）次数。
     * @param invalidCount 尺寸非法（≤0）次数。
     * @param averageScale 平均代表性缩放比；无记录记 0，不除零出 NaN。
     */
    data class Snapshot(
        val fitCount: Int,
        val perMode: Map<Fit.Mode, Int>,
        val clampedCount: Int,
        val assumedCount: Int,
        val invalidCount: Int,
        val averageScale: Float,
    )

    /** 全零口径：空批次出账用，禁在无记录时猜一个平均缩放比。 */
    val Empty: Snapshot = Snapshot(0, emptyMap(), 0, 0, 0, 0f)

    /**
     * 累计记录器：逐条吃裁剪回执 / 缓存键，出账时拷成 [Snapshot]。
     * 为什么不用可变全局单例：会话级累计应可随一本书 / 一次书架刷新独立起止，多份记录互不串账。
     */
    class Recorder {

        private var fits = 0
        private val perMode = HashMap<Fit.Mode, Int>()
        private var clampedHits = 0
        private var assumedHits = 0
        private var invalidHits = 0
        private var scaleSum = 0f

        /** 计入一条裁剪回执；同一条重复记录会重复计数，去重归调用方。invalid 回执不入有效适配桶（不计 fits / perMode / 缩放和），仅记 invalidCount。 */
        fun record(result: Fit.CropResult) {
            if (result.invalid) {
                invalidHits++
                return
            }
            fits++
            perMode[result.mode] = (perMode[result.mode] ?: 0) + 1
            if (result.clamped) clampedHits++
            scaleSum += result.scale
        }

        /** 计入一个缓存键；版本缺省单独归集，不与裁剪夹边混桶。 */
        fun record(key: CoverKey) {
            if (key.assumed) assumedHits++
        }

        /** 出只读快照；平均缩放比在无记录时记 0，避免除零。 */
        fun snapshot(): Snapshot {
            val average = if (fits == 0) 0f else scaleSum / fits
            return Snapshot(
                fitCount = fits,
                perMode = perMode.toMap(),
                clampedCount = clampedHits,
                assumedCount = assumedHits,
                invalidCount = invalidHits,
                averageScale = average,
            )
        }
    }
}
