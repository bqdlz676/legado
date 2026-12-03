package io.legado.app.core.globe

/**
 * 地名沿革与古今对照内核（纯 JVM 纯函数，零平台依赖，不联网、不读外部地名库）。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 W97 手绘投影（[PaintedMapProjection]）：W97 吃手工描下的图上地标拟合「示意图坐标
 *   → 真实经纬」的二维仿射变换；本件只做「古地名 + 所处年代 → 今名与经纬」的沿革消歧，
 *   不读图上坐标、不拟合投影、不碰残差与朝向。本件产出的经纬是沿革考订口径落点，交
 *   W97 / 瓦片层 / 高度场各自消费，投影校准仍归 W97。
 * - 对 W75 年表（`core/.../chronicle/ChronicleTable.kt`）：W75 管事件按公元年 / 年号 /
 *   干支编排成表、纪年换算与缺年份区间估计；本件只在调用方给定公元年代后做地名消歧，
 *   不做年号换算、不判在位帝王、不排年表行。年号 → 公元年换算交 W75，本件入口只认公元
 *   正整数年。
 * - 地图联动（标注上画布、沿革时间轴动画、古今对照底图叠合）与全量沿革扩表另单交接；
 *   本内核只出不可变结论快照与纯函数，不持有画布、不读地名库文件、不联网拉取。
 *
 * ## 口径与边界
 *
 * 登记条目由调用方以只读快照 [PlaceEntry] 列表传入；内置 [SAMPLE_ENTRIES] 仅覆盖夹具与
 * 演示所需少量样本，依据为通行沿革常识，逐条在 [PlaceEntry.note] 标明口径；真实全量沿革表
 * （含并立政权、侨置郡县、地名复用）另单扩表。边界一律落 sealed 分支，禁 `null` 兜底、
 * 禁静默择一、禁空白态：空名 / 年代 ≤ 0 / 年代越界 / 重复登记 / 坐标越界 / 非有限 / 区间
 * 倒置均有显式不足分支；同年多朝同名并存走 [PlaceNameResult.Ambiguous] 并列；治所迁移走
 * [PlaceNameResult.Migrated] 给新旧两坐标与迁徙年。全程无随机数、无外部状态、不读时钟。
 */
object PlaceNameHistory {

    /** 公元正数年下限：年代 ≤ 0（含公元前与 0）入口一律拒绝，年号换算交 W75。 */
    const val MIN_YEAR: Int = 1

    /** 纬度合法区间下限（度）；与 W97 投影口径对齐：lat ∈ [-90, 90]。 */
    private const val LAT_MIN: Double = -90.0

    /** 纬度合法区间上限（度）。 */
    private const val LAT_MAX: Double = 90.0

    /** 经度合法区间下限（度，不含）；与 W97 口径对齐：lng ∈ (-180, 180]。 */
    private const val LNG_MIN_EXCLUSIVE: Double = -180.0

    /** 经度合法区间上限（度，含）。 */
    private const val LNG_MAX: Double = 180.0

    /**
     * 内置样本沿革条目。依据：通行中国地名沿革常识（建业 / 建康 / 金陵 → 南京，长安 →
     * 西安，明初北平府与民国北平 → 北京，东汉会稽郡治山阴 → 绍兴）；坐标取今城区概位，
     * 精度不足以支撑图上量算，全量考订与精确坐标另单扩表。
     */
    val SAMPLE_ENTRIES: List<PlaceEntry> = listOf(
        PlaceEntry("建邺", "三国·吴", 229, 280, "南京", 32.0603, 118.7969, "吴黄龙元年定都建邺，即今南京城区；样本条目，非全量考订。"),
        PlaceEntry("建康", "南朝", 420, 589, "南京", 32.0603, 118.7969, "东晋南朝都城建康，即今南京城区；样本条目，非全量考订。"),
        PlaceEntry("金陵", "唐", 618, 907, "南京", 32.0603, 118.7969, "唐时金陵称呼沿用至今南京一带；样本条目，非全量考订。"),
        PlaceEntry("长安", "汉至唐", 206, 907, "西安", 34.3416, 108.9398, "汉唐长安城，即今西安城区；样本条目，非全量考订。"),
        PlaceEntry("北平", "明洪武至建文", 1368, 1402, "北京", 39.9042, 116.4074, "洪武元年改大都为北平府，即今北京；样本条目，非全量考订。"),
        PlaceEntry("北平", "民国", 1928, 1949, "北京", 39.9042, 116.4074, "民国时期北京复称北平，1949 年后定名北京；样本条目，非全量考订。"),
        PlaceEntry("会稽", "东汉", 25, 220, "绍兴", 30.0303, 120.5802, "东汉会稽郡徙治山阴，即今绍兴城区；样本条目，非全量考订。"),
    )

