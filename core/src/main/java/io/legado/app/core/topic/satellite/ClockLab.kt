package io.legado.app.core.topic.satellite

/**
 * 相对论实验台 · 高度—钟差曲线插值内核（纯 JVM，零平台依赖）。
 *
 * ## 定位
 *
 * 消费 `slider_curve.json` 的 96 点高度扫描（400–42000 km）：给定轨道高度，线性插值
 * 出狭义 / 广义 / 偏心 / 净差与轨道速度；临界点交叉高度 [crossAltitudeKm] 直接取数据包
 * 原值（json `cross_altitude_km` = 3189），**不在本件重算公式、不另存第二套数**
 * （双源禁止：同一物理量只允许一个数值来源）。
 *
 * ## 数值红线
 *
 * - 本件只对数据包已给扫描点做插值：端点之外按端点值钳制，不外推；表内相邻点线性插值。
 * - 临界高度的解析解 h = R⊕/2 ≈ 3189.068 km 由数据层脚本离线算出；本件不二分、不反解。
 * - 锚点记录（三档代表轨道）与 satellites.json 同源注入；`atAltitude` 走曲线，
 *   `anchor` 走记录，两条读出在锚点高度上必须对齐（一致性由单测锁 1e-6）。
 *
 * ## 确定性
 *
 * 纯函数：同输入两次求值逐位相等；无随机、不读系统时钟、不联网。
 */
