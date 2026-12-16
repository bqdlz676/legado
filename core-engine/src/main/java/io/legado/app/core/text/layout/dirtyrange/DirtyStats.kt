package io.legado.app.core.text.layout.dirtyrange

/**
 * 一趟增量重排影响面计算的计数回放：编辑数、各口径留痕次数、平均受影响页数、
 * 最大区间跨度、作废键数。记账与实现分离，对外只暴露只读快照，回执不得就地改计数。
 *
 * 〔记账口径〕区间构造、受影响页定位、合并、作废四个动作散在本包四件，集中由本件收口，
 * 避免各模块自报口径漂移。纯 JVM，不持平台句柄。
 *
 * 〔跨度口径〕区间跨度 = 受影响页数；平均跨度 = 总跨度 / 非空区间数，空表时平均与
 * 最大跨度均为 0。
 */
class DirtyStats {

    private var _edits = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _reversed = 0
    private var _inPlace = 0
    private var _spillNext = 0
    private var _allPages = 0
    private var _noPages = 0
    private var _assumed = 0
    private var _merged = 0
    private var _nearMerge = 0
    private var _contained = 0
    private var _noKeys = 0
    private var _mostlyInvalid = 0
    private var _totalSpan = 0
    private var _rangeCount = 0
    private var _maxSpan = 0
    private var _invalidatedKeys = 0

    /** 记录一条输入编辑。 */
    fun recordEdit() {
        _edits += 1
    }

    /** 记录一次脏区间 / 坏锚点。 */
    fun recordInvalid() {
        _invalid += 1
    }

    /** 记录一次负偏移钳到 0。 */
    fun recordClamped() {
        _clamped += 1
    }

    /** 记录一次起止颠倒换位。 */
    fun recordReversed() {
        _reversed += 1
    }

    /** 记录一次纯格式改（deltaChars 0）。 */
    fun recordInPlace() {
        _inPlace += 1
    }

    /** 记录一次终点后一页纳入区间。 */
    fun recordSpillNext() {
        _spillNext += 1
    }

    /** 记录一次跨度越表、整本重排兜底。 */
    fun recordAllPages() {
        _allPages += 1
    }

    /** 记录一次分页表为空。 */
    fun recordNoPages() {
        _noPages += 1
    }

    /** 记录一次页容量不可信回落。 */
    fun recordAssumed() {
        _assumed += 1
    }

    /** 记录一段被相邻 / 重叠段并入。 */
    fun recordMerged() {
        _merged += 1
    }

    /** 记录一段被就近（间隔 ≤2 页）并入。 */
    fun recordNearMerge() {
        _nearMerge += 1
    }

    /** 记录一段被完全包含丢弃。 */
    fun recordContained() {
        _contained += 1
    }

    /** 记录一次受影响页无任何缓存键。 */
    fun recordNoKeys() {
        _noKeys += 1
    }

    /** 记录一次作废键超总量一半。 */
    fun recordMostlyInvalid() {
        _mostlyInvalid += 1
    }

    /** 回灌一条非空区间的跨度（受影响页数）；累计总跨度并抬升最大记录。 */
    fun recordRangeSpan(span: Int) {
        if (span <= 0) return
        _totalSpan += span
        _rangeCount += 1
        if (span > _maxSpan) _maxSpan = span
    }

    /** 回灌本次作废缓存键数（去重后）。 */
    fun recordInvalidatedKeys(count: Int) {
        _invalidatedKeys = count
    }

    /** 取当前计数快照；返回值与内部计数脱钩，后续累加不回改快照。 */
    fun snapshot(): DirtyStatsSnapshot = DirtyStatsSnapshot(
        edits = _edits,
        invalid = _invalid,
        clamped = _clamped,
        reversed = _reversed,
        inPlace = _inPlace,
        spillNext = _spillNext,
        allPages = _allPages,
        noPages = _noPages,
        assumed = _assumed,
        merged = _merged,
        nearMerge = _nearMerge,
        contained = _contained,
        noKeys = _noKeys,
        mostlyInvalid = _mostlyInvalid,
        avgPages = if (_rangeCount > 0) _totalSpan.toDouble() / _rangeCount else 0.0,
        maxSpan = _maxSpan,
        invalidatedKeys = _invalidatedKeys,
    )

    companion object {

        /** 空快照：未记账前的归零基线，供边界分支与测试对账。 */
        val EMPTY: DirtyStatsSnapshot = DirtyStatsSnapshot(
            edits = 0,
            invalid = 0,
            clamped = 0,
            reversed = 0,
            inPlace = 0,
            spillNext = 0,
            allPages = 0,
            noPages = 0,
            assumed = 0,
            merged = 0,
            nearMerge = 0,
            contained = 0,
            noKeys = 0,
            mostlyInvalid = 0,
            avgPages = 0.0,
            maxSpan = 0,
            invalidatedKeys = 0,
        )
    }
}

/** 计数快照：口径与 [DirtyStats] 内部逐项对齐；快照后再记账不回改本对象。 */
data class DirtyStatsSnapshot(
    val edits: Int,
    val invalid: Int,
    val clamped: Int,
    val reversed: Int,
    val inPlace: Int,
    val spillNext: Int,
    val allPages: Int,
    val noPages: Int,
    val assumed: Int,
    val merged: Int,
    val nearMerge: Int,
    val contained: Int,
    val noKeys: Int,
    val mostlyInvalid: Int,
    val avgPages: Double,
    val maxSpan: Int,
    val invalidatedKeys: Int,
)