    /**
     * 内置样本治所迁移记录。依据：秦会稽郡治吴县（今苏州），东汉徙治山阴（今绍兴）；
     * 样本仅演示「地名不变、治所变动」结构，迁徙年与新旧坐标为演示口径，全量郡治迁徙另单。
     */
    val SAMPLE_MIGRATIONS: List<SeatMigration> = listOf(
        SeatMigration(
            ancientName = "会稽",
            from = PlaceCoord(lat = 31.2989, lng = 120.5853),
            to = PlaceCoord(lat = 30.0303, lng = 120.5802),
            moveYear = 25,
            note = "东汉会稽郡自吴县徙治山阴；样本条目，迁徙年为演示口径。",
        ),
    )

    /**
     * 沿革消歧入口：古地名 + 所处公元年 → 四态结论之一。
     * @param ancientName 古地名（trim 后参与匹配；空白走 NAME_BLANK）
     * @param year 所处公元正整数年；≤ 0 走 YEAR_NON_POSITIVE，年号换算交 W75
     * @param entries 沿革登记条目快照；默认 [SAMPLE_ENTRIES]，测试与上层可注入定制表
     */
    fun resolve(
        ancientName: String,
        year: Int,
        entries: List<PlaceEntry> = SAMPLE_ENTRIES,
    ): PlaceNameResult {
        // 闸门①：地名空白。无名字无法回源定位，显式拒绝而不是匹配空串名下全部条目。
        if (ancientName.isBlank()) {
            return PlaceNameResult.InsufficientData(PlaceInsufficientReason.NAME_BLANK, "地名为空，无法做沿革消歧")
        }
        // 闸门②：年代非法。本入口只认公元正整数年；公元前 / 0 年不在登记区间口径内。
        if (year < MIN_YEAR) {
            return PlaceNameResult.InsufficientData(
                PlaceInsufficientReason.YEAR_NON_POSITIVE,
                "年代 $year 非法（须为公元正整数年，年号换算交年表层）",
            )
        }
        // 闸门③：登记表为空。无条目不算「沿革平稳」，显式落数据不足，不出空白对照。
        if (entries.isEmpty()) {
            return PlaceNameResult.InsufficientData(PlaceInsufficientReason.EMPTY_REGISTRY, "沿革登记表为空，无可对照的古今条目")
        }
        // 闸门④：逐条合法性。区间倒置 / 坐标越界 / 非有限先于匹配判，避免脏表进候选。
        validateEntries(entries)?.let { return it }

        val key = ancientName.trim()
        val sameName = entries.filter { it.ancientName == key }
        // 闸门⑤：地名未登记。区别于「有同名条目但年代不在区间内」，原因分列。
        if (sameName.isEmpty()) {
            return PlaceNameResult.InsufficientData(PlaceInsufficientReason.NAME_UNKNOWN, "古地名「$key」未登记于内置沿革表")
        }

        val matched = sameName.filter { year in it.startYear..it.endYear }
        // 闸门⑥：年代越出登记区间。同名条目存在但该年不在任何一条适用区间内。
        if (matched.isEmpty()) {
            return PlaceNameResult.InsufficientData(
                PlaceInsufficientReason.YEAR_OUT_OF_RANGE,
                "年代 $year 越出「$key」全部登记区间：" +
                    sameName.joinToString("、") { "${it.era} ${it.startYear}-${it.endYear}" },
            )
        }

        // 闸门⑦：同名同年重复登记。关键字段完全重合属登记硬伤，并列留痕标
        // DUPLICATE_REGISTRATION，交扩表流程去重，不静默合并。
        val duplicate = matched.groupBy { entryKey(it) }.any { group -> group.value.size > 1 }
        if (duplicate) {
            return PlaceNameResult.Ambiguous(
                candidates = matched.sortedWith(CANDIDATE_ORDER).map(::toCandidate),
                reason = AmbiguityReason.DUPLICATE_REGISTRATION,
            )
        }

        return when (matched.size) {
            1 -> {
                val entry = matched.first()
                PlaceNameResult.Resolved(
                    ancientName = entry.ancientName,
                    modernName = entry.modernName,
                    coord = PlaceCoord(entry.lat, entry.lng),
                    era = entry.era,
                    note = entry.note,
                )
            }
            else -> PlaceNameResult.Ambiguous(
                candidates = matched.sortedWith(CANDIDATE_ORDER).map(::toCandidate),
                reason = AmbiguityReason.CONTEMPORARY_SAME_NAME,
            )
        }
    }

