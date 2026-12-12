package io.legado.app.ui.map.globe.astro.layer

import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import io.legado.app.ui.map.globe.astro.cosmo.Wuxing
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3

/**
 * N-020 国学宇宙观层 · 道相图层纯函数几何（纯 JVM，可直接进单测；不碰 Canvas / Android 框架）。
 *
 * 出处：切片-27 冲突 14（203–207 行，节气盘连续 vs 吸附）、冲突 15（209–213 行，五方锚点几何）、
 * 冲突 16（215–219 行，物候锋线实现层）、§4.2（279–291 行，尺寸常量）、T1（418–425 行，中国区盒）。
 * 口径：全部函数幂等、非有限输入回落保底值不抛异常；几何计算与绘制着色分离，
 * 渲染层只读本对象算出的标量 / 向量，不在这里分配逐帧列表之外的对象。
 * 适用条件：[CosmoLayer] 合并绘制与节气盘 / 卦条挂件共用本文件；不新增独立 draw pass（冲突 3）。
 */
object CosmoGeometry {

    /** 回归线纬度对（南纬在前）：±23.44° 历算倾角；视觉 23.5° 双轨口径由模型矩阵施加（冲突 5 第 3 条）。 */
    fun tropicLatitudes(): Pair<Double, Double> =
        -CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG to CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG

    /**
     * 直射点纬度 = 直射赤纬；钳制在回归线带内，防止低精度公式越界画到极圈。
     * 与 `CosmoState.declinationDeg` 同向量（判据「天地一条线」只约束两侧读同一赤纬，冲突 1）。
     */
    fun subSolarLatitude(declinationDeg: Double): Double {
        // 为什么先挡 NaN / ∞：`coerceIn` 对 NaN 不生效（比较恒 false，原样返回 NaN），
        // NaN 一旦流到绘制层，画布尺寸变 NaN、整条叠加可能消失或抛 IllegalArgument。
        // 非有限值按赤道（0°）处理——这是「无信息时最不误导」的位置，且与春秋分读数一致。
        if (!declinationDeg.isFinite()) return 0.0
        return declinationDeg.coerceIn(
            -CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG,
            CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG,
        )
    }

    /**
     * 直射点经纬度：纬度取赤纬，经度跨 180° 经线时归一到 (-180, 180]。
     * 经度分量由 `Sun.direction(utcMillis)` 反解（同一太阳方向向量，冲突 1 第 1 条），本函数只做钳制。
     *
     * 消费方现状（防被当死代码删）：`CosmoLayer.bind` 的直射点走「`Geo.latLng(sunDir)` → 逐轴判有限」，
     * 不经过本函数（因为向量反解已带 23.5 视觉纬度，不能再经 23.44 钳制，否则产生 0.06° 缝隙）。
     * 本函数留给「按历算赤纬 + 时角经度直接算点位」的调用方（节气盘拖拽预览、卡面读数标注），
     * 当前只有测试消费者——**不是未接线，是双轨里的历算那一头**。
     */
    fun subSolarLatLng(declinationDeg: Double, subsolarLngDeg: Double): Pair<Double, Double> {
        // 经度也要挡非有限值：`Geo.wrapLng` 的 `% 360` 对 NaN/∞ 不做兜底（NaN % 360 = NaN），
        // 一旦漏出去就是「光点画在 NaN 经度上」——屏幕上要么消失要么贴到接缝抽搐。
        val lng = if (subsolarLngDeg.isFinite()) Geo.wrapLng(subsolarLngDeg) else 0.0
        return subSolarLatitude(declinationDeg) to lng
    }

    /** 经纬度 → 单位球面方向（模型空间；地轴倾斜由渲染模型矩阵统一施加，这里不掺，对齐 [Geo.direction] 口径）。 */
    fun anchorDirection(latDeg: Double, lngDeg: Double): Vec3 = Geo.direction(latDeg, lngDeg)

