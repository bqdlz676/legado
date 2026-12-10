package io.legado.app.core.host.mortarwearblank

/**
 * 六种兜底宿主：任何畸形入参都被纠正成一个确定结果，不上抛、不留 null。
 *
 * 判定优先级（先命中先归）：
 * 1. 三段全 NaN → ALL_NAN，整组回落默认值；
 * 2. 三段全零 → EMPTY_BODY，空碓身按默认形制占位；
 * 3. 轮半径为零 → ZERO_RADIUS，半径补默认值；
 * 4. 碓头重为负 → NEG_HEAD，重量抬到下限；
 * 5. 任一段超上限 → HUGE，各段压到上限；
 * 6. 任一段低于下限（正数）→ TINY，各段抬到下限；
 * 7. 其余 → NORMAL，原值返回。
 *
 * 为什么这样排：NaN 不参与大小比较，必须最先识别；空身与零半径都表现为零，
 * 用“三段同零”先圈出空身，剩下的单零再归零半径；负值不是越界高低，单独归 NEG_HEAD。
 */
class MortarWearBlankHost {

    /** 主入口：三段入参，返回 Resolved 确定结果；入参缺失走无参入口落 Empty。 */
    fun resolve(radius: Double, lever: Double, weight: Double): MortarWearBlankState {
        val kind = classify(radius, lever, weight)
        val sanitized = sanitize(radius, lever, weight, kind)
        val result = MortarWearBlankResult(
            radius = sanitized.first,
            lever = sanitized.second,
            weight = sanitized.third,
            kind = kind,
            note = kind.label
        )
        return MortarWearBlankState.Resolved(result)
    }

    /** 无参入口：调用方尚未给任何值时落 Empty，保持状态非 null。 */
    fun resolve(): MortarWearBlankState = MortarWearBlankState.Empty

    /** 类别判定：按上面的优先级逐级短路。 */
    private fun classify(radius: Double, lever: Double, weight: Double): BlankKind {
        if (radius.isNaN() && lever.isNaN() && weight.isNaN()) {
            return BlankKind.ALL_NAN
        }
        if (radius == 0.0 && lever == 0.0 && weight == 0.0) {
            return BlankKind.EMPTY_BODY
        }
        if (radius == 0.0) {
            return BlankKind.ZERO_RADIUS
        }
        if (weight < 0.0) {
            return BlankKind.NEG_HEAD
        }
        if (isHuge(radius, lever, weight)) {
            return BlankKind.HUGE
        }
        if (isTiny(radius, lever, weight)) {
            return BlankKind.TINY
        }
        return BlankKind.NORMAL
    }

    /** 极巨判定：任一段超过对应上限；无穷大按极巨处理，交给上限夹紧。 */
    private fun isHuge(radius: Double, lever: Double, weight: Double): Boolean {
        return radius > MORTAR_WEAR_RADIUS_MAX ||
            lever > MORTAR_WEAR_LEVER_MAX ||
            weight > MORTAR_WEAR_WEIGHT_MAX
    }

    /** 极微判定：任一段低于对应下限；负半径/负杆长也在此被夹紧，负重量已由 NEG_HEAD 接走。 */
    private fun isTiny(radius: Double, lever: Double, weight: Double): Boolean {
        return radius < MORTAR_WEAR_RADIUS_MIN ||
            lever < MORTAR_WEAR_LEVER_MIN ||
            weight < MORTAR_WEAR_WEIGHT_MIN
    }

    /**
     * 纠正值：按类别把三段落到确定区间。
     * 返回三元组，顺序为半径、杆长、重量；默认值只在该段失去意义时顶替。
     */
    private fun sanitize(
        radius: Double,
        lever: Double,
        weight: Double,
        kind: BlankKind
    ): Triple<Double, Double, Double> {
        return when (kind) {
            BlankKind.ALL_NAN -> Triple(
                MORTAR_WEAR_DEFAULT_RADIUS,
                MORTAR_WEAR_DEFAULT_LEVER,
                MORTAR_WEAR_DEFAULT_WEIGHT
            )
            BlankKind.EMPTY_BODY -> Triple(
                MORTAR_WEAR_DEFAULT_RADIUS,
                MORTAR_WEAR_DEFAULT_LEVER,
                MORTAR_WEAR_DEFAULT_WEIGHT
            )
            BlankKind.ZERO_RADIUS -> Triple(
                MORTAR_WEAR_DEFAULT_RADIUS,
                finiteOr(lever, MORTAR_WEAR_DEFAULT_LEVER, MORTAR_WEAR_LEVER_MIN, MORTAR_WEAR_LEVER_MAX),
                finiteOr(weight, MORTAR_WEAR_DEFAULT_WEIGHT, MORTAR_WEAR_WEIGHT_MIN, MORTAR_WEAR_WEIGHT_MAX)
            )
            BlankKind.NEG_HEAD -> Triple(
                clampRadius(radius),
                clampLever(lever),
                MORTAR_WEAR_WEIGHT_MIN
            )
            BlankKind.HUGE -> Triple(clampRadius(radius), clampLever(lever), clampWeight(weight))
            BlankKind.TINY -> Triple(clampRadius(radius), clampLever(lever), clampWeight(weight))
            BlankKind.NORMAL -> Triple(radius, lever, weight)
        }
    }

