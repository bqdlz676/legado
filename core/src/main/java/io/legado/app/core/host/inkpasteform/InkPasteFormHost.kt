package io.legado.app.core.host.inkpasteform

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.isFinite

/**
 * 印泥盒身形制注记——判定层。
 * 职责：把盒径、盒深、盖径三路输入按工艺边界判码，合格时推容泥体积、密封面宽与可钤次数。
 * 边界纪律：越界一律返回带错误码的确定对象，不抛异常；所有除法先验分母，杜绝除零。
 */
class InkPasteFormHost {

    /**
     * 对一只印泥盒做形制核算。
     *
     * 判定顺序（为什么这个顺序）：先拦 NaN/无穷大——非有限值参与大小比较会全部落空，
     * 若先比边界，非法值会混进合格分支；之后按盒径、盒深、盖径、盖身配合依次判，
     * 每条输入只归一个错误码，便于台账定位是哪一路尺寸出了问题。
     *
     * @param diameterMm 盒径（内口径，毫米）
     * @param depthMm 盒深（内深，毫米）
     * @param lidDiameterMm 盖径（毫米）
     * @return 形制结果，code 为 [FormCode.OK] 时派生量有效
     */
    fun evaluate(
        diameterMm: Double,
        depthMm: Double,
        lidDiameterMm: Double,
    ): InkPasteFormModel {
        // 非有限值最先拦截：NaN 与 ±Inf 无法做几何运算，记错误码 5。
        if (!diameterMm.isFinite() || !depthMm.isFinite() || !lidDiameterMm.isFinite()) {
            return InkPasteFormModel(
                diameterMm = diameterMm,
                depthMm = depthMm,
                lidDiameterMm = lidDiameterMm,
                volumeMm3 = 0.0,
                capacityMl = 0.0,
                rimWidthMm = 0.0,
                stamps = 0L,
                code = FormCode.ERR_NAN,
                note = "参数含 NaN 或无穷大，无法核算形制",
            )
        }

        // 盒径越界：内腔口径直接决定能否容纳印面，最先判。
        if (diameterMm < MIN_DIAMETER_MM || diameterMm > MAX_DIAMETER_MM) {
            return InkPasteFormModel(
                diameterMm, depthMm, lidDiameterMm,
                volumeMm3 = 0.0, capacityMl = 0.0, rimWidthMm = 0.0, stamps = 0L,
                code = FormCode.ERR_DIAMETER,
                note = "盒径 ${fmt(diameterMm)} 毫米超出 [$MIN_DIAMETER_MM, $MAX_DIAMETER_MM] 工艺范围",
            )
        }

        // 盒深越界：深浅决定存泥量与翻泥难易，次之判。
        if (depthMm < MIN_DEPTH_MM || depthMm > MAX_DEPTH_MM) {
            return InkPasteFormModel(
                diameterMm, depthMm, lidDiameterMm,
                volumeMm3 = 0.0, capacityMl = 0.0, rimWidthMm = 0.0, stamps = 0L,
                code = FormCode.ERR_DEPTH,
                note = "盒深 ${fmt(depthMm)} 毫米超出 [$MIN_DEPTH_MM, $MAX_DEPTH_MM] 工艺范围",
            )
        }

        // 盖径自身越界：先看盖径有没有出工艺档，再看盖身配合。
        if (lidDiameterMm < MIN_LID_DIAMETER_MM || lidDiameterMm > MAX_LID_DIAMETER_MM) {
            return InkPasteFormModel(
                diameterMm, depthMm, lidDiameterMm,
                volumeMm3 = 0.0, capacityMl = 0.0, rimWidthMm = 0.0, stamps = 0L,
                code = FormCode.ERR_LID,
                note = "盖径 ${fmt(lidDiameterMm)} 毫米超出 [$MIN_LID_DIAMETER_MM, $MAX_LID_DIAMETER_MM] 工艺范围",
            )
        }

        // 盖身配合：盖径必须不小于盒径，否则密封面宽为负、盖扣不住。
        if (lidDiameterMm < diameterMm) {
            val badRim = (lidDiameterMm - diameterMm) / 2.0
            return InkPasteFormModel(
                diameterMm, depthMm, lidDiameterMm,
                volumeMm3 = 0.0, capacityMl = 0.0, rimWidthMm = badRim, stamps = 0L,
                code = FormCode.ERR_LID_NARROW,
                note = "盖径小于盒径，密封面宽 ${fmt(badRim)} 毫米为负，盖沿不封口",
            )
        }

        // 合格分支：内腔按圆柱体核算。半径取盒径之半，体积 = π r² h。
        val radiusMm = diameterMm / 2.0
        val volumeMm3 = PI * radiusMm * radiusMm * depthMm
        val capacityMl = volumeMm3 / MM3_PER_ML
        // 密封面宽：盖与盒半径之差，沿盖沿一圈均匀压在盒口上。
        val rimWidthMm = (lidDiameterMm - diameterMm) / 2.0
        // 除零防护：单次蘸泥量是常量且应大于零；这里再判一次，防御常量被后续改动压成 0。
        val stamps = if (PER_STAMP_MM3 > 0.0) {
            floor(volumeMm3 / PER_STAMP_MM3).toLong()
        } else {
            0L
        }

        return InkPasteFormModel(
            diameterMm = diameterMm,
            depthMm = depthMm,
            lidDiameterMm = lidDiameterMm,
            volumeMm3 = volumeMm3,
            capacityMl = capacityMl,
            rimWidthMm = rimWidthMm,
            stamps = stamps,
            code = FormCode.OK,
            note = "形制合格：容泥 ${fmt(capacityMl)} 毫升，密封面宽 ${fmt(rimWidthMm)} 毫米，可钤 $stamps 次",
        )
    }

