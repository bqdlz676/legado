package io.legado.app.core.host.bracketarmblank

/**
 * 兜底宿主：六种异常输入各返回确定兜底对象，外加正常直通态。
 * 设计取向：方法体内不抛异常、不返回 null；任何入参（含 NaN、±Inf、负数、极值）
 * 都被回填或钳制到合法区间。判定顺序自上而下，先拦非有限（NaN / ±Inf）再拦符号最后拦区间。
 */
class BracketArmBlankHost {

    /**
     * 兜底主入口：六类异常与直通各出确定对象，统一收口在此分派，接线侧只拿结果不就地判区间；
     * @param bays 开间数
     * @param eaveHeight 檐高（米），可为 NaN、负数或极值
     * @param columnDiameter 柱径（米），可为 NaN、零或极值
     * @return 确定的 BlankFallback，永不为 null
     */
    fun resolve(
        bays: Int,
        eaveHeight: Double,
        columnDiameter: Double
    ): BlankFallback {
        // 非有限（NaN / ±Inf）统一记为缺失：±Inf 与任何区间比较都恒假，只判 NaN 会把 Inf 当成有限保留进结果。
        val heightNan = !eaveHeight.isFinite()
        val diameterNan = !columnDiameter.isFinite()

        // 案例一：参数全非有限。两项皆 NaN/±Inf 时整体回填缺省值；
        // 非有限比较恒假，必须先用 !isFinite() 拦截，不能走区间钳制。
        if (heightNan && diameterNan) {
            return BlankFallback(
                case = BlankCase.ALL_NAN,
                action = RecoveryAction.FILL_DEFAULT,
                bays = BlankDefaults.DEFAULT_BAYS,
                eaveHeight = BlankDefaults.DEFAULT_HEIGHT,
                columnDiameter = BlankDefaults.DEFAULT_DIAMETER,
                recovered = true,
                message = "檐高与柱径全为 NaN，回填缺省值"
            )
        }

        // 案例二：空牌坊。间数非正视为空；其余有限项保留，单项 NaN 就地回填。
        if (bays <= 0) {
            val safeHeight = if (heightNan) BlankDefaults.DEFAULT_HEIGHT else eaveHeight
            val safeDiameter = if (diameterNan) BlankDefaults.DEFAULT_DIAMETER else columnDiameter
            return BlankFallback(
                case = BlankCase.EMPTY_ARCH,
                action = RecoveryAction.FILL_DEFAULT,
                bays = BlankDefaults.DEFAULT_BAYS,
                eaveHeight = safeHeight,
                columnDiameter = safeDiameter,
                recovered = true,
                message = "开间数为 $bays，按空牌坊回填间数"
            )
        }

        // 案例三：零柱径。柱径为零会让长细比除零，必须在除法前回填缺省柱径。
        if (!diameterNan && columnDiameter == 0.0) {
            val safeHeight = if (heightNan) BlankDefaults.DEFAULT_HEIGHT else eaveHeight
            return BlankFallback(
                case = BlankCase.ZERO_DIAMETER,
                action = RecoveryAction.FILL_DEFAULT,
                bays = bays,
                eaveHeight = safeHeight,
                columnDiameter = BlankDefaults.DEFAULT_DIAMETER,
                recovered = true,
                message = "柱径为零，回填缺省柱径"
            )
        }

        // 案例四：负檐高。负高度不构成形制，回填缺省檐高；柱径有限则保留。
        if (!heightNan && eaveHeight < 0.0) {
            val safeDiameter = if (diameterNan) BlankDefaults.DEFAULT_DIAMETER else columnDiameter
            return BlankFallback(
                case = BlankCase.NEGATIVE_HEIGHT,
                action = RecoveryAction.FILL_DEFAULT,
                bays = bays,
                eaveHeight = BlankDefaults.DEFAULT_HEIGHT,
                columnDiameter = safeDiameter,
                recovered = true,
                message = "檐高为负，回填缺省檐高"
            )
        }

        // 单项 NaN 兜底：走到这里说明仅一项为 NaN，按缺失回填，归入极微案例说明。
        if (heightNan || diameterNan) {
            val safeHeight = if (heightNan) BlankDefaults.DEFAULT_HEIGHT else eaveHeight
            val safeDiameter = if (diameterNan) BlankDefaults.DEFAULT_DIAMETER else columnDiameter
            return BlankFallback(
                case = BlankCase.UNDERSIZE,
                action = RecoveryAction.FILL_DEFAULT,
                bays = bays,
                eaveHeight = safeHeight,
                columnDiameter = safeDiameter,
                recovered = true,
                message = "单项参数为 NaN，按缺失回填缺省值"
            )
        }

        // 案例五：极巨。任一项超上限，整体钳制到合法区间；间数同步收回到 1..9。
        if (bays > BlankDefaults.MAX_BAYS ||
            eaveHeight > BlankDefaults.MAX_HEIGHT ||
            columnDiameter > BlankDefaults.MAX_DIAMETER
        ) {
            val safeBays = bays.coerceIn(BlankDefaults.MIN_BAYS, BlankDefaults.MAX_BAYS)
            val safeHeight = eaveHeight.coerceIn(BlankDefaults.MIN_HEIGHT, BlankDefaults.MAX_HEIGHT)
            val safeDiameter = columnDiameter.coerceIn(BlankDefaults.MIN_DIAMETER, BlankDefaults.MAX_DIAMETER)
            return BlankFallback(
                case = BlankCase.OVERSIZE,
                action = RecoveryAction.CLAMP_UPPER,
                bays = safeBays,
                eaveHeight = safeHeight,
                columnDiameter = safeDiameter,
                recovered = true,
                message = "参数超上限，钳制到合法区间"
            )
        }

        // 案例六：极微。任一项低于下限，钳制到下限；间数已在合法区间不再改动。
        if (eaveHeight < BlankDefaults.MIN_HEIGHT ||
            columnDiameter < BlankDefaults.MIN_DIAMETER
        ) {
            val safeHeight = eaveHeight.coerceIn(BlankDefaults.MIN_HEIGHT, BlankDefaults.MAX_HEIGHT)
            val safeDiameter = columnDiameter.coerceIn(BlankDefaults.MIN_DIAMETER, BlankDefaults.MAX_DIAMETER)
            return BlankFallback(
                case = BlankCase.UNDERSIZE,
                action = RecoveryAction.CLAMP_LOWER,
                bays = bays,
                eaveHeight = safeHeight,
                columnDiameter = safeDiameter,
                recovered = true,
                message = "参数低于下限，钳制到合法区间"
            )
        }

        // 直通态：三项均在合法区间，原样返回，recovered 置 false。
        return BlankFallback(
            case = BlankCase.NORMAL,
            action = RecoveryAction.NONE,
            bays = bays,
            eaveHeight = eaveHeight,
            columnDiameter = columnDiameter,
            recovered = false,
            message = "参数在合法区间，直通"
        )
    }