    /** 有限值走夹紧，非有限值回落默认段，避免 NaN 渗进下游几何。 */
    private fun finiteOr(value: Double, default: Double, min: Double, max: Double): Double {
        if (!value.isFinite()) return default
        return value.coerceIn(min, max)
    }

    private fun clampRadius(value: Double): Double =
        if (value.isFinite()) value.coerceIn(MORTAR_WEAR_RADIUS_MIN, MORTAR_WEAR_RADIUS_MAX)
        else MORTAR_WEAR_DEFAULT_RADIUS

    private fun clampLever(value: Double): Double =
        if (value.isFinite()) value.coerceIn(MORTAR_WEAR_LEVER_MIN, MORTAR_WEAR_LEVER_MAX)
        else MORTAR_WEAR_DEFAULT_LEVER

    private fun clampWeight(value: Double): Double =
        if (value.isFinite()) value.coerceIn(MORTAR_WEAR_WEIGHT_MIN, MORTAR_WEAR_WEIGHT_MAX)
        else MORTAR_WEAR_DEFAULT_WEIGHT

    /** 默认兜底结果：三段落默认形制，类别 EMPTY_BODY，供上层占位直取。 */
    fun defaultResult(): MortarWearBlankResult = MortarWearBlankResult(
        radius = MORTAR_WEAR_DEFAULT_RADIUS,
        lever = MORTAR_WEAR_DEFAULT_LEVER,
        weight = MORTAR_WEAR_DEFAULT_WEIGHT,
        kind = BlankKind.EMPTY_BODY,
        note = BlankKind.EMPTY_BODY.label
    )

    /**
     * 审计对照：逐段比较原值与纠正值，不一致就记一条。
     * 适用条件：原值由调用方按本次 resolve 的入参回传；NaN 与纠正值不等也会被记下。
     */
    fun audit(
        originalRadius: Double,
        originalLever: Double,
        originalWeight: Double,
        result: MortarWearBlankResult
    ): List<BlankAuditEntry> {
        val entries = mutableListOf<BlankAuditEntry>()
        if (originalRadius != result.radius) {
            entries.add(BlankAuditEntry("轮半径", originalRadius, result.radius, result.kind.label))
        }
        if (originalLever != result.lever) {
            entries.add(BlankAuditEntry("碓杆长", originalLever, result.lever, result.kind.label))
        }
        if (originalWeight != result.weight) {
            entries.add(BlankAuditEntry("碓头重", originalWeight, result.weight, result.kind.label))
        }
        return entries
    }

    /** 结果注记短句：类别 + 纠正后三段值，供注记层直出。 */
    fun describe(result: MortarWearBlankResult): String {
        return "${result.kind.label}：半径 ${result.radius}，杆长 ${result.lever}，头重 ${result.weight}"
    }

    /** 状态转快照：Resolved 落类别与三段值，Empty 落 Empty 快照。 */
    fun toStats(state: MortarWearBlankState): MortarWearBlankStats {
        return when (state) {
            is MortarWearBlankState.Resolved -> MortarWearBlankStats(
                kindLabel = state.result.kind.label,
                radius = state.result.radius,
                lever = state.result.lever,
                weight = state.result.weight,
                isFallback = state.result.kind.isFallback
            )
            MortarWearBlankState.Empty -> MortarWearBlankStats.Empty
        }
    }

    /** 全部兜底类别：含 NORMAL 与六种兜底，供上层枚举展示。 */
    fun allKinds(): List<BlankKind> = BlankKind.values().toList()

    /** 默认三段：直读默认形制托管，不另造一份。 */
    fun defaults(): Triple<Double, Double, Double> = BlankDefaults.triple()

    /** 结果是否等于默认形制：空身与全 NaN 纠正后都会落回默认值。 */
    fun isDefault(result: MortarWearBlankResult): Boolean {
        val d = BlankDefaults.triple()
        return result.radius == d.first && result.lever == d.second && result.weight == d.third
    }

    /** 审计条目数：被纠正的段数，0 表示原值本就合格。 */
    fun auditCount(entries: List<BlankAuditEntry>): Int = entries.size

    /** 类别注记：取类别标签，供注记层直出。 */
    fun describeKind(kind: BlankKind): String = kind.label

    /** 是否兜底态：与类别上的 isFallback 同口径，封装成方法便于上层调用。 */
    fun isFallback(result: MortarWearBlankResult): Boolean = result.kind.isFallback

    /** 六种兜底类别清单：不含 NORMAL，供上层列举畸形入口。 */
    fun fallbackKinds(): List<BlankKind> = allKinds().filter { it.isFallback }

