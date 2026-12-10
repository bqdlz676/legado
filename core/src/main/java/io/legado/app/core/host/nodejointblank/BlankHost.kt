package io.legado.app.core.host.nodejointblank

// 六种兜底编排层：按类型分派到对应回落分支，每个分支都返回确定安全对象。
// 全程不抛异常、不返回 null；修正口径集中在 BlankStats，本层只做分派与说明。

/** 兜底解析入口；无内部状态，同一入参重复解析结果一致（幂等）。 */
class BlankHost {

    /**
     * 主入口。
     * 为什么类型分派与夹取回落收口在本入口：六类分支顺序、边界夹取与默认回落只随本入口推进，
     * 外部不就地改安全值，同一脏入参重复解析回落一致，未识别类型也落全默认而不抛异常。
     */
    fun resolve(input: BlankInput): BlankResult {
        val safe = when (input.kind) {
            BlankKind.EMPTY_SEGMENT -> emptySegment(input)
            BlankKind.ZERO_WALL -> zeroWall(input)
            BlankKind.NEGATIVE_LENGTH -> negativeLength(input)
            BlankKind.ALL_NAN -> allNan(input)
            BlankKind.HUGE -> huge(input)
            BlankKind.TINY -> tiny(input)
            else -> BlankStats.defaultSafe("未识别兜底类型，回落默认竹段")
        }
        val code = if (safe.note.startsWith("未识别")) {
            BlankCode.ERR_UNKNOWN_KIND
        } else {
            BlankCode.OK_FALLBACK
        }
        return BlankResult(code = code, kind = input.kind, safe = safe)
    }

    /** 便捷重载：直接传类型与三个数值，供脚本式调用与测试使用。 */
    fun resolve(kind: BlankKind, diameter: Double, wall: Double, length: Double): BlankResult =
        resolve(BlankInput(kind, diameter, wall, length))

    /** 空竹段：总长不可用（缺失、非正或非有限），按最短可刻段回落；
     *  直径与壁厚仍走常规夹取，避免空段连带把可用幅面也丢掉。 */
    private fun emptySegment(input: BlankInput): BlankSafe {
        val (d, dc) = BlankStats.sanitizeDiameter(input.diameter)
        val (w, wc) = BlankStats.sanitizeWall(input.wall)
        return BlankStats.compose(
            diameter = d,
            wall = w,
            length = BlankBound.LEN_MIN,
            diaClamped = dc,
            wallClamped = wc,
            lenClamped = true,
            note = "空竹段：总长不可用，按最短可刻段 ${BlankBound.LEN_MIN} 毫米回落"
        )
    }

    /** 零壁厚：壁厚为 0 或缺值，壁板无法受力，提到壁厚下限；
     *  不把壁厚置 0 参与后续测算，否则面积口径会被除零或压成废件。 */
    private fun zeroWall(input: BlankInput): BlankSafe {
        val (d, dc) = BlankStats.sanitizeDiameter(input.diameter)
        val (l, lc) = BlankStats.sanitizeLength(input.length)
        return BlankStats.compose(
            diameter = d,
            wall = BlankBound.WALL_MIN,
            length = l,
            diaClamped = dc,
            wallClamped = true,
            lenClamped = lc,
            note = "零壁厚：壁板无受力余量，提到壁厚下限 ${BlankBound.WALL_MIN} 毫米"
        )
    }

    /** 负节长：长度为负与实际下料方向不符，不可取绝对值使用（负长常代表录入符号错），
     *  直接提到长度下限，交人工复核原始记录。 */
    private fun negativeLength(input: BlankInput): BlankSafe {
        val (d, dc) = BlankStats.sanitizeDiameter(input.diameter)
        val (w, wc) = BlankStats.sanitizeWall(input.wall)
        return BlankStats.compose(
            diameter = d,
            wall = w,
            length = BlankBound.LEN_MIN,
            diaClamped = dc,
            wallClamped = wc,
            lenClamped = true,
            note = "负节长：长度符号异常，提到长度下限 ${BlankBound.LEN_MIN} 毫米待复核"
        )
    }