    /**
     * 按印面边长反推最小推荐盒样。
     * 为什么留余量：印面要能在盒内转着蘸泥，盒径至少比印面边长大出一圈壁距；
     * 盒深取工艺下限即可满足短期存泥，盖径按盒径加一圈密封边宽。
     *
     * @param sealSideMm 印面边长（毫米），非正按残件退回空码
     * @return 推荐盒样，code 为 OK 时尺寸可直接采用
     */
    fun recommendForSeal(sealSideMm: Double): InkPasteFormModel {
        if (!sealSideMm.isFinite() || sealSideMm <= 0.0) {
            return InkPasteFormModel(
                0.0, 0.0, 0.0,
                volumeMm3 = 0.0, capacityMl = 0.0, rimWidthMm = 0.0, stamps = 0L,
                code = FormCode.ERR_DIAMETER,
                note = "印面边长非法，无法推荐盒样",
            )
        }
        // 盒径 = 印面边长 + 两侧壁距（壁距取壁厚加间隙的经验和），再夹回工艺档。
        val diameter = (sealSideMm + 2.0 * (WALL_THICKNESS_MM + LID_CLEARANCE_MM))
            .coerceIn(MIN_DIAMETER_MM, MAX_DIAMETER_MM)
        val depth = MIN_DEPTH_MM
        val lid = (diameter + 2.0 * LID_CLEARANCE_MM).coerceIn(MIN_LID_DIAMETER_MM, MAX_LID_DIAMETER_MM)
        return evaluate(diameter, depth, lid)
    }

    /**
     * 对比两只盒子的形制差。
     * 对比口径：容量差为主，密封面宽差与次数差为辅；两侧任一为越界样，对比仍出确定值，
     * 不抛异常，差值按安全缺省记。
     */
    fun compare(left: InkPasteFormModel, right: InkPasteFormModel): FormCompareModel {
        val validLeft = left.code == FormCode.OK
        val validRight = right.code == FormCode.OK
        if (!validLeft || !validRight) {
            return FormCompareModel(
                capacityDeltaMl = 0.0,
                rimDeltaMm = 0.0,
                stampsDelta = 0L,
                larger = "tie",
                note = "含越界盒样，不做有效对比",
            )
        }
        val capacityDelta = left.capacityMl - right.capacityMl
        val rimDelta = left.rimWidthMm - right.rimWidthMm
        val stampsDelta = left.stamps - right.stamps
        val larger = when {
            capacityDelta > 0.0 -> "left"
            capacityDelta < 0.0 -> "right"
            else -> "tie"
        }
        return FormCompareModel(
            capacityDeltaMl = capacityDelta,
            rimDeltaMm = rimDelta,
            stampsDelta = stampsDelta,
            larger = larger,
            note = "左盒容量差 ${fmt(capacityDelta)} 毫升，次数差 $stampsDelta",
        )
    }

    /**
     * 印面占盒底面积比。
     * 口径：印面边长平方除以盒底圆面积；比值过大说明盒径偏紧，过小说明盒径偏松。
     * 盒样越界或印面边长非正时返回 0，不做除零。
     */
    fun sealFootprintRatio(model: InkPasteFormModel, sealSideMm: Double): Double {
        if (model.code != FormCode.OK || !sealSideMm.isFinite() || sealSideMm <= 0.0) return 0.0
        val boxArea = PI * (model.diameterMm / 2.0) * (model.diameterMm / 2.0)
        if (boxArea <= 0.0) return 0.0
        val sealArea = sealSideMm * sealSideMm
        return sealArea / boxArea
    }

    /** 数字判语格式化：保留两位小数，避免台账里出现一长串浮点尾数。 */
    private fun fmt(v: Double): String {
        // 防御性兜底：理论上进入本函数的都是有限值，万一上游漏判，也输出确定字符串。
        if (!v.isFinite()) return "非有限"
        return String.format("%.2f", v)
    }
}
