package io.legado.app.core.host.bronzeblank

/**
 * bronzeblank 兜底宿主：六种输入形态各返回确定的 BlankSample。
 * 适用条件：尺寸口径同为毫米；缺测以 NaN 表示，零与极值走各自兜底分支。
 * 设计约束：任何入口都不返回 null、不抛异常；钳制与归一在宿主内闭环，上层只取对象。
 */
class BronzeblankHost {

    /** 空采样：三元组全零时返回默认占位口径，标记为空采样便于图谱灰态展示。 */
    fun emptySample(): BlankSample {
        return BlankSample(
            rimDiameter = BLANK_DEFAULT_RIM,
            bellyDepth = BLANK_DEFAULT_BELLY,
            legHeight = BLANK_DEFAULT_LEG,
            kind = BlankKind.EMPTY_SAMPLE,
            normalized = true,
            note = "采样为空，按默认中小型礼器口径占位"
        )
    }

    /** 单值重复：一个量测值复制到三维；值缺测或越界时先归一到默认或量程内。 */
    fun singleValue(value: Double): BlankSample {
        val settled = settle(value, BLANK_DEFAULT_RIM)
        return BlankSample(
            rimDiameter = settled,
            bellyDepth = settled,
            legHeight = settled,
            kind = BlankKind.SINGLE_VALUE,
            normalized = settled != value,
            note = "仅单一量测值，三维重复取值"
        )
    }

    /** 零腹深：腹深固定记零，口沿与足高缺测时回默认，供浅腹残件兜底。 */
    fun zeroBelly(rim: Double, leg: Double): BlankSample {
        val settledRim = settle(rim, BLANK_DEFAULT_RIM)
        val settledLeg = settle(leg, BLANK_DEFAULT_LEG)
        return BlankSample(
            rimDiameter = settledRim,
            bellyDepth = 0.0,
            legHeight = settledLeg,
            kind = BlankKind.ZERO_BELLY,
            normalized = !rim.isFinite() || !leg.isFinite() || rim <= 0.0 || leg <= 0.0,
            note = "腹深登记为零，按无腹残件占位"
        )
    }

    /** 全缺测：三维均为 NaN 时归一到默认口径，标记全缺测。 */
    fun allNaN(): BlankSample {
        return BlankSample(
            rimDiameter = BLANK_DEFAULT_RIM,
            bellyDepth = BLANK_DEFAULT_BELLY,
            legHeight = BLANK_DEFAULT_LEG,
            kind = BlankKind.ALL_NAN,
            normalized = true,
            note = "三项尺寸均缺测，归一为默认口径"
        )
    }

    /** 极大钳制：任一尺寸超上限时整体钳到上限，保留原始过大倾向的标记。 */
    fun hugeClamped(rim: Double, belly: Double, leg: Double): BlankSample {
        return BlankSample(
            rimDiameter = clampUpper(rim),
            bellyDepth = clampUpper(belly),
            legHeight = clampUpper(leg),
            kind = BlankKind.HUGE_CLAMPED,
            normalized = true,
            note = "尺寸超出量程上限，按极大值钳制"
        )
    }

    /** 极小钳制：任一尺寸低于下限时整体钳到下限，负值与缺测一并归一。 */
    fun tinyClamped(rim: Double, belly: Double, leg: Double): BlankSample {
        return BlankSample(
            rimDiameter = clampLower(rim),
            bellyDepth = clampLower(belly),
            legHeight = clampLower(leg),
            kind = BlankKind.TINY_CLAMPED,
            normalized = true,
            note = "尺寸低于量程下限，按极小值钳制"
        )
    }

    /** 综合路由：按缺测—全零—零腹深—极大—极小—单值—正常的顺序判定，先命中先归。 */
    fun resolve(rim: Double, belly: Double, leg: Double): BlankSample {
        if (rim.isNaN() && belly.isNaN() && leg.isNaN()) {
            return allNaN()
        }
        if (rim == 0.0 && belly == 0.0 && leg == 0.0) {
            return emptySample()
        }
        if (belly == 0.0) {
            return zeroBelly(rim, leg)
        }
        if (rim > BLANK_MAX_MM || belly > BLANK_MAX_MM || leg > BLANK_MAX_MM) {
            return hugeClamped(rim, belly, leg)
        }
        if (rim < BLANK_MIN_MM || belly < BLANK_MIN_MM || leg < BLANK_MIN_MM) {
            return tinyClamped(rim, belly, leg)
        }
        if (rim == belly && belly == leg) {
            return singleValue(rim)
        }
        return BlankSample(
            rimDiameter = rim,
            bellyDepth = belly,
            legHeight = leg,
            kind = BlankKind.NORMAL,
            normalized = false,
            note = "采样完整，按正常器物登记"
        )
    }

    /** 是否正常态：仅 NORMAL 算有效采样，其余均为空态兜底。 */
    fun isNormal(sample: BlankSample): Boolean {
        return sample.kind == BlankKind.NORMAL
    }

    /** 只判路由类型：resolve 的纯分类版本，供预览态提前决定卡片样式。 */
    fun routeKind(rim: Double, belly: Double, leg: Double): BlankKind {
        return resolve(rim, belly, leg).kind
    }

    /** 兜底描述：按类型取路由动作文本，正常态返回登记说明。 */
    fun describe(sample: BlankSample): String {
        val route = blankRoutes().first { it.kind == sample.kind }
        return "${sample.kind.label}：${route.action}"
    }

    /** 默认占位复制：返回一套与默认口径一致的采样对象，供新建卡片初始化。 */
    fun defaultSample(): BlankSample {
        val triple = defaultTriple()
        return BlankSample(
            rimDiameter = triple.first,
            bellyDepth = triple.second,
            legHeight = triple.third,
            kind = BlankKind.NORMAL,
            normalized = false,
            note = "默认占位采样"
        )
    }

    /** 数值归一：非有限（NaN / ±Inf）回默认，非正回默认，正值保留，供单值与零腹深分支复用。 */
    private fun settle(value: Double, default: Double): Double {
        if (!value.isFinite() || value <= 0.0) {
            return default
        }
        return value
    }

    /** 上限钳制：非有限（NaN / ±Inf）回默认，超过上限记上限，其余保留。 */
    private fun clampUpper(value: Double): Double {
        if (!value.isFinite()) {
            return BLANK_DEFAULT_RIM
        }
        return if (value > BLANK_MAX_MM) BLANK_MAX_MM else value
    }

    /** 下限钳制：非有限（NaN / ±Inf）与负值回下限，低于下限记下限，其余保留。 */
    private fun clampLower(value: Double): Double {
        if (!value.isFinite() || value <= 0.0) {
            return BLANK_MIN_MM
        }
        return if (value < BLANK_MIN_MM) BLANK_MIN_MM else value
    }
}
