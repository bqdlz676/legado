package io.legado.app.core.host.notchrestblank

/**
 * 卧凹托·兜底 Host：六种异常输入各返确定兜底对象，全程不抛异常、不返 null。
 */
class NotchrestblankHost {

    /**
     * 兜底主入口：按固定顺序识别形态并返回安全参数。
     * 顺序写死：全 NaN → 负架长 → 空峰形 → 零峰高 → 极巨 → 极微 → 正常。
     * 为什么 NaN 最先：NaN 参与大小比较恒为 false，不先拦会漏判并滑到正常分支。
     */
    fun resolve(length: Double, height: Double, count: Int): NotchrestblankFallback {
        // 分支一：参数全 NaN（含单项 NaN 的脏值），回退默认尺度。
        if (length.isNaN() || height.isNaN()) {
            return allNaN()
        }
        // 分支二：架长为负，尺寸非法。
        if (length < 0.0) {
            return negativeLength()
        }
        // 分支三：峰数为 0 或负，空峰形不成架。
        if (count <= 0) {
            return emptyShape()
        }
        // 分支四：峰高恰为 0，无抬笔空间。
        if (height == 0.0) {
            return zeroHeight()
        }
        // 分支五：任一参数超上限，极巨。
        if (NotchrestblankCalc.isHuge(length, height, count)) {
            return huge()
        }
        // 分支六：尺寸低于下限，极微。
        if (NotchrestblankCalc.isTiny(length, height)) {
            return tiny()
        }
        // 正常分支：回显原值，安全参数即入参本身。
        return NotchrestblankFallback(
            code = NotchrestblankCode.OK,
            label = NotchrestblankCalc.labelOf(NotchrestblankCode.OK),
            safeLength = length,
            safeHeight = height,
            safeCount = count,
            message = "入参正常，无需兜底",
        )
    }

    /** 兜底一：空峰形——峰数为 0，补默认五峰。 */
    fun emptyShape(): NotchrestblankFallback {
        return NotchrestblankFallback(
            code = NotchrestblankCode.EMPTY_SHAPE,
            label = NotchrestblankCalc.labelOf(NotchrestblankCode.EMPTY_SHAPE),
            safeLength = NotchrestblankLimit.SAFE_LENGTH,
            safeHeight = NotchrestblankLimit.SAFE_HEIGHT,
            safeCount = NotchrestblankLimit.SAFE_COUNT,
            message = "空峰形：补默认五峰常规款",
        )
    }

    /** 兜底二：零峰高——峰高 0，补默认峰高。 */
    fun zeroHeight(): NotchrestblankFallback {
        return NotchrestblankFallback(
            code = NotchrestblankCode.ZERO_HEIGHT,
            label = NotchrestblankCalc.labelOf(NotchrestblankCode.ZERO_HEIGHT),
            safeLength = NotchrestblankLimit.SAFE_LENGTH,
            safeHeight = NotchrestblankLimit.SAFE_HEIGHT,
            safeCount = NotchrestblankLimit.SAFE_COUNT,
            message = "零峰高：补默认峰高",
        )
    }

    /** 兜底三：负架长——长度为负，补默认架长。 */
    fun negativeLength(): NotchrestblankFallback {
        return NotchrestblankFallback(
            code = NotchrestblankCode.NEG_LENGTH,
            label = NotchrestblankCalc.labelOf(NotchrestblankCode.NEG_LENGTH),
            safeLength = NotchrestblankLimit.SAFE_LENGTH,
            safeHeight = NotchrestblankLimit.SAFE_HEIGHT,
            safeCount = NotchrestblankLimit.SAFE_COUNT,
            message = "负架长：补默认架长",
        )
    }