    /**
     * 通用标量纠正：有限值夹到 [min, max]，非有限值回落默认值。
     * 适用条件：min ≤ max；三段字段各自的区间由调用方传入。
     */
    fun sanitizeScalar(value: Double, min: Double, max: Double, default: Double): Double {
        if (!value.isFinite()) return default
        return value.coerceIn(min, max)
    }

    /** 取结果命中类别，封装字段直读。 */
    fun kindOf(result: MortarWearBlankResult): BlankKind = result.kind

    /** 纠正后轮半径直取。 */
    fun resultRadius(result: MortarWearBlankResult): Double = result.radius

    /** 纠正后碓杆长直取。 */
    fun resultLever(result: MortarWearBlankResult): Double = result.lever

    /** 纠正后碓头重直取。 */
    fun resultWeight(result: MortarWearBlankResult): Double = result.weight

    /** 默认轮半径：直读默认形制托管。 */
    fun defaultRadius(): Double = BlankDefaults.radius()

    /** 默认碓杆长：直读默认形制托管。 */
    fun defaultLever(): Double = BlankDefaults.lever()

    /** 默认碓头重：直读默认形制托管。 */
    fun defaultWeight(): Double = BlankDefaults.weight()

    /** 审计条目连写：每条一行“字段：原值 → 新值”，空条目回空串。 */
    fun describeAudit(entries: List<BlankAuditEntry>): String {
        if (entries.isEmpty()) return ""
        return entries.joinToString("；") { "${it.field}: ${it.before} → ${it.after}" }
    }

    /** 状态是否兜底：Resolved 且类别为兜底态，Empty 不算兜底。 */
    fun stateIsFallback(state: MortarWearBlankState): Boolean {
        return when (state) {
            is MortarWearBlankState.Resolved -> state.result.kind.isFallback
            MortarWearBlankState.Empty -> false
        }
    }

    /** 结果注记直取：即结果自带的说明短句。 */
    fun noteOf(result: MortarWearBlankResult): String = result.note

    /** 兜底类别数量：固定六种，供注记层统计畸形入口种类。 */
    fun fallbackKindCount(): Int = fallbackKinds().size

    /** 纠正后三段是否都在默认区间内：逐段比对上下限，非有限值视为不在。 */
    fun withinBounds(result: MortarWearBlankResult): Boolean {
        val radiusOk = result.radius.isFinite() &&
            result.radius in MORTAR_WEAR_RADIUS_MIN..MORTAR_WEAR_RADIUS_MAX
        val leverOk = result.lever.isFinite() &&
            result.lever in MORTAR_WEAR_LEVER_MIN..MORTAR_WEAR_LEVER_MAX
        val weightOk = result.weight.isFinite() &&
            result.weight in MORTAR_WEAR_WEIGHT_MIN..MORTAR_WEAR_WEIGHT_MAX
        return radiusOk && leverOk && weightOk
    }

    /** 兜底类别标签清单：供注记层列举六种畸形入口。 */
    fun fallbackLabels(): List<String> = fallbackKinds().map { it.label }

    /** 默认结果是否兜底：默认结果类别为 EMPTY_BODY，属兜底态。 */
    fun defaultIsFallback(): Boolean = defaultResult().kind.isFallback

    /** 按区间纠正单段半径：复用通用标量纠正，默认值取默认半径。 */
    fun sanitizeRadius(value: Double): Double =
        sanitizeScalar(value, MORTAR_WEAR_RADIUS_MIN, MORTAR_WEAR_RADIUS_MAX, defaultRadius())

    /** 按区间纠正单段杆长：默认值取默认杆长。 */
    fun sanitizeLever(value: Double): Double =
        sanitizeScalar(value, MORTAR_WEAR_LEVER_MIN, MORTAR_WEAR_LEVER_MAX, defaultLever())

    /** 按区间纠正单段重量：默认值取默认重量。 */
    fun sanitizeWeight(value: Double): Double =
        sanitizeScalar(value, MORTAR_WEAR_WEIGHT_MIN, MORTAR_WEAR_WEIGHT_MAX, defaultWeight())

    /** 结果三段成组返回：顺序半径、杆长、重量，供批量比对。 */
    fun resultTriple(result: MortarWearBlankResult): Triple<Double, Double, Double> =
        Triple(result.radius, result.lever, result.weight)

    /** 类别标签直取：兜底类别与合格类别同口径出标签。 */
    fun labelOf(kind: BlankKind): String = kind.label

    /** 兜底类别数量直读：固定六种畸形入口。 */
    fun fallbackSize(): Int = fallbackKinds().size

    /** 结果三段是否全等默认值：直读结果上的判定属性。 */
    fun resultIsDefault(result: MortarWearBlankResult): Boolean = result.isDefaultValues

    /** 合格结果类别：未走兜底的入参归 NORMAL。 */
    fun normalKind(): BlankKind = BlankKind.NORMAL

    /** 全部类别标签：含合格与六种兜底，供注记层枚举。 */
    fun allKindLabels(): List<String> = allKinds().map { it.label }
}
