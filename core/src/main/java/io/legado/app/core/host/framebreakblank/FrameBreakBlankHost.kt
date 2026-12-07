package io.legado.app.core.host.framebreakblank

/**
 * 六种兜底 Host：识别异常入参并产出确定回落对象。
 * 判定顺序写死，避免同一组输入命中多个类别；任何分支都返回对象，不返回 null。
 */
class FrameBreakBlankHost {

    /**
     * 解析一组形制入参。
     *
     * 判定顺序（先窄后宽，先异常后极值）：
     *  1. 径、高均非有限 → 参数全 NaN
     *  2. 径、高、面数全为零 → 空灯筐
     *  3. 骨架径为零 → 零骨架径
     *  4. 灯高为负 → 负灯高
     *  5. 径或高超上限 → 极巨
     *  6. 径或高在 (0, 下限) 之间 → 极微
     *  7. 其余 → 正常，原值回带
     *
     * 理由：NaN 必须先拦，否则它与零、正负的比较全部失真；
     * 全零先于单零识别，空筐不被拆成“零径 + 零高”两条异常。
     */
    fun resolve(diameter: Double, height: Double, faces: Int): BlankResult {
        val kind = classify(diameter, height, faces)
        if (kind == BlankKind.NORMAL) {
            return BlankResult(
                kind = BlankKind.NORMAL,
                recoveredDiameter = diameter,
                recoveredHeight = height,
                recoveredFaces = faces,
                fallback = false,
                note = "入参合法，原值回带"
            )
        }
        return BlankResult.fallback(kind, noteFor(kind))
    }

    /** 类别识别：纯判定，不做回落，便于单测逐条核对归属。 */
    fun classify(diameter: Double, height: Double, faces: Int): BlankKind {
        if (!diameter.isFinite() && !height.isFinite()) {
            return BlankKind.ALL_NAN
        }
        if (diameter == 0.0 && height == 0.0 && faces == 0) {
            return BlankKind.EMPTY_BASKET
        }
        if (diameter == 0.0) {
            return BlankKind.ZERO_DIAMETER
        }
        if (height < 0.0) {
            return BlankKind.NEGATIVE_HEIGHT
        }
        if (diameter > BLANK_MAX_VALUE || height > BLANK_MAX_VALUE) {
            return BlankKind.OVERSIZE
        }
        if ((diameter in 0.0..BLANK_MIN_VALUE) || (height in 0.0..BLANK_MIN_VALUE)) {
            return BlankKind.UNDERSIZE
        }
        return BlankKind.NORMAL
    }

    /** 批量兜底：保持顺序，每条都产出确定结果。 */
    fun resolveAll(items: List<Triple<Double, Double, Int>>): List<BlankResult> {
        return items.map { resolve(it.first, it.second, it.third) }
    }

    /** 各类别处置说明，集中一处便于改文案口径。 */
    private fun noteFor(kind: BlankKind): String = when (kind) {
        BlankKind.NORMAL -> "入参合法"
        BlankKind.EMPTY_BASKET -> "空灯筐无骨架，回落常规六面小灯筐缺省值"
        BlankKind.ZERO_DIAMETER -> "骨架径为零无法成筐，径回落缺省值"
        BlankKind.NEGATIVE_HEIGHT -> "灯高为负不合形制，高回落缺省值"
        BlankKind.ALL_NAN -> "径高均非有限值，整组回落缺省值"
        BlankKind.OVERSIZE -> "尺寸超标定上限，按缺省形制兜底"
        BlankKind.UNDERSIZE -> "尺寸低于成型下限，按缺省形制兜底"
    }

    /**
     * 回落值是否落在标定区间内：供 Stats 与验收复核，
     * 保证兜底对象不是另一组越界值。
     */
    fun recoveredInRange(result: BlankResult): Boolean {
        return result.recoveredDiameter in BLANK_MIN_VALUE..BLANK_MAX_VALUE &&
            result.recoveredHeight in BLANK_MIN_VALUE..BLANK_MAX_VALUE &&
            result.recoveredFaces in BLANK_FACES_MIN..BLANK_FACES_MAX
    }

    /**
     * 严重度定级：NaN 与空筐为严重异常；零径、负高、极巨、极微为可恢复。
     * 可恢复条目夹紧或取缺省后即可继续参与形制推算。
     */
    fun severityOf(kind: BlankKind): BlankSeverity = when (kind) {
        BlankKind.NORMAL -> BlankSeverity.OK
        BlankKind.ALL_NAN, BlankKind.EMPTY_BASKET -> BlankSeverity.SEVERE
        else -> BlankSeverity.RECOVERABLE
    }

    /**
     * 夹紧式兜底：对极巨/极微把数值压到最近边界，而非整体取缺省。
     * 与缺省兜底并列两种策略：夹紧保留原尺寸倾向，缺省保证成筐比例。
     * 非尺寸类异常仍回落缺省值。
     */
    fun clampRecover(diameter: Double, height: Double, faces: Int): BlankResult {
        val kind = classify(diameter, height, faces)
        if (kind == BlankKind.NORMAL) {
            return BlankResult(kind, diameter, height, faces, false, "入参合法，原值回带")
        }
        val d = if (diameter.isFinite()) {
            diameter.coerceIn(BLANK_MIN_VALUE, BLANK_MAX_VALUE)
        } else {
            BLANK_DEFAULT_DIAMETER
        }
        val h = if (height.isFinite()) {
            height.coerceIn(BLANK_MIN_VALUE, BLANK_MAX_VALUE)
        } else {
            BLANK_DEFAULT_HEIGHT
        }
        val f = faces.coerceIn(BLANK_FACES_MIN, BLANK_FACES_MAX)
        return BlankResult(kind, d, h, f, true, "夹紧到标定区间边界")
    }

    /** 批量审计：每条结果配严重度与区间复核结论，顺序与入参一致。 */
    fun audit(results: List<BlankResult>): List<AuditEntry> {
        return results.map { result ->
            AuditEntry(
                kind = result.kind,
                severity = severityOf(result.kind),
                inRange = recoveredInRange(result),
                note = result.note
            )
        }
    }

    /**
     * 面数夹紧：把越界面数压到标定区间内。
     * 面数为结构量，夹紧后仍需配合径高兜底才成筐。
     */
    fun recoverFaces(faces: Int): Int = faces.coerceIn(BLANK_FACES_MIN, BLANK_FACES_MAX)

    /**
     * 类别可用策略：尺寸类异常可夹紧，NaN/空筐只能缺省回落。
     * 策略选择只影响取值方式，不影响类别判定。
     */
    fun strategyFor(kind: BlankKind): BlankStrategy =
        if (kind in CLAMPABLE_KINDS) BlankStrategy.CLAMP else BlankStrategy.DEFAULTS

    /** 结果一句话描述：类别 + 是否兜底 + 回落值，供日志与界面直出。 */
    fun describe(result: BlankResult): String {
        val fallback = if (result.fallback) "已兜底" else "原值"
        return "${result.kind.label}｜$fallback｜径${result.recoveredDiameter} " +
            "高${result.recoveredHeight} 面${result.recoveredFaces}"
    }

    /**
     * 回落值是否等于缺省三件套：缺省兜底策略的复核标记。
     * 夹紧策略回落边界值，不满足此条件，借此区分两种策略取值。
     */
    fun usesDefaultValues(result: BlankResult): Boolean {
        return result.recoveredDiameter == BLANK_DEFAULT_DIAMETER &&
            result.recoveredHeight == BLANK_DEFAULT_HEIGHT &&
            result.recoveredFaces == BLANK_DEFAULT_FACES
    }
}
