// 文件：AcademyhallformStats.kt
// 职责：形制推算结果的落盘对象；只承载派生数值与注记，不含判定流程，便于验收逐字段对照。
package io.legado.app.core.host.academyhallform

/**
 * 讲堂形制推算结果。
 * 为什么结果对象带错误码而不是 nullable 字段：越界时也要回一个确定对象，字段给安全零值，
 * 上层凭 issueCode 判断是否采用；禁止出现 null，也禁止用抛异常代替错误码。
 */
data class AcademyhallformStats(
    val area: Double,            // 占地面积：面阔乘进深，单位平方米
    val usableArea: Double,     // 扣通道折减后的布席面积，单位平方米
    val podiumArea: Double,      // 讲台估排面积，单位平方米
    val aisleArea: Double,        // 通道与甬道面积，单位平方米
    val aislePlusPodiumArea: Double, // 讲台与通道合计占地，单位平方米
    val estimatedSeatWidth: Double,  // 实估席宽：面阔除以每排席数，单位米
    val estimatedRowDepth: Double,    // 实估排距：进深除以排数，单位米
    val layoutMatch: Boolean,       // 面积容量与排布容量是否接近（差不超一成）
    val perSeatArea: Double,     // 既定席位下的单席面积，单位平方米每席
    val capacity: Int,          // 按面积定额反推的可容听众上限，向下取整
    val layoutCapacity: Int,      // 按排距席宽排布的可容席数：排数乘每排席数
    val conservativeCapacity: Int, // 两种容量口径取小，作为保守可容上限
    val rows: Int,               // 按标准排距估算的排数，向下取整
    val seatsPerRow: Int,        // 按标准席宽估算的每排席数，向下取整
    val sightCenter: Double,    // 中轴末排距讲台距离，单位米
    val sightFar: Double,        // 末排两角距讲台的最远视线距离，单位米
    val overload: Boolean,       // 既定座席是否超出保守容量
    val densityRatio: Double,    // 实际单席面积对标准定额的比值，小于 1 为拥挤
    val densityGrade: String,    // 拥挤等级：宽松 / 合制 / 拥挤 / 逼仄
    val rowDepthOk: Boolean,      // 排距估算是否成排：排数大于零即口径成立
    val seatWidthOk: Boolean,     // 席宽估算是否成列：每排席数大于零即口径成立
    val zone: String,            // 听区判定：近听区 / 中听区 / 远听区
    val issueCode: Int,          // 错误码，0 为通过；码位见 AcademyhallformIssue
    val note: String             // 判定注记：说明口径与兜底理由，供史料注记层引用
) {
    // 是否有效：仅错误码为 0 时结果可采用；其余情形字段均为安全零值
    val valid: Boolean get() = issueCode == AcademyhallformIssue.OK

    companion object {
        // 非法输入兜底对象：几何字段归零、容量归零、等级留空，注记写明错误码对应的原因
        // 为什么在这里统一造：Host 各分支共用同一份零值口径，避免不同分支补出不一致的默认值
        fun invalid(code: Int, message: String): AcademyhallformStats = AcademyhallformStats(
            area = 0.0,
            usableArea = 0.0,
            podiumArea = 0.0,
            aisleArea = 0.0,
            aislePlusPodiumArea = 0.0,
            estimatedSeatWidth = 0.0,
            estimatedRowDepth = 0.0,
            layoutMatch = false,
            perSeatArea = 0.0,
            capacity = 0,
            layoutCapacity = 0,
            conservativeCapacity = 0,
            rows = 0,
            seatsPerRow = 0,
            sightCenter = 0.0,
            sightFar = 0.0,
            overload = false,
            densityRatio = 0.0,
            densityGrade = "",
            rowDepthOk = false,
            seatWidthOk = false,
            zone = "",
            issueCode = code,
            note = message
        )

        // 合法输入结果对象：由 Host 填齐派生值，注记给出采用口径
        fun ok(
            area: Double,
            usableArea: Double,
            podiumArea: Double,
            aisleArea: Double,
            aislePlusPodiumArea: Double,
            estimatedSeatWidth: Double,
            estimatedRowDepth: Double,
            layoutMatch: Boolean,
            perSeatArea: Double,
            capacity: Int,
            layoutCapacity: Int,
            conservativeCapacity: Int,
            rows: Int,
            seatsPerRow: Int,
            sightCenter: Double,
            sightFar: Double,
            overload: Boolean,
            densityRatio: Double,
            densityGrade: String,
            rowDepthOk: Boolean,
            seatWidthOk: Boolean,
            zone: String,
            note: String
        ): AcademyhallformStats = AcademyhallformStats(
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
            issueCode = AcademyhallformIssue.OK,
            note = note
        )
    }
}