    /**
     * 今名反查古称入口：给定今地名回查全部对应古称（各标适用年代区间）。反查不依赖
     * 年代：今名在沿革史上可能对应多个古称（如南京 ↔ 建邺 / 建康 / 金陵），全部并列返回；
     * 唯一命中也走 [PlaceReverseResult.Aliases] 承载，便于上层展开古称列表。
     */
    fun reverse(
        modernName: String,
        entries: List<PlaceEntry> = SAMPLE_ENTRIES,
    ): PlaceReverseResult {
        if (modernName.isBlank()) {
            return PlaceReverseResult.InsufficientData(PlaceInsufficientReason.MODERN_NAME_BLANK, "今地名为空，无法反查古称")
        }
        if (entries.isEmpty()) {
            return PlaceReverseResult.InsufficientData(PlaceInsufficientReason.EMPTY_REGISTRY, "沿革登记表为空，无可反查的古今条目")
        }
        validateEntries(entries)?.let {
            return PlaceReverseResult.InsufficientData(it.reason, it.detail)
        }

        val key = modernName.trim()
        val matches = entries.filter { it.modernName == key }
        if (matches.isEmpty()) {
            return PlaceReverseResult.InsufficientData(PlaceInsufficientReason.MODERN_NAME_UNKNOWN, "今地名「$key」未登记于内置沿革表")
        }

        val aliases = matches.sortedWith(compareBy({ it.startYear }, { it.era }, { it.ancientName }))
            .map {
                AliasMatch(it.ancientName, it.era, it.startYear, it.endYear, it.modernName, it.note)
            }
        return PlaceReverseResult.Aliases(matches = aliases)
    }

