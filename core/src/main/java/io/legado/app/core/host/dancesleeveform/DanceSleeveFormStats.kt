package io.legado.app.core.host.dancesleeveform

/**
 * 舞姿形态统计层：对一批 [DanceSleeveFormOutput] 做汇总。
 * 口径：只统计有效条目上的几何均值；无效条目计入失败计数与错误码分布，不参与均值。
 * 空输入返回全零的确定汇总对象，调用方无需判空。
 */
class DanceSleeveFormStats {

    /** 汇总结果：所有字段可空安全读取，空批次时均值取 0、占比取 0。 */
    data class Summary(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val avgArcLength: Double,
        val maxRadius: Double,
        val totalFollowDelay: Double,
        val validRatio: Double,
        val byCode: Map<Int, Int>
    ) {
        /** 是否全部有效：舞队是否可以直接进入排序层的判定依据。 */
        val allValid: Boolean get() = total > 0 && invalidCount == 0

        /** 是否为空批次：空表与全失败在界面上需要区分提示。 */
        val isEmpty: Boolean get() = total == 0
    }

    /** 汇总入口：顺序遍历一次完成计数与累加，避免重复扫表。 */
    fun summarize(outputs: List<DanceSleeveFormOutput>): Summary {
        if (outputs.isEmpty()) {
            return Summary(0, 0, 0, 0.0, 0.0, 0.0, 0.0, emptyMap())
        }
        var valid = 0
        var invalid = 0
        var arcSum = 0.0
        var radiusMax = 0.0
        var delaySum = 0.0
        val codeBucket = mutableMapOf<Int, Int>()
        for (item in outputs) {
            codeBucket[item.code] = (codeBucket[item.code] ?: 0) + 1
            if (item.ok) {
                valid += 1
                arcSum += item.arcLength
                delaySum += item.followDelay
                if (item.radius > radiusMax) {
                    radiusMax = item.radius
                }
            } else {
                invalid += 1
            }
        }
        val avgArc = if (valid == 0) 0.0 else arcSum / valid
        val ratio = if (outputs.isEmpty()) 0.0 else valid.toDouble() / outputs.size
        return Summary(
            total = outputs.size,
            validCount = valid,
            invalidCount = invalid,
            avgArcLength = avgArc,
            maxRadius = radiusMax,
            totalFollowDelay = delaySum,
            validRatio = ratio,
            byCode = codeBucket.toMap()
        )
    }

    /** 单条几何量是否落在可展示区间：半径与弧长为负即视为异常展示。展示前过滤负值几何量，避免界面画出负尺度。 */
    fun presentable(item: DanceSleeveFormOutput): Boolean =
        item.ok && item.arcLength >= 0.0 && item.radius >= 0.0 && item.followDelay >= 0.0

    /** 有效条目中轨迹半径的档位：供界面按大/中/小袖分组，阈值取自舞阵常见尺度。 */
    fun radiusBand(radius: Double): String = when {
        radius <= 0.0 -> "无迹"
        radius < 60.0 -> "小袖"
        radius < 120.0 -> "中袖"
        else -> "大袖"
    }

    /** 随动延迟档位：延迟越长说明袖梢越滞后，编舞时需要预留更长的甩袖时值。 */
    fun delayBand(delay: Double): String = when {
        delay <= 0.0 -> "无滞后"
        delay < 0.5 -> "轻滞后"
        delay < 1.0 -> "中滞后"
        else -> "重滞后"
    }

    /** 半径档位分桶：有效条目按小/中/大袖归类计数，空桶记 0。固定四桶，列示顺序与空桶口径都稳定。 */
    fun radiusBands(outputs: List<DanceSleeveFormOutput>): Map<String, Int> {
        val bucket = mutableMapOf("无迹" to 0, "小袖" to 0, "中袖" to 0, "大袖" to 0)
        for (item in outputs) {
            if (item.ok) {
                val band = radiusBand(item.radius)
                bucket[band] = (bucket[band] ?: 0) + 1
            }
        }
        return bucket.toMap()
    }

    /** 延迟档位分桶：轻/中/重滞后分别计数，供编排层预估甩袖时值。固定三桶加无滞后，空桶同样记 0。 */
    fun delayBands(outputs: List<DanceSleeveFormOutput>): Map<String, Int> {
        val bucket = mutableMapOf("无滞后" to 0, "轻滞后" to 0, "中滞后" to 0, "重滞后" to 0)
        for (item in outputs) {
            if (item.ok) {
                val band = delayBand(item.followDelay)
                bucket[band] = (bucket[band] ?: 0) + 1
            }
        }
        return bucket.toMap()
    }

    /** 最滞后条目：返回 followDelay 最大的有效结果；空表返回 null。 */
    fun slowest(outputs: List<DanceSleeveFormOutput>): DanceSleeveFormOutput? =
        outputs.filter { it.ok }.maxByOrNull { it.followDelay }

    /** 错误码分布的中文释义表：与 Host.explain 保持同一套口径。 */
    fun codeLabel(code: Int): String = when (code) {
        DanceSleeveFormCode.OK -> "有效"
        DanceSleeveFormCode.ERR_SLEEVE -> "袖长非法"
        DanceSleeveFormCode.ERR_TILT -> "倾角非法"
        DanceSleeveFormCode.ERR_STEP -> "步距非法"
        DanceSleeveFormCode.ERR_EXTREME -> "极巨值拦截"
        else -> "未知"
    }
}