    /**
     * 批量兜底：逐条送入输入列表，返回与入参等长的兜底结果；
     * 单条异常不影响其余条目，列表内每项都是确定对象。
     */
    fun resolveAll(inputs: List<BlankInput>): List<BlankFallback> {
        return inputs.map { input ->
            resolve(input.bays, input.eaveHeight, input.columnDiameter)
        }
    }

    /**
     * 边界检查快照：只判三项是否落在合法区间，不做回填或钳制。
     * 供上层在兜底前先看原始落点；NaN 不计入越界，由 resolve 的前置分支处理。
     */
    fun checkBoundary(
        bays: Int,
        eaveHeight: Double,
        columnDiameter: Double
    ): BoundaryCheck {
        val baysOut = bays < BlankDefaults.MIN_BAYS || bays > BlankDefaults.MAX_BAYS
        // NaN 不计越界；±Inf 计越界；有限值按上下限判定。
        val heightOut = when {
            eaveHeight.isNaN() -> false
            eaveHeight.isInfinite() -> true
            else -> eaveHeight < BlankDefaults.MIN_HEIGHT || eaveHeight > BlankDefaults.MAX_HEIGHT
        }
        val diameterOut = when {
            columnDiameter.isNaN() -> false
            columnDiameter.isInfinite() -> true
            else -> columnDiameter < BlankDefaults.MIN_DIAMETER || columnDiameter > BlankDefaults.MAX_DIAMETER
        }
        return BoundaryCheck(
            baysOutOfRange = baysOut,
            heightOutOfRange = heightOut,
            diameterOutOfRange = diameterOut,
            anyOutOfRange = baysOut || heightOut || diameterOut
        )
    }
}
