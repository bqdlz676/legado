package io.legado.app.core.host.sealfaceblank

/**
 * 印面兜底宿主：纯函数式把六种坏输入归入确定类别并修出默认尺度。
 * 为什么不持有可变计算状态：同一输入重复兜底必须得到同一结论，保证幂等可回放。
 * 硬立场：任何分支都返回 BlankFallback 对象，禁止 null、禁止抛异常。
 */
class SealfaceBlankHost {

    /** 最近一次兜底结论；无记录时为 null。 */
    private var lastFallback: BlankFallback? = null

    /** 事件留痕序列：按发生顺序追加。 */
    private val events = mutableListOf<BlankEvent>()

    /**
     * 主入口：分类 → 修复 → 组装确定对象。
     * 分类优先级写死：全 NaN 最先，负字数次之，再到空面、零台高、极巨、极微，最后合规直通。
     * 为什么这样排序：全 NaN 已无从比较尺度，必须先摘出来；负字数与尺度无关，先于几何判断。
     */
    fun repair(input: BlankInput): BlankFallback {
        events.add(BlankEvent.InputSet(input))
        events.add(BlankEvent.RepairRequested)

        val kind = classify(input)
        val fallback = assemble(kind, input)

        lastFallback = fallback
        events.add(BlankEvent.ResultEmitted(fallback))
        return fallback
    }

    /** 读取最近一次结论；空态由调用方按 kind 判断。 */
    fun lastFallback(): BlankFallback? = lastFallback

    /** 读取事件序列的快照副本，避免外部改写内部留痕。 */
    fun eventHistory(): List<BlankEvent> = events.toList()

    /** 便捷判真：合规直通才算未走兜底。 */
    fun isValid(fallback: BlankFallback): Boolean = fallback.valid

    /**
     * 空态迂回：无输入可送时返回默认兜底对象，避免下游拿到空转分支。
     * 适用条件：上游缺料、批次尚未回填；结论类别记全 NaN，与真实坏输入同口径修复。
     */
    fun defaultFallback(): BlankFallback {
        return assemble(BlankKind.ALL_NAN, BlankInput(Double.NaN, Double.NaN, 0))
    }

    /** 兜底类别全集：供界面与统计遍历，避免在调用方另列类别清单。 */
    fun fallbackKinds(): List<BlankKind> = BlankKind.values().toList()

    /** 合规直通类别名：供结论描述与 NONE 分支对账，避免外部裸写枚举字面量。 */
    fun noneKind(): BlankKind = BlankKind.NONE

    /** 判定兜底结论是否修回默认闲章尺度；合规直通若原值恰等于默认值也记真。 */
    fun repairedToDefault(fallback: BlankFallback): Boolean {
        return fallback.repairedSideMm == BLANK_DEFAULT_SIDE_MM &&
            fallback.repairedPlinthMm == BLANK_DEFAULT_PLINTH_MM &&
            fallback.repairedChars == BLANK_DEFAULT_CHARS
    }

    /**
     * 类别判定：NaN 一律先用 isNaN 摘出，再做大小比较。
     * 单值 NaN（仅边长 NaN、台高合规）归入空印面，因为缺的是印面本身而非台高。
     */
    private fun classify(input: BlankInput): BlankKind {
        val sideNan = input.sideMm.isNaN()
        val plinthNan = input.plinthMm.isNaN()

        if (sideNan && plinthNan) {
            return BlankKind.ALL_NAN
        }
        if (input.chars < 0) {
            return BlankKind.NEGATIVE_CHARS
        }
        if (sideNan || input.sideMm <= 0.0) {
            return BlankKind.EMPTY_FACE
        }
        if (plinthNan || input.plinthMm <= 0.0) {
            return BlankKind.ZERO_PLINTH
        }
        if (input.sideMm > BLANK_SIDE_MAX_MM || input.plinthMm > BLANK_PLINTH_MAX_MM) {
            return BlankKind.OVERSIZE
        }
        if (input.sideMm < BLANK_SIDE_MIN_MM || input.plinthMm < BLANK_PLINTH_MIN_MM) {
            return BlankKind.UNDERSIZE
        }
        return BlankKind.NONE
    }