    /** 兜底四：参数全 NaN——数值不可用，整组回默认尺度。 */
    fun allNaN(): NotchrestblankFallback {
        return NotchrestblankFallback(
            code = NotchrestblankCode.ALL_NAN,
            label = NotchrestblankCalc.labelOf(NotchrestblankCode.ALL_NAN),
            safeLength = NotchrestblankLimit.SAFE_LENGTH,
            safeHeight = NotchrestblankLimit.SAFE_HEIGHT,
            safeCount = NotchrestblankLimit.SAFE_COUNT,
            message = "参数全 NaN：整组回默认尺度",
        )
    }

    /** 兜底五：极巨——超上限，压回常规上限内的默认尺度。 */
    fun huge(): NotchrestblankFallback {
        return NotchrestblankFallback(
            code = NotchrestblankCode.HUGE,
            label = NotchrestblankCalc.labelOf(NotchrestblankCode.HUGE),
            safeLength = NotchrestblankLimit.SAFE_LENGTH,
            safeHeight = NotchrestblankLimit.SAFE_HEIGHT,
            safeCount = NotchrestblankLimit.SAFE_COUNT,
            message = "极巨：压回默认常规尺度",
        )
    }

    /** 兜底六：极微——低于下限，补到默认尺度。 */
    fun tiny(): NotchrestblankFallback {
        return NotchrestblankFallback(
            code = NotchrestblankCode.TINY,
            label = NotchrestblankCalc.labelOf(NotchrestblankCode.TINY),
            safeLength = NotchrestblankLimit.SAFE_LENGTH,
            safeHeight = NotchrestblankLimit.SAFE_HEIGHT,
            safeCount = NotchrestblankLimit.SAFE_COUNT,
            message = "极微：补到默认常规尺度",
        )
    }

    /**
     * 兜底注记描述：把兜底结果拼成一行中文说明，供日志与卡片展示。
     * 正常条目回显尺度，兜底条目写形态名与补回的默认尺度。
     */
    fun describe(fallback: NotchrestblankFallback): String {
        if (fallback.code == NotchrestblankCode.OK) {
            return "入参正常：架长${fallback.safeLength} 峰高${fallback.safeHeight} 峰数${fallback.safeCount}"
        }
        return "${fallback.label}：补默认尺度" +
            "（架长${fallback.safeLength} 峰高${fallback.safeHeight} 峰数${fallback.safeCount}）"
    }

    /** 批量兜底：逐条 resolve，保持入参顺序，单条异常不影响其余条目。 */
    fun resolveAll(items: List<Triple<Double, Double, Int>>): List<NotchrestblankFallback> {
        return items.map { resolve(it.first, it.second, it.third) }
    }

    /** 批量结果中出现过的兜底码去重表：供看哪几类异常来料出现过。 */
    fun distinctFallbackCodes(results: List<NotchrestblankFallback>): Set<Int> {
        return results.filter { NotchrestblankCalc.isFallbackCode(it.code) }.map { it.code }.toSet()
    }

    /** 默认尺度说明文字：供兜底卡片统一展示补回的常规款参数。 */
    fun defaultSpecText(): String {
        val defaults = NotchrestblankCalc.safeDefaults()
        return "默认常规款：架长${defaults.first} 峰高${defaults.second} 峰数${defaults.third}"
    }

    /** 兜底结果安全自检：补回的尺度必须仍在工艺上下限内，否则视为兜底失败。 */
    fun isSafeResult(fallback: NotchrestblankFallback): Boolean {
        return NotchrestblankCalc.safeWithinLimit(
            fallback.safeLength,
            fallback.safeHeight,
            fallback.safeCount,
        )
    }

    /**
     * 幂等复核：同一入参连解两次，状态码与安全参数应完全一致。
     * 兜底为常量映射，复算必然等值。
     */
    fun isIdempotent(length: Double, height: Double, count: Int): Boolean {
        val first = resolve(length, height, count)
        val second = resolve(length, height, count)
        return first.code == second.code &&
            first.safeLength == second.safeLength &&
            first.safeHeight == second.safeHeight &&
            first.safeCount == second.safeCount
    }
}