    /**
     * 五方锚点投影列表（与 [Wuxing.ANCHORS] 同序；T1 第 3 条坐标逐字）。
     *
     * 消费方现状：[CosmoLayer] 的 `anchorDirections` 字段**直接复用本函数**（层里只做一次缓存，
     * 不再自己 map 一遍）。这条曾经是「两处各算一遍」的重复实现——同一条口径写两处，
     * 谁改了锚点来源，另一边就会静默保留旧向量。
     */
    fun anchorDirections(): List<Vec3> =
        Wuxing.ANCHORS.map { Geo.direction(it.lat, it.lng) }

    /**
     * 物候锋线纬度：随直射赤纬平移，钳在回归线带内；雪线不画线，走既有积雪阈值着色（冲突 16 第 1 条）。
     * 一期只画 1 条锋线并入既有线框 Path，不新建 shader / 纹理 / 位图（冲突 16 第 1 条）。
     *
     * 实现上就是 [subSolarLatitude]（同一条线：锋线跟直射纬度走，正是「天地一条线」）。保留独立名字
     * 是为了调用侧读得懂「这是物候线，不是光点」；谁要删它，得先说清「锋线纬度为什么不等于直射纬度」。
     */
    fun houLineLatitude(declinationDeg: Double): Double = subSolarLatitude(declinationDeg)

    /**
     * 物候锋线端点：同一条纬向锋线，东西跨 ±180° 经线；两端纬度都在回归线带内（T1 单测锚点同口径）。
     * 返回值顺序：西端 (lat, lng=-180)、东端 (lat, lng=180)。
     *
     * 为什么两端故意不过 [Geo.wrapLng]：该函数把经度归一进 (-180, 180]，−180 会被折成 +180，
     * 两端就变成同一个点、线段退化为零长（锋线整条消失）。这里的 ±180 是「绕整圈」的端点记号，
     * 由渲染侧按线性插值扫过 360°（与回归线同法），不是两个地理点。
     */
    fun houLineEndpoints(declinationDeg: Double): Pair<Pair<Double, Double>, Pair<Double, Double>> {
        val lat = houLineLatitude(declinationDeg)
        return (lat to -180.0) to (lat to 180.0)
    }

    /**
     * 节气盘指针角（度，0° = 盘顶 = 夏至黄经 90°，顺时针计量）。
     * 与 [dialDegToLongitude] 互为逆映射；非有限输入归一到 0°，不抛异常。
     */
    fun longitudeToDialDeg(solarLongitudeDeg: Double): Double {
        val lon = Jieqi.normalizeDeg(solarLongitudeDeg)
        return (((lon - 90.0) % 360.0) + 360.0) % 360.0
    }

    /**
     * 指针角 → 太阳视黄经（度，归一到 [0, 360)）；[longitudeToDialDeg] 的逆函数。
     *
     * 只归一一次：[Jieqi.normalizeDeg] 自己就挡 NaN / ∞ / 负值 / 超 360（见其 KDoc）。
     * 旧写法「先归一 dialDeg，再 +90，再归一」是白算一遍——+90 只平移不放大，
     * 而两次调用会让读代码的人以为「先归一」是必要的语义步骤。
     * 非有限输入：`NaN + 90 = NaN`、`∞ + 90 = ∞`，仍由 normalizeDeg 兜底到 0°，与旧写法等价。
     */
    fun dialDegToLongitude(dialDeg: Double): Double =
        Jieqi.normalizeDeg(dialDeg + 90.0)

    /**
     * 吸附最近节气刻度（冲突 14 第 1 条）：拖拽过程连续走黄经 / 指针角，不吸附；
     * 松手离散落点才调本函数。锚角等差 15°，正好中点按向上锚角归并（与 [Jieqi.jieqiAt] 同一判据）。
     */
    fun snapToJieqi(solarLongitudeDeg: Double): Jieqi.Jieqi =
        Jieqi.jieqiAt(solarLongitudeDeg)

