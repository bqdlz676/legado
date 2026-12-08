package io.legado.app.core.host.skinbreakblank

import kotlin.math.isFinite

/**
 * 兜底宿主：六种破损输入各返回确定对象，钳到安全规格，不返回 null，不抛异常。
 * 判定顺序写死在 classify 中：全 NaN 最先，再按身、面、长、极巨、极微依次收口。
 * 幂等约定：同一规格重复解析，类别与钳制值一致；nowMs 仅留痕，不参与兜底。
 */
class SkinBreakBlankHost {

    private var lastEvent: BlankEvent = BlankEvent.Submitted
    private var stats: SkinBreakBlankStats = SkinBreakBlankStats.Empty

    /** 解析入口：正常规格落 Ready，六类破损落 Degraded，显式空规格落 Empty。 */
    fun resolve(spec: FallbackSpec, nowMs: Long): BlankState {
        if (isAllNaN(spec)) {
            val resolution = FallbackResolution(
                BrokenKind.ALL_NAN,
                FallbackSpec.DEFAULT_WAIST,
                FallbackSpec.DEFAULT_FACE,
                FallbackSpec.DEFAULT_LENGTH,
                FallbackSpec.DEFAULT_FORCE,
                BrokenKind.ALL_NAN.hint,
                recovered = true
            )
            return degrade(resolution)
        }
        if (!allFinite(spec)) {
            val repaired = repairUnknown(spec)
            val resolution = FallbackResolution(
                BrokenKind.UNKNOWN,
                repaired.waistMm, repaired.faceMm, repaired.lengthMm, repaired.forceN,
                BrokenKind.UNKNOWN.hint,
                recovered = true
            )
            return degrade(resolution)
        }
        val kind = classify(spec)
        if (kind == BrokenKind.NONE) {
            val resolution = FallbackResolution(
                kind, spec.waistMm, spec.faceMm, spec.lengthMm, spec.forceN,
                BrokenKind.NONE.hint,
                recovered = true
            )
            stats = stats.copy(handled = stats.handled + 1, lastKind = kind.label)
            lastEvent = BlankEvent.Resolved(kind)
            return BlankState.Ready(spec, resolution)
        }
        val repaired = repairByKind(spec, kind)
        val resolution = FallbackResolution(
            kind, repaired.waistMm, repaired.faceMm, repaired.lengthMm, repaired.forceN,
            kind.hint,
            recovered = true
        )
        return degrade(resolution)
    }

    /** 批量解析：逐条独立收口，顺序与入参一致；单条破损不牵连其余条目。 */
    fun resolveAll(specs: List<FallbackSpec>, nowMs: Long): List<BlankState> =
        specs.map { resolve(it, nowMs) }

    /** 显式空态：无规格可解析时调用，落 Empty 而非 null。 */
    fun resolveEmpty(nowMs: Long): BlankState {
        lastEvent = BlankEvent.Rejected(BlankErrorCode.EMPTY_SENTINEL)
        stats = stats.copy(rejected = stats.rejected + 1)
        return BlankState.Empty
    }

    /** 最近一次事件留痕；初始为 Submitted，不暴露 null。 */
    fun lastEvent(): BlankEvent = lastEvent

    /** 当前统计快照；外部只读。 */
    fun snapshot(): SkinBreakBlankStats = stats

    /** 修复注记一句话：类别加恢复标记，供报告直出，不参与判定。 */
    fun repairReport(resolution: FallbackResolution): String =
        "${resolution.kind.label}：${resolution.note}，恢复=${resolution.recovered}"

    /** 破损类别总数：直取目录口径，宿主不自计数。 */
    fun catalogSize(): Int = FallbackCatalog.size()

    /** 是否属于六类已知破损；正常与未归类判否。 */
    fun isBroken(kind: BrokenKind): Boolean = FallbackCatalog.brokenKinds().contains(kind)

    /** 六类破损中文名一览，直取目录口径。 */
    fun catalogLabels(): List<String> = FallbackCatalog.labels()

    /** 参考安全规格直取模型口径，供兜底预览与测试复用。 */
    fun referenceSpec(): FallbackSpec = FallbackSpec.reference()

    /** 分类顺序：身 → 面 → 长 → 极巨 → 极微；任一命中即返回，不再往后比。 */
    private fun classify(spec: FallbackSpec): BrokenKind = when {
        spec.waistMm <= 0.0 -> BrokenKind.EMPTY_BODY
        spec.faceMm <= 0.0 -> BrokenKind.ZERO_FACE
        spec.lengthMm < 0.0 -> BrokenKind.NEGATIVE_LENGTH
        isOversized(spec) -> BrokenKind.OVERSIZED
        isUndersized(spec) -> BrokenKind.UNDERSIZED
        else -> BrokenKind.NONE
    }

    private fun isOversized(spec: FallbackSpec): Boolean =
        spec.waistMm > FallbackSpec.MAX_MM || spec.faceMm > FallbackSpec.MAX_MM ||
            spec.lengthMm > FallbackSpec.MAX_MM || spec.forceN > FallbackSpec.MAX_FORCE_N