    /**
     * 治所迁移记录入口：古地名 → 新旧两坐标与迁徙年份；无记录落 MIGRATION_UNKNOWN。
     * 同一政权下地名不变而治所变动时，沿革不能只给一个落点：迁出坐标、迁入坐标与迁徙
     * 年份成对留痕；迁徙年前后各落哪一侧由 [seatAt] 按年裁决。
     */
    fun migrationOf(
        ancientName: String,
        migrations: List<SeatMigration> = SAMPLE_MIGRATIONS,
    ): PlaceNameResult {
        if (ancientName.isBlank()) {
            return PlaceNameResult.InsufficientData(PlaceInsufficientReason.NAME_BLANK, "地名为空，无法查治所迁移记录")
        }
        if (migrations.isEmpty()) {
            return PlaceNameResult.InsufficientData(PlaceInsufficientReason.EMPTY_REGISTRY, "治所迁移登记表为空")
        }
        val key = ancientName.trim()
        val record = migrations.firstOrNull { it.ancientName == key }
            ?: return PlaceNameResult.InsufficientData(
                PlaceInsufficientReason.MIGRATION_UNKNOWN, "古地名「$key」无登记的治所迁移记录",
            )

        if (!record.from.isValid() || !record.to.isValid()) {
            return PlaceNameResult.InsufficientData(PlaceInsufficientReason.COORD_OUT_OF_RANGE, "迁移记录「$key」坐标越界或非有限")
        }
        if (record.moveYear < MIN_YEAR) {
            return PlaceNameResult.InsufficientData(
                PlaceInsufficientReason.YEAR_NON_POSITIVE, "迁移年份 ${record.moveYear} 非法（须为公元正整数年）",
            )
        }

        return PlaceNameResult.Migrated(
            ancientName = record.ancientName,
            from = record.from,
            to = record.to,
            moveYear = record.moveYear,
            note = record.note,
        )
    }

    /**
     * 按年裁决治所落点：先按 [resolve] 消歧，再叠加迁移记录——年代 ≥ 迁徙年落迁入坐标
     * [SeatMigration.to]，年代 < 迁徙年落迁出坐标 [SeatMigration.from]；无迁移记录沿用
     * 沿革条目坐标。迁徙年当年计入迁入侧（含端点）。
     */
    fun seatAt(
        ancientName: String,
        year: Int,
        entries: List<PlaceEntry> = SAMPLE_ENTRIES,
        migrations: List<SeatMigration> = SAMPLE_MIGRATIONS,
    ): PlaceNameResult {
        val base = resolve(ancientName, year, entries)
        val record = migrations.firstOrNull { it.ancientName.trim() == ancientName.trim() }
            ?: return base

        return when (base) {
            is PlaceNameResult.Resolved -> {
                val coord = if (year >= record.moveYear) record.to else record.from
                base.copy(
                    coord = coord,
                    note = base.note + "；治所" +
                        if (year >= record.moveYear) "迁入" else "迁出" +
                        "口径（迁移年 ${record.moveYear}）",
                )
            }
            // 迁移记录只改落点坐标，不翻案消歧结论：拒绝 / 歧义 / 数据不足原样带回。
            else -> base
        }
    }

    /** 登记条目 → 并列候选快照；坐标在映射点一次性包成 [PlaceCoord]，候选侧不持裸 double。 */
    private fun toCandidate(entry: PlaceEntry): PlaceCandidate = PlaceCandidate(
        ancientName = entry.ancientName,
        era = entry.era,
        startYear = entry.startYear,
        endYear = entry.endYear,
        modernName = entry.modernName,
        coord = PlaceCoord(entry.lat, entry.lng),
        note = entry.note,
    )

    /** 候选确定性排序：先起年、再朝代标注、再今名；顺序固定，同输入两次调用逐位一致。 */
    private val CANDIDATE_ORDER: Comparator<PlaceEntry> =
        compareBy({ it.startYear }, { it.era }, { it.modernName })

    /** 重复登记判据键：同名同朝代同区间同今名同坐标视为一条记录被重复登记。 */
    private fun entryKey(entry: PlaceEntry): String = listOf(
        entry.ancientName, entry.era, entry.startYear.toString(), entry.endYear.toString(),
        entry.modernName, entry.lat.toString(), entry.lng.toString(),
    ).joinToString("|")

