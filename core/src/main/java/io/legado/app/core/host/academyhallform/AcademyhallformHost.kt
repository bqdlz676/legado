// 文件：AcademyhallformHost.kt
// 职责：形制判定与几何推算的执行层；先校验后派生，越界回错误码对象，全程不抛异常。
package io.legado.app.core.host.academyhallform

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 讲堂形制推算宿主。
 * 为什么设计成无状态纯函数：同一模型重复推算必须得到同一结果，便于幂等验收；
 * 适用条件：输入模型字段可能含 NaN、负数与极巨值，Host 在入口处全部收束为错误码或安全零值。
 */
class AcademyhallformHost {

    /**
     * 主入口：由原始模型推算形制结果。
     * 为什么先校验后计算：非法量一旦进入乘法、除法与开方，会产出 NaN 或 Inf，事后难追；
     * 因此任一口径不过即回 invalid 对象，合法后才做几何派生。
     */
    fun evaluate(raw: AcademyhallformModel): AcademyhallformStats {
        // 第一步：按面阔、进深、座席、通道占比的顺序逐项校验，先出的错误码优先回注
        val issue = validate(raw)
        if (issue != AcademyhallformIssue.OK) {
            return AcademyhallformStats.invalid(issue, explain(issue))
        }

        // 第二步：占地面积。面阔乘进深是讲堂形制最基础的几何量，后续面积口径都由此派生
        val area = raw.width * raw.depth

        // 第三步：讲台与通道面积。讲台按占地一成估排，通道按占比折减，二者与布席面积分列
        val podiumArea = area * AcademyhallformModel.PODIUM_RATIO
        val aisleArea = area * raw.aisleRatio

        // 第四步：扣通道折减后的可用布席面积；讲台不另从布席面积重复扣除，避免双扣
        val usableArea = area * (1.0 - raw.aisleRatio)

        // 第五步：既定席位下的单席面积。座席已由校验保证大于 0，此处除零不会发生
        val perSeatArea = usableArea / raw.seats

        // 第六步：面积定额容量。按标准单席面积反推可容上限，向下取整，不留边角余量
        val capacity = floor(usableArea / AcademyhallformModel.STANDARD_SEAT_AREA).toInt()

        // 第七步：排数与每排席数。排距沿进深算，席宽沿面阔算，两项均向下取整，留通行余量
        val rows = floor(raw.depth / AcademyhallformModel.STANDARD_ROW_DEPTH).toInt()
        val seatsPerRow = floor(raw.width / AcademyhallformModel.STANDARD_SEAT_WIDTH).toInt()

        // 第八步：排布容量。排数乘每排席数，是按几何间距摆得下的席数，与面积口径互为印证
        val layoutCapacity = rows * seatsPerRow

        // 第九步：保守容量。两种口径取小：面积够摆不下、摆下面积不够，都以更紧的一侧为准
        val conservativeCapacity = min(capacity, layoutCapacity)

        // 第十步：讲台通道合计占地，与布席面积互为三分口径，便于核算用地构成
        val aislePlusPodiumArea = podiumArea + aisleArea

        // 第十一步：实估席宽与排距。按排布结果反推单席占位，与标准定额对照可看间距松紧
        val estimatedSeatWidth = if (seatsPerRow > 0) raw.width / seatsPerRow else 0.0
        val estimatedRowDepth = if (rows > 0) raw.depth / rows else 0.0

        // 第十二步：两种容量口径是否接近。差不超一成视为互证；相差过大说明尺寸或定额存疑
        val layoutMatch = closeEnough(capacity, layoutCapacity)

        // 第十步：视线距离。讲台设于前壁中轴，中轴末排距台即进深；末排两角为最远席，
        // 按直角三角形算斜边：sqrt(进深² + (面阔/2)²)，这是视线覆盖的最不利距离
        val sightCenter = raw.depth
        val sightFar = sqrt(raw.depth * raw.depth + (raw.width / 2.0) * (raw.width / 2.0))

        // 第十一步：拥挤度。实际单席面积对定额的比值，小于 1 表示比常制拥挤
        val densityRatio = perSeatArea / AcademyhallformModel.STANDARD_SEAT_AREA

        // 第十二步：拥挤等级。按比值分宽松、合制、拥挤、逼仄四档，逼仄档须提示减员扩堂
        val densityGrade = gradeDensity(densityRatio)

        // 第十三步：排布口径是否成立。排数或每排席数为零说明尺寸摆不下标准间距，注记层据此提示
        val rowDepthOk = rows > 0
        val seatWidthOk = seatsPerRow > 0

        // 第十四步：超载判定。既定座席超过保守容量即为超载，注记层据此提示扩席或减员
        val overload = raw.seats > conservativeCapacity

        // 第十五步：听区分级。以最远视线距离为准：近听区听得清，中听区需扩音，远听区宜分堂
        val zone = classifyZone(sightFar)

        return AcademyhallformStats.ok(
            area = area,
            usableArea = usableArea,
            podiumArea = podiumArea,
            aisleArea = aisleArea,
            aislePlusPodiumArea = aislePlusPodiumArea,
            estimatedSeatWidth = estimatedSeatWidth,
            estimatedRowDepth = estimatedRowDepth,
            layoutMatch = layoutMatch,
            perSeatArea = perSeatArea,
            capacity = capacity,
            layoutCapacity = layoutCapacity,
            conservativeCapacity = conservativeCapacity,
            rows = rows,
            seatsPerRow = seatsPerRow,
            sightCenter = sightCenter,
            sightFar = sightFar,
            overload = overload,
            densityRatio = densityRatio,
            densityGrade = densityGrade,
            rowDepthOk = rowDepthOk,
            seatWidthOk = seatWidthOk,
            zone = zone,
            note = "按面阔进深与既定座席推算，通道折减取常制一成五，容量取面积与排布口径之小"
        )
    }