    /** 参数全 NaN：三项均为缺值，不再做区间夹取，整套回落默认竹段；
     *  逐项保留缺值会让下游误以为有实测口径，故整体替换。 */
    private fun allNan(input: BlankInput): BlankSafe {
        return BlankStats.defaultSafe(
            "参数全 NaN：直径/壁厚/总长均缺值，回落默认竹段 " +
                "${BlankStats.DEFAULT_DIA}×${BlankStats.DEFAULT_WALL}×${BlankStats.DEFAULT_LEN}"
        )
    }

    /** 极巨：任一参数超上限，截到对应上限；
     *  超上限多为单位录入错（毫米录成厘米），截断后保留可测算量级。 */
    private fun huge(input: BlankInput): BlankSafe {
        val (d, dc) = BlankStats.sanitizeDiameter(input.diameter)
        val (w, wc) = BlankStats.sanitizeWall(input.wall)
        val (l, lc) = BlankStats.sanitizeLength(input.length)
        return BlankStats.compose(
            diameter = d,
            wall = w,
            length = l,
            diaClamped = dc,
            wallClamped = wc,
            lenClamped = lc,
            note = "极巨：超上限参数截到对应上限"
        )
    }

    /** 极微：任一参数低于下限，提到对应下限；
     *  低于下限多为测量把竹枝/竹膜误录为竹段，提到下限后人工复核是否可用。 */
    private fun tiny(input: BlankInput): BlankSafe {
        val (d, dc) = BlankStats.sanitizeDiameter(input.diameter)
        val (w, wc) = BlankStats.sanitizeWall(input.wall)
        val (l, lc) = BlankStats.sanitizeLength(input.length)
        return BlankStats.compose(
            diameter = d,
            wall = w,
            length = l,
            diaClamped = dc,
            wallClamped = wc,
            lenClamped = lc,
            note = "极微：低于下限参数提到对应下限"
        )
    }

    /** 批量兜底：逐条解析，结果列表恒非空；坏类型也走默认回落，不中断整批。 */
    fun resolveAll(inputs: List<BlankInput>): List<BlankResult> = inputs.map { resolve(it) }

    /** 批次汇总：统计总条数、发生修正条数与三字段各自修正次数。
     *  修正次数依据 compose 时的夹取标记汇总，不重复解析原始值；
     *  空批次返回全零汇总对象。 */
    fun summarize(results: List<BlankResult>): BlankBatchSummary {
        var fallback = 0
        var diaFixes = 0
        var wallFixes = 0
        var lenFixes = 0
        for (result in results) {
            val safe = result.safe
            if (safe.clamped) fallback += 1
            val (dMin, dMax) = BlankStats.boundFor(BlankField.DIAMETER)
            val (wMin, wMax) = BlankStats.boundFor(BlankField.WALL)
            val (lMin, lMax) = BlankStats.boundFor(BlankField.LENGTH)
            if (safe.safeDiameter == dMin || safe.safeDiameter == dMax) diaFixes += 1
            if (safe.safeWall == wMin || safe.safeWall == wMax) wallFixes += 1
            if (safe.safeLength == lMin || safe.safeLength == lMax) lenFixes += 1
        }
        return BlankBatchSummary(
            total = results.size,
            fallbackCount = fallback,
            diameterFixes = diaFixes,
            wallFixes = wallFixes,
            lengthFixes = lenFixes
        )
    }

    /** 描述只读查询：输出安全值与回落说明，供界面与日志同源展示。 */
    fun describe(result: BlankResult): String =
        "${result.kind.label}：${BlankStats.describeSafe(result.safe)}"

    /** 六种兜底类型中文标签只读列表：供类型筛选控件同源取标签。 */
    fun kindLabels(): List<String> = BlankKind.values().map { it.label }

    /** 单字段默认回落值只读查询：供表单缺值提示复用同一组默认口径。 */
    fun defaultFor(field: BlankField): Double = BlankStats.defaultFor(field)

    /** 被修正字段中文标签清单只读查询；无修正返回空列表。 */
    fun clampedFieldNames(result: BlankResult): List<String> =
        BlankStats.clampedFields(result.safe).map { it.label }
}