    /**
     * 指针在竖轴上的位置：0 = 盘顶（夏至，赤纬 +23.44），1 = 盘底（冬至，赤纬 -23.44），二分落 0.5。
     * 卦条连续推进读数复用同一归一化口径；结果钳 [0,1]，幂等。
     *
     * 消费方现状（防被当死代码删）：节气盘指针的落点由 UI 层把本函数结果乘盘高，本域只给归一值、
     * 不碰 dp；故此处只有测试消费者。与 [CosmoState.yinYangPhase] 严格互补（见 `相位互补` 用例），
     * 这是两个 0/1 归一量的唯一约定，删任一个都会让另一半失去参照。
     */
    fun dialVerticalFraction(declinationDeg: Double): Float {
        val tilt = CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG
        val d = subSolarLatitude(declinationDeg)
        val raw = ((tilt - d) / (2.0 * tilt))
        // 双保险：即便上游以后再引入 NaN（比如换赤纬公式），这里也不许把它交给 UI——回落盘心 0.5。
        if (!raw.isFinite()) return 0.5f
        return raw.coerceIn(0.0, 1.0).toFloat()
    }

    /**
     * 大圆折线段数：按「弦高」容差自适应，替代固定 33 点。
     *
     * 数学：把角度 θ 的圆弧均分 n 段，每段圆心角 θ/n，弦高（弧与弦的最大偏离，单位球半径计）
     * ≈ 1 − cos(θ / (2n))。令其 ≤ [sagittaToleranceRad]，得 n ≥ θ / (2·acos(1 − tol))。
     * 为什么用弦高而不是「每段多少度」：屏幕上看到的是折线与圆弧的偏离，弦高才和肉眼误差成正比；
     * 固定段数在短弧上浪费顶点、在长弧（回归线整圈）上又明显拐角。
     *
     * @param centralAngleRad 弧的圆心角（弧度，可 >π，最长 2π）
     * @param sagittaToleranceRad 允许弦高（**单位球半径**的比例）：半径 300dp 时 ≈0.6dp，直径 300dp 时 ≈0.3dp；
     *   默认 0.002 取前者量级（肉眼刚能看出折线拐点之前）
     * @return 段数 ≥1；输入非法时回 1（退化为直线，不抛）
     *
     * 消费方现状（防止被当死代码删掉）：段数落点由宿主 `CosmoLayerMount` 折线生成处调用，
     * 现仍是 `LINE_STEPS=33` 常量（整圈弦高 0.0045R，肉眼可见拐角），已列 H2/H5 交接；
     * 本域不持有 Mount，故此处只有测试消费者——**不是未接线，是等宿主换一行**。
     */
    fun arcSegmentCount(centralAngleRad: Double, sagittaToleranceRad: Double = 0.002): Int {
        if (!centralAngleRad.isFinite() || centralAngleRad <= 0.0) return 1
        val tol = if (!sagittaToleranceRad.isFinite()) 0.002 else sagittaToleranceRad.coerceIn(1e-6, 0.5)
        val maxStep = 2.0 * kotlin.math.acos(1.0 - tol)
        val n = kotlin.math.ceil(centralAngleRad / maxStep).toInt()
        // 上限 4096 的理由：整圈 2π 在默认弦高 0.002 下是 50 段（实测），4096 是它的 80 倍，
        // 够覆盖任何合理容差；而 1e-12 这种荒谬容差理论要 35 万段——没有上限就是单条弧几十万顶点。
        return n.coerceIn(1, 4096)
    }

    /**
     * 球面方向 → 经纬度（`Geo.direction` 的逆映射；层内坐标自检用）。
     * 消费方现状：本域目前只在测试里用它做「方向 ↔ 经纬」闭环自检（`Geo` 侧有正向、这里补反向）；
     * 保留它是为了让「天地一条线」的向量断言能反算回经纬做对照，不是未接线 API。
     */
    fun latLngOf(dir: Vec3): Pair<Double, Double> = Geo.latLng(dir.normalize())
}