    private fun isUndersized(spec: FallbackSpec): Boolean =
        spec.waistMm < FallbackSpec.MIN_MM || spec.faceMm < FallbackSpec.MIN_MM ||
            spec.lengthMm < FallbackSpec.MIN_MM || spec.forceN < FallbackSpec.MIN_FORCE_N

    /** 按类别分派修复：缺损项换参考值，越界项收到上下限，合法项原样保留。 */
    private fun repairByKind(spec: FallbackSpec, kind: BrokenKind): FallbackSpec = when (kind) {
        BrokenKind.EMPTY_BODY -> repairEmptyBody(spec)
        BrokenKind.ZERO_FACE -> repairZeroFace(spec)
        BrokenKind.NEGATIVE_LENGTH -> repairNegativeLength(spec)
        BrokenKind.OVERSIZED -> repairOversized(spec)
        BrokenKind.UNDERSIZED -> repairUndersized(spec)
        BrokenKind.ALL_NAN, BrokenKind.NONE, BrokenKind.UNKNOWN -> spec
    }

    /** 空鼓身：腰径补参考值，其余三项原样保留。 */
    private fun repairEmptyBody(spec: FallbackSpec): FallbackSpec =
        spec.copy(waistMm = FallbackSpec.DEFAULT_WAIST)

    /** 零鼓面径：面径补参考值，其余三项原样保留。 */
    private fun repairZeroFace(spec: FallbackSpec): FallbackSpec =
        spec.copy(faceMm = FallbackSpec.DEFAULT_FACE)

    /** 负鼓长：鼓长补参考值，其余三项原样保留。 */
    private fun repairNegativeLength(spec: FallbackSpec): FallbackSpec =
        spec.copy(lengthMm = FallbackSpec.DEFAULT_LENGTH)

    /** 极巨：几何量与绷力分别钳到各自上限，不跨档混用。 */
    private fun repairOversized(spec: FallbackSpec): FallbackSpec = FallbackSpec(
        spec.waistMm.coerceAtMost(FallbackSpec.MAX_MM),
        spec.faceMm.coerceAtMost(FallbackSpec.MAX_MM),
        spec.lengthMm.coerceAtMost(FallbackSpec.MAX_MM),
        spec.forceN.coerceAtMost(FallbackSpec.MAX_FORCE_N)
    )

    /** 极微：几何量与绷力分别钳到各自下限，不跨档混用。 */
    private fun repairUndersized(spec: FallbackSpec): FallbackSpec = FallbackSpec(
        spec.waistMm.coerceAtLeast(FallbackSpec.MIN_MM),
        spec.faceMm.coerceAtLeast(FallbackSpec.MIN_MM),
        spec.lengthMm.coerceAtLeast(FallbackSpec.MIN_MM),
        spec.forceN.coerceAtLeast(FallbackSpec.MIN_FORCE_N)
    )

    /** 未知非有限值兜底：逐项换成参考值，保证返回对象全部有限且在区间内。 */
    private fun repairUnknown(spec: FallbackSpec): FallbackSpec = FallbackSpec(
        if (spec.waistMm.isFinite()) spec.waistMm else FallbackSpec.DEFAULT_WAIST,
        if (spec.faceMm.isFinite()) spec.faceMm else FallbackSpec.DEFAULT_FACE,
        if (spec.lengthMm.isFinite()) spec.lengthMm else FallbackSpec.DEFAULT_LENGTH,
        if (spec.forceN.isFinite()) spec.forceN else FallbackSpec.DEFAULT_FORCE
    )

    private fun degrade(resolution: FallbackResolution): BlankState {
        stats = recordKind(stats, resolution.kind)
        stats = stats.copy(
            handled = stats.handled + 1,
            recovered = stats.recovered + 1,
            lastKind = resolution.kind.label
        )
        lastEvent = BlankEvent.Recovered(resolution.kind)
        return BlankState.Degraded(resolution)
    }

    /** 按类别累加对应兜底桶；六类互斥，每条结果只进一桶。 */
    private fun recordKind(current: SkinBreakBlankStats, kind: BrokenKind): SkinBreakBlankStats = when (kind) {
        BrokenKind.EMPTY_BODY -> current.copy(emptyBody = current.emptyBody + 1)
        BrokenKind.ZERO_FACE -> current.copy(zeroFace = current.zeroFace + 1)
        BrokenKind.NEGATIVE_LENGTH -> current.copy(negativeLength = current.negativeLength + 1)
        BrokenKind.ALL_NAN -> current.copy(allNan = current.allNan + 1)
        BrokenKind.OVERSIZED -> current.copy(oversized = current.oversized + 1)
        BrokenKind.UNDERSIZED -> current.copy(undersized = current.undersized + 1)
        BrokenKind.NONE, BrokenKind.UNKNOWN -> current
    }

    private fun isAllNaN(spec: FallbackSpec): Boolean =
        spec.waistMm.isNaN() && spec.faceMm.isNaN() &&
            spec.lengthMm.isNaN() && spec.forceN.isNaN()

    private fun allFinite(spec: FallbackSpec): Boolean =
        spec.waistMm.isFinite() && spec.faceMm.isFinite() &&
            spec.lengthMm.isFinite() && spec.forceN.isFinite()
}