class ClockLab(
    private val points: List<LabCurvePoint>,
    private val crossAltitudeKm: Double,
    private val anchors: Map<String, LabAnchor> = emptyMap(),
) {

    /**
     * 扫描点：逐字段对齐 slider_curve.json `points[]`，由接线层解析注入；core 不读盘。
     *
     * @param altitudeKm 轨道高度 km
     * @param speedKms 轨道速度 km/s
     * @param srUsPerDay 狭义分量 μs/日
     * @param grUsPerDay 广义分量 μs/日
     * @param netUsPerDay 净钟差 μs/日
     * @param eccTermUsPerDay 偏心项 μs/日（圆轨道恒 0）
     */
    data class LabCurvePoint(
        val altitudeKm: Double,
        val speedKms: Double,
        val srUsPerDay: Double,
        val grUsPerDay: Double,
        val netUsPerDay: Double,
        val eccTermUsPerDay: Double,
    ) {
        companion object {
            /**
             * 曲线点装配工厂（新增兜底入口，DTO 构造器签名不变）：
             *
             * [netUsPerDay] 是插值链上的净差对照量，null → [CurvePointResult.Missing]，
             * reason 点名 net_us_per_day；适用条件：曲线点缺键 / 键值非数值。其余分量
             * 缺失按既定默认 0.0，0.0 表示"样例未给该分量"，不代表物理分量为零。
             */
            fun fromCatalog(
                altitudeKm: Double?,
                speedKms: Double?,
                srUsPerDay: Double?,
                grUsPerDay: Double?,
                netUsPerDay: Double?,
                eccTermUsPerDay: Double?,
            ): CurvePointResult {
                if (netUsPerDay == null) {
                    return CurvePointResult.Missing("曲线点字段 net_us_per_day 缺失或非数值")
                }
                return CurvePointResult.Complete(
                    LabCurvePoint(
                        altitudeKm = altitudeKm ?: 0.0,
                        speedKms = speedKms ?: 0.0,
                        srUsPerDay = srUsPerDay ?: 0.0,
                        grUsPerDay = grUsPerDay ?: 0.0,
                        netUsPerDay = netUsPerDay,
                        eccTermUsPerDay = eccTermUsPerDay ?: 0.0,
                    ),
                )
            }
        }
    }

    /**
     * 某高度上的实验台读数；与 [DualClock] 同口径字段，保证观测台与实验台读出同一个数。
     */
    data class ClockTerms(
        val altitudeKm: Double,
        val speedKms: Double,
        val srUsPerDay: Double,
        val grUsPerDay: Double,
        val netUsPerDay: Double,
        val eccTermUsPerDay: Double,
    )

    /**
     * 锚点记录：一档代表轨道在数据包中的高度与钟差，回源 satellites.json / lab.json anchors。
     *
     * @param satelliteId 卫星 id
     * @param altitudeKm 锚点高度 km
     * @param netUsPerDay 记录净差 μs/日
     * @param srUsPerDay 狭义分量 μs/日
     * @param grUsPerDay 广义分量 μs/日
     */
    data class LabAnchor(
        val satelliteId: String,
        val altitudeKm: Double,
        val netUsPerDay: Double,
        val srUsPerDay: Double,
        val grUsPerDay: Double,
    ) {
        companion object {
            /**
             * 锚点装配工厂（新增兜底入口，DTO 构造器签名不变）：
             *
             * [netUsPerDay] 为锚点净差基准，null → [LabAnchorResult.Missing]，reason 点名
             * net_us_per_day；适用条件：锚点记录缺键 / 键值非数值。sr / gr 缺失按既定
             * 默认 0.0（语义同 [LabCurvePoint.fromCatalog]：样例未给，不代表物理分量为零）。
             */
            fun fromCatalog(
                satelliteId: String,
                altitudeKm: Double?,
                netUsPerDay: Double?,
                srUsPerDay: Double?,
                grUsPerDay: Double?,
            ): LabAnchorResult {
                if (netUsPerDay == null) {
                    return LabAnchorResult.Missing("锚点字段 net_us_per_day 缺失或非数值")
                }
                return LabAnchorResult.Complete(
                    LabAnchor(
                        satelliteId = satelliteId,
                        altitudeKm = altitudeKm ?: 0.0,
                        netUsPerDay = netUsPerDay,
                        srUsPerDay = srUsPerDay ?: 0.0,
                        grUsPerDay = grUsPerDay ?: 0.0,
                    ),
                )
            }
        }
    }

    /**
     * 指定高度的钟差读数（曲线插值）。表内线性插值；端点之外钳到端点值，不外推。
     * 扫描表为空时返回全 NaN 兜底，不抛异常（正常装配路径表非空）。
     */
    fun atAltitude(altitudeKm: Double): ClockTerms {
        if (points.isEmpty()) {
            return ClockTerms(altitudeKm, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        }
        if (points.size == 1) return termsAt(points.first())
        if (altitudeKm <= points.first().altitudeKm) return termsAt(points.first())
        if (altitudeKm >= points.last().altitudeKm) return termsAt(points.last())

        val idx = points.indices.firstOrNull { i ->
            i + 1 < points.size && altitudeKm <= points[i + 1].altitudeKm
        } ?: return termsAt(points.last())
        val a = points[idx]
        val b = points[idx + 1]
        val span = b.altitudeKm - a.altitudeKm
        val t = if (span <= 0.0) 0.0 else (altitudeKm - a.altitudeKm) / span
        return ClockTerms(
            altitudeKm = altitudeKm,
            speedKms = lerp(a.speedKms, b.speedKms, t),
            srUsPerDay = lerp(a.srUsPerDay, b.srUsPerDay, t),
            grUsPerDay = lerp(a.grUsPerDay, b.grUsPerDay, t),
            netUsPerDay = lerp(a.netUsPerDay, b.netUsPerDay, t),
            eccTermUsPerDay = lerp(a.eccTermUsPerDay, b.eccTermUsPerDay, t),
        )
    }

    /** 临界交叉高度（km）：直接读数据包 `cross_altitude_km` 原值（3189），不反解、不二分。 */
    fun crossAltitudeKm(): Double = crossAltitudeKm

    /** 按卫星 id 取锚点记录；无此锚点返回 null（调用方走兜底分支，不造数）。 */
    fun anchor(satelliteId: String): LabAnchor? = anchors[satelliteId]

    /** 锚点净差（μs/日）；无锚点返回 null。 */
    fun anchorNetUsPerDay(satelliteId: String): Double? = anchors[satelliteId]?.netUsPerDay

    /** 锚点是否齐全：三档代表轨道（iss / gps / beidou_geo）都在表内。 */
    fun hasTierAnchors(): Boolean = TIER_IDS.all { anchors.containsKey(it) }

    private fun termsAt(point: LabCurvePoint): ClockTerms = ClockTerms(
        altitudeKm = point.altitudeKm,
        speedKms = point.speedKms,
        srUsPerDay = point.srUsPerDay,
        grUsPerDay = point.grUsPerDay,
        netUsPerDay = point.netUsPerDay,
        eccTermUsPerDay = point.eccTermUsPerDay,
    )

    private fun lerp(a: Double, b: Double, t: Double): Double = a + t * (b - a)

    companion object {
        /** 三档锚点次序：ISS 低轨 → GPS MEO → GEO 同步轨道（与 relativity 段四同口径）。 */
        val TIER_IDS: List<String> = listOf("iss", "gps", "beidou_geo")

        /**
         * 实验台装配工厂（新增兜底入口，主构造器签名不变）：
         *
         * - [sourceAvailable] = false → [ClockLabResult.Missing]：目录文件不可读；适用条件：
         *   slider_curve.json 缺件。
         * - [crossAltitudeKm] = null → [Missing]：cross_altitude_km 缺失；临界高度按口径
         *   直读数据包原值，缺件不能用解析解 h=R⊕/2 反算顶替（双源禁止：同一物理量只允许
         *   一个数值来源）。
         * - 曲线点 / 锚点表由接线层先用 [LabCurvePoint.fromCatalog] / [LabAnchor.fromCatalog]
         *   逐条收口后传入；点内字段缺失不在本工厂重复判定。
         */
        fun fromCatalog(
            sourceAvailable: Boolean,
            points: List<LabCurvePoint>,
            crossAltitudeKm: Double?,
            anchors: Map<String, LabAnchor> = emptyMap(),
        ): ClockLabResult {
            if (!sourceAvailable) {
                return ClockLabResult.Missing("目录文件 slider_curve.json 不可读（文件缺失或读取失败）")
            }
            if (crossAltitudeKm == null) {
                return ClockLabResult.Missing("目录字段 cross_altitude_km 缺失或非数值")
            }
            return ClockLabResult.Complete(ClockLab(points, crossAltitudeKm, anchors))
        }
    }
}

/**
 * 实验台目录装配结论 sealed：曲线表 + 临界高度齐全给 [Complete]；目录不可读或临界
 * 高度缺失给 [Missing]。纯函数——不读盘、不解析 JSON；字段值由接线层解析后传入，
 * 缺件分支供测试显式断言，不再 assumeNotNull 跳过。
 */
sealed class ClockLabResult {
    /** 装配齐全：实验台可做高度插值与锚点核对。 */
    data class Complete(val lab: ClockLab) : ClockLabResult()

    /** 缺件：目录不可用或临界高度缺失；[reason] 为可读缺因。 */
    data class Missing(val reason: String) : ClockLabResult()
}

/**
 * 曲线点装配结论 sealed：净差等字段齐全给 [Complete]；净差缺失给 [Missing]。
 * 为什么单列：曲线点是插值单元，净差缺失会污染整条插值链，必须在装配处拦截。
 */
sealed class CurvePointResult {
    /** 曲线点齐全：可进入扫描表参与线性插值。 */
    data class Complete(val point: ClockLab.LabCurvePoint) : CurvePointResult()

    /** 缺件：曲线点净差缺失；[reason] 点名缺失字段。 */
    data class Missing(val reason: String) : CurvePointResult()
}

/**
 * 锚点记录装配结论 sealed：齐全给 [Complete]；净差缺失给 [Missing]。
 * 与曲线点分支分工：锚点走记录直读、不走插值，缺件同样显式落 Missing 供断言。
 * 命名带 Lab 前缀：避开其他包已有的同名 AnchorResult，同包内不撞顶层类型。
 */
sealed class LabAnchorResult {
    /** 锚点齐全：可与 DualClock 同源核对。 */
    data class Complete(val anchor: ClockLab.LabAnchor) : LabAnchorResult()

    /** 缺件：锚点净差缺失；[reason] 点名缺失字段。 */
    data class Missing(val reason: String) : LabAnchorResult()
}