    /** 逐条合法性闸：返回首个硬伤分支；null = 全部条目可进入匹配。 */
    private fun validateEntries(entries: List<PlaceEntry>): PlaceNameResult.InsufficientData? {
        for (entry in entries) {
            if (entry.ancientName.isBlank() || entry.modernName.isBlank()) {
                return PlaceNameResult.InsufficientData(PlaceInsufficientReason.NAME_BLANK, "存在古地名或今地名为空的登记条目")
            }
            if (entry.startYear > entry.endYear) {
                return PlaceNameResult.InsufficientData(
                    PlaceInsufficientReason.RANGE_INVALID,
                    "条目「${entry.ancientName}」年代区间倒置：${entry.startYear} > ${entry.endYear}",
                )
            }
            if (entry.startYear < MIN_YEAR || entry.endYear < MIN_YEAR) {
                return PlaceNameResult.InsufficientData(
                    PlaceInsufficientReason.YEAR_NON_POSITIVE, "条目「${entry.ancientName}」年代含非正整数年",
                )
            }
            val coord = PlaceCoord(entry.lat, entry.lng)
            if (!coord.isFinite()) {
                return PlaceNameResult.InsufficientData(PlaceInsufficientReason.NONFINITE_COORD, "条目「${entry.ancientName}」坐标非有限（NaN / 无穷）")
            }
            if (!coord.isValid()) {
                return PlaceNameResult.InsufficientData(
                    PlaceInsufficientReason.COORD_OUT_OF_RANGE,
                    "条目「${entry.ancientName}」坐标越界：lat=${entry.lat}, lng=${entry.lng}",
                )
            }
        }
        return null
    }

    /** 坐标合法性：有限且落在 W97 同口径区间内；越界由入口显式分支拒绝，不静默夹取。 */
    private fun PlaceCoord.isValid(): Boolean =
        lat in LAT_MIN..LAT_MAX && lng > LNG_MIN_EXCLUSIVE && lng <= LNG_MAX

    /** 坐标有限性：NaN / 无穷先于越界判（非有限比较恒假，会把越界分支盖掉）。 */
    private fun PlaceCoord.isFinite(): Boolean = lat.isFinite() && lng.isFinite()
}

/**
 * 单条沿革登记条目（不可变快照）：古地名在某朝代区间内指某今地与坐标。
 * @param ancientName 古地名（消歧主键；trim 后参与匹配）
 * @param era 朝代 / 时期可读标注；并列候选时各自回源用
 * @param startYear 适用区间下限（含，公元正整数年）
 * @param endYear 适用区间上限（含）；不得小于 [startYear]
 * @param modernName 对应今地名
 * @param lat 今地纬度（度），合法 [-90, 90]
 * @param lng 今地经度（度），合法 (-180, 180]
 * @param note 沿革依据一句中文；样本条目在此标明口径，全量考订另单
 */
data class PlaceEntry(
    val ancientName: String,
    val era: String,
    val startYear: Int,
    val endYear: Int,
    val modernName: String,
    val lat: Double,
    val lng: Double,
    val note: String,
)

/**
 * 治所迁移记录（不可变快照）：地名不变、治所变动，新旧两坐标与迁徙年份成对留痕。
 * @param from 迁徙前治所坐标；@param to 迁徙后治所坐标
 * @param moveYear 迁徙公元年（含端点：该年起落 [to] 侧）；@param note 迁移依据一句中文
 */
data class SeatMigration(
    val ancientName: String,
    val from: PlaceCoord,
    val to: PlaceCoord,
    val moveYear: Int,
    val note: String,
)

/** 经纬单点（不可变）；与 W97 [GeoLatLng] 同口径二维经纬，本件不产球面向量、不做投影。 */
data class PlaceCoord(val lat: Double, val lng: Double)

/**
 * 并列候选单条（不可变）：消歧未落唯一时，一条候选带齐古名 / 朝代 / 区间 / 今名 / 坐标。
 */
data class PlaceCandidate(
    val ancientName: String,
    val era: String,
    val startYear: Int,
    val endYear: Int,
    val modernName: String,
    val coord: PlaceCoord,
    val note: String,
)

/** 今名反查单条古称匹配（不可变）；区间并列保留，不替调用方择定年代。 */
data class AliasMatch(
    val ancientName: String,
    val era: String,
    val startYear: Int,
    val endYear: Int,
    val modernName: String,
    val note: String,
)