    /**
     * 结论组装：合规直通沿用原值并标 valid；其余类别修回默认尺度。
     * 为什么兜底值统一取默认：坏参数不可信，沿用坏值会让下游把异常再传一轮。
     */
    private fun assemble(kind: BlankKind, input: BlankInput): BlankFallback {
        return when (kind) {
            BlankKind.NONE -> BlankFallback(
                kind = kind,
                reason = "参数合规，原样直通",
                repairedSideMm = input.sideMm,
                repairedPlinthMm = input.plinthMm,
                repairedChars = input.chars,
                valid = true
            )
            BlankKind.EMPTY_FACE -> BlankFallback(
                kind = kind,
                reason = "印面边长缺失或为零，按默认闲章尺度修复",
                repairedSideMm = BLANK_DEFAULT_SIDE_MM,
                repairedPlinthMm = BLANK_DEFAULT_PLINTH_MM,
                repairedChars = BLANK_DEFAULT_CHARS,
                valid = false
            )
            BlankKind.ZERO_PLINTH -> BlankFallback(
                kind = kind,
                reason = "印台高缺失或为零，按默认持钤高度修复",
                repairedSideMm = BLANK_DEFAULT_SIDE_MM,
                repairedPlinthMm = BLANK_DEFAULT_PLINTH_MM,
                repairedChars = BLANK_DEFAULT_CHARS,
                valid = false
            )
            BlankKind.NEGATIVE_CHARS -> BlankFallback(
                kind = kind,
                reason = "字数为负，按默认四字方阵修复",
                repairedSideMm = BLANK_DEFAULT_SIDE_MM,
                repairedPlinthMm = BLANK_DEFAULT_PLINTH_MM,
                repairedChars = BLANK_DEFAULT_CHARS,
                valid = false
            )
            BlankKind.ALL_NAN -> BlankFallback(
                kind = kind,
                reason = "边长与台高均为 NaN，整体按默认尺度修复",
                repairedSideMm = BLANK_DEFAULT_SIDE_MM,
                repairedPlinthMm = BLANK_DEFAULT_PLINTH_MM,
                repairedChars = BLANK_DEFAULT_CHARS,
                valid = false
            )
            BlankKind.OVERSIZE -> BlankFallback(
                kind = kind,
                reason = "参数超出上限，按默认闲章尺度收敛",
                repairedSideMm = BLANK_DEFAULT_SIDE_MM,
                repairedPlinthMm = BLANK_DEFAULT_PLINTH_MM,
                repairedChars = BLANK_DEFAULT_CHARS,
                valid = false
            )
            BlankKind.UNDERSIZE -> BlankFallback(
                kind = kind,
                reason = "参数低于下限，按默认闲章尺度补足",
                repairedSideMm = BLANK_DEFAULT_SIDE_MM,
                repairedPlinthMm = BLANK_DEFAULT_PLINTH_MM,
                repairedChars = BLANK_DEFAULT_CHARS,
                valid = false
            )
        }
    }

    /** 结论人话描述：类别、合规标记与修复尺度，数值沿用结论对象，不另起口径。 */
    fun describe(fallback: BlankFallback): String {
        return "${fallback.kind.label}｜合规${fallback.valid}｜" +
            "修复${trim(fallback.repairedSideMm)}mm×${trim(fallback.repairedPlinthMm)}mm｜" +
            "${fallback.repairedChars}字｜${fallback.reason}"
    }

    /** 小数修剪：保留两位显示，避免描述串挂着一长串浮点尾数。 */
    private fun trim(value: Double): String {
        val scaled = Math.round(value * 100.0) / 100.0
        return scaled.toString()
    }
}