    /**
     * 逐项校验输入口径。
     * 为什么校验顺序固定：面阔进深属几何前提，座席属排布前提，通道占比属折减前提；
     * 前提不成立时，后续口径无需再算，故按此顺序短路返回首个错误码。
     */
    private fun validate(raw: AcademyhallformModel): Int {
        // 面阔单项校验：有限数且在边长区间内，NaN 先被 isFinite 拦下
        if (!raw.widthValid()) {
            return AcademyhallformIssue.WIDTH_OUT_OF_RANGE
        }

        // 进深单项校验：口径同面阔；进深同时决定视线距离，越界时不允许进入开方
        if (!raw.depthValid()) {
            return AcademyhallformIssue.DEPTH_OUT_OF_RANGE
        }

        // 座席单项校验：负数与超上限归此码；空席在其后单独成码，避免除零口径混判
        if (!raw.seatsValid() || !raw.seatNonNegative) {
            return AcademyhallformIssue.SEATS_OUT_OF_RANGE
        }

        // 通道占比必须在 0 到 1；越界会让可用面积变负或倒扣，几何上不成立
        if (!raw.aisleRatioValid) {
            return AcademyhallformIssue.AISLE_RATIO_INVALID
        }

        // 座席为 0 时单席面积除零无意义；单独成码，由上层回空席注记，不与负数讹录混判
        if (raw.seats == 0) {
            return AcademyhallformIssue.ZERO_SEATS
        }

        return AcademyhallformIssue.OK
    }

    /**
     * 两值是否接近。
     * 为什么按相对差一成判：容量口径本有取整误差，绝对差会随讲堂规模放大；
     * 两值皆零时视为口径一致，不做除零比较。
     */
    private fun closeEnough(a: Int, b: Int): Boolean {
        if (a == 0 && b == 0) return true
        val base = max(a, b)
        if (base == 0) return false
        return kotlin.math.abs(a - b) <= base * 0.1
    }

    /**
     * 拥挤等级分档。
     * 为什么分四档而非只判挤不挤：宽松可加席、合制可维持、拥挤需留意、逼仄须处置，
     * 注记层按档给不同建议；阈值取定额比值，随标准单席面积口径联动。
     */
    private fun gradeDensity(ratio: Double): String = when {
        ratio >= AcademyhallformModel.LOOSE_RATIO -> "宽松"
        ratio >= AcademyhallformModel.FIT_RATIO -> "合制"
        ratio >= AcademyhallformModel.CROWD_RATIO -> "拥挤"
        else -> "逼仄"
    }

    /**
     * 听区分级。
     * 为什么以最远席为准：讲堂后排两角是视线与传声的最不利位置，近前排不能代表全堂；
     * 适用条件：距离阈值取常制听讲经验值，史料注记可按地域风习另行调整。
     */
    private fun classifyZone(sightFar: Double): String = when {
        sightFar <= AcademyhallformModel.NEAR_ZONE_LIMIT -> "近听区"
        sightFar <= AcademyhallformModel.MIDDLE_ZONE_LIMIT -> "中听区"
        else -> "远听区"
    }

    /**
     * 错误码注记文案。
     * 为什么文案集中在此：Host 各分支只回码位，解释口径统一维护，避免同一错误码写出两种说法；
     * 适用条件：文案面向史料注记层，不面向终端弹窗，故用短句说明越界口径。
     */
    private fun explain(code: Int): String = when (code) {
        AcademyhallformIssue.WIDTH_OUT_OF_RANGE -> "面阔越界：须为有限数且落在常制边长区间内"
        AcademyhallformIssue.DEPTH_OUT_OF_RANGE -> "进深越界：须为有限数且落在常制边长区间内"
        AcademyhallformIssue.SEATS_OUT_OF_RANGE -> "座席数越界：须为非负且不超单体讲堂上限"
        AcademyhallformIssue.AISLE_RATIO_INVALID -> "通道占比越界：须落在 0 到 1 之间"
        AcademyhallformIssue.ZERO_SEATS -> "座席为零：空席讲堂不推算单席面积与容量"
        else -> "形制输入未通过校验"
    }
}