/** 并列歧义原因枚举；reason 说明候选为何并列，文案集中一处供测试与上层回源。 */
enum class AmbiguityReason {
    /** 同一年代有多个朝代同名并存（同名异地或同名异称），并列待上层按上下文择定。 */
    CONTEMPORARY_SAME_NAME,

    /** 同名同年被重复登记：关键字段重合的多条记录并列，交扩表流程去重，不静默合并。 */
    DUPLICATE_REGISTRATION,
}

/** 拒入 / 数据不足原因枚举；覆盖空名、非法年、越界、未登记、坐标硬伤等显式分支。 */
enum class PlaceInsufficientReason {
    /** 古地名 / 今地名空白。 */
    NAME_BLANK,

    /** 年代 ≤ 0（含公元前与 0）；本入口只认公元正整数年，年号换算交年表层。 */
    YEAR_NON_POSITIVE,

    /** 同名条目存在，但给定年代不在任何一条登记适用区间内。 */
    YEAR_OUT_OF_RANGE,

    /** 古地名未登记于沿革表。 */
    NAME_UNKNOWN,

    /** 今地名未登记于沿革表（反查无古称）。 */
    MODERN_NAME_UNKNOWN,

    /** 今地名为空（反查入口）。 */
    MODERN_NAME_BLANK,

    /** 登记表为空：无条目可对照，区别于「有数据但消歧不成」。 */
    EMPTY_REGISTRY,

    /** 年代区间倒置：startYear > endYear。 */
    RANGE_INVALID,

    /** 坐标非有限（NaN / 无穷）。 */
    NONFINITE_COORD,

    /** 经纬越界：lat ∉ [-90,90] 或 lng ∉ (-180,180]。 */
    COORD_OUT_OF_RANGE,

    /** 该古地名无登记的治所迁移记录。 */
    MIGRATION_UNKNOWN,
}

/**
 * 沿革对照统一结论（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface PlaceNameResult {

    /**
     * 唯一命中：给定古名与年代落在唯一登记条目上，给今名与坐标。
     * @param era 命中条目朝代标注；@param note 依据一句中文
     */
    data class Resolved(
        val ancientName: String,
        val modernName: String,
        val coord: PlaceCoord,
        val era: String,
        val note: String,
    ) : PlaceNameResult

    /**
     * 并列候选：同名在给定年代有多个并存条目（或重复登记）；候选按固定序排列，各标
     * 适用年代与今名，上层按上下文择定，本层不静默取首条。
     */
    data class Ambiguous(
        val candidates: List<PlaceCandidate>,
        val reason: AmbiguityReason,
    ) : PlaceNameResult

    /**
     * 治所迁移：地名不变而治所变动，[from] / [to] 为新旧两坐标，[moveYear] 为迁徙年
     * （含端点：该年起落 [to]）；迁徙年前后落点由 [PlaceNameHistory.seatAt] 裁决。
     */
    data class Migrated(
        val ancientName: String,
        val from: PlaceCoord,
        val to: PlaceCoord,
        val moveYear: Int,
        val note: String,
    ) : PlaceNameResult

    /** 拒绝 / 数据不足：输入或登记表硬伤；[reason] 带回分支枚举，[detail] 带回中文理由。 */
    data class InsufficientData(
        val reason: PlaceInsufficientReason,
        val detail: String,
    ) : PlaceNameResult
}

/** 今名反查结论（sealed 两态）：命中给古称并列清单，未命中 / 硬伤给不足分支。 */
sealed interface PlaceReverseResult {

    /** 反查命中：[matches] 为全部对应古称，按起年、朝代、古名确定性排序。 */
    data class Aliases(val matches: List<AliasMatch>) : PlaceReverseResult

    /** 反查未命中或登记表硬伤；[reason] 带回分支枚举，[detail] 带回中文理由。 */
    data class InsufficientData(
        val reason: PlaceInsufficientReason,
        val detail: String,
    ) : PlaceReverseResult
}
