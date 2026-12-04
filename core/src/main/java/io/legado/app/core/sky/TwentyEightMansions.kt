package io.legado.app.core.sky

import io.legado.app.core.sky.TwentyEightMansionsContract.MansionResult
/**
 * 二十八宿环带定位内核（纯 JVM 纯函数：不读时钟、不联网、不引日期库、不做历法换算）。
 *
 * ## 要解决的问题
 *
 * 给定黄经（度），定位它落在二十八宿环带上的哪一宿，带回：宿名、宿序（稳定序）、宿内度数、
 * 环带起止角度、正北零顺时针方位角、是否压宿界 / 落在空档或重叠带。环带缩放只用于折算
 * 每宿弧长，本件不出绘制指令、不碰画布。
 *
 * ## 职责边界（与既有内核 / 星空层分工）
 *
 * - 本件只做「黄经 → 所属宿 + 宿度 + 环带方位角」一件纯计算；星图绘制、当值宿的日期历法
 *   推算归星空层 / 历法层另单（对齐切片-27 §6.5、冲突 4）。
 * - 不做天球地平坐标换算：不接赤经赤纬、不接恒星时、不接相机姿态；方位角只是环带展示口径。
 * - 既有 `core/globe/MapScaleCompass.kt` 的方位角是地图罗盘朝向（yaw / bearing），与本件
 *   环带点位方位角不同域，互不读写。
 *
 * ## 口径（改口径先改此处注释与常量）
 *
 * - 方位角：环带正北对齐黄经 0°，自正北起顺时针计量——东 90°、南 180°、西 270°。
 *   手算示例：黄经 90° → 方位角 90°（正东）；黄经 180° → 180°（正南）；黄经 270° → 270°（正西）。
 * - 宿界左闭右开 [start, end)：压在宿界上归属下一宿，`onBoundary` 置真。
 * - 黄经 360° 回绕到 0°；负数与超 360° 多圈先归一到 [0, 360)。
 *
 * ## 宿表来源与距度口径
 *
 * 宿序与宿名逐字对齐既有星官表 `app/src/main/assets/astro/asterisms.csv` 行 5–32
 * （角亢氐房心尾箕 / 斗牛女虚危室壁 / 奎娄胃昴毕觜参 / 井鬼柳星张翼轸）。
 * 距度为**等分兜底**：切片-27 冲突 4（`docs/落文-规格切片/切片-27-国学宇宙观层.md:137`）只要求
 * 「由当前太阳黄经对照二十八宿距度推算」并复用既有 CSV，而该 CSV 无距度字段；古法宿距度数值
 * 本层不擅自编造，一期按环带均分 360/28 定性归属，对齐切片:138「今测宿一期可只给二十八宿区间
 * 定性归属，距度插值精度不足时标待核」。日后考订古法距度，只替换 [Contract.TABLE] 的 `spanDeg`。
 */
interface TwentyEightMansionsContract {

    /**
     * 环带覆盖状态。
     * [COVERED] 正常落在某一宿区间；[GAP] 落在表段未覆盖到的空档；[OVERLAP] 角度被两宿区间同时覆盖。
     */
    enum class BandState { COVERED, GAP, OVERLAP }

    /**
     * 封闭结论：解得 / 落出环带空档 / 入参非法 / 宿表为空 / 宿表非法（距度 ≤0）/ 距度合计不等于 360°。
     * 互斥，禁 null 兜底；各分支带回中文理由，不就近猜测、不静默择一。
     */
    sealed interface MansionResult {

        /**
         * 解得：黄经落在某一宿区间（含重叠带内首命中的一宿）。
         *
         * @param name 宿名（逐字，如「角宿」）。
         * @param index 稳定序 0-based，与 [Contract.TABLE] 同位。
         * @param group 七宿组名（东方苍龙 / 北方玄武 / 西方白虎 / 南方朱雀）。
         * @param spanDeg 本宿距度（宿宽，度）。
         * @param degreeInMansion 宿内度数：自本宿起度起算，落在 [0, spanDeg)。
         * @param startDeg 环带起度（含）。
         * @param endDeg 环带止度（不含，左闭右开）。
         * @param azimuthDeg 方位角：正北 0° 顺时针。
         * @param arcLength 本宿在环带上的弧长（按整圈弧长折算；不绘制，仅数值）。
         * @param bandState 覆盖状态；重叠带内首命中一宿时为 [BandState.OVERLAP]。
         * @param onBoundary 是否恰好压在宿界上（起度或止度）。
         */
        data class Resolved(
            val name: String,
            val index: Int,
            val group: String,
            val spanDeg: Double,
            val degreeInMansion: Double,
            val startDeg: Double,
            val endDeg: Double,
            val azimuthDeg: Double,
            val arcLength: Double,
            val bandState: BandState,
            val onBoundary: Boolean,
        ) : MansionResult

        /**
         * 落出环带空档：表段合计不足 360°，黄经落在已覆盖段之后的空档；无可归属宿。
         *
         * @param azimuthDeg 空档点位方位角（正北 0° 顺时针）。
         * @param reason 空档依据一句中文。
         */
        data class OutOfBand(val azimuthDeg: Double, val reason: String) : MansionResult

        /** 入参不可受理：NaN / ±Infinity；本层只收有限角度。 */
        data class InvalidInput(val reason: String) : MansionResult

        /** 宿表为空：无可归属的宿。 */
        data class EmptyTable(val reason: String) : MansionResult

        /** 宿表非法：存在距度 ≤ 0，界段无法成环。 */
        data class InvalidTable(val reason: String) : MansionResult

        /**
         * 距度合计不等于 360°：带回实际合计；调用方核对口径后可显式归一化重算。
         *
         * @param totalDeg 实际距度合计（度）。
         */
        data class MismatchedScale(val totalDeg: Double, val reason: String) : MansionResult
    }

    /** 规则与常量表单一来源；纯函数，阈值 / 系数集中此处，供单测逐例核对。 */
    object Contract {

        /** 整圈角度（度）。 */
        const val FULL_CIRCLE_DEG: Double = 360.0

        /** 二十八宿数目。 */
        const val MANSION_COUNT: Int = 28

        /** 环带整圈弧长默认值（度弧长单位）；调用方传像素周长即折算像素弧长。 */
        const val DEFAULT_BAND_CIRCUMFERENCE: Double = FULL_CIRCLE_DEG

        /** 角度比较容差（度）：压界判定、合计对齐判定共用。 */
        const val EPS_DEG: Double = 1.0e-9

        /**
         * 一宿条目。
         *
         * @param code 星官代码（对齐 asterisms.csv `code` 列）。
         * @param name 宿名（对齐 CSV `name` 列，逐字含「宿」字）。
         * @param group 七宿组名（对齐 CSV `parentGroup` 列）。
         * @param spanDeg 距度（宿宽，度）；内置表为等分兜底值。
         * @param source 出处一行：星官表行号 + 距度口径。
         */
        data class MansionEntry(
            val code: String,
            val name: String,
            val group: String,
            val spanDeg: Double,
            val source: String,
        )

        /** 等分兜底单宿距度：360 / 28。 */
        val EQUAL_SPAN_DEG: Double = FULL_CIRCLE_DEG / MANSION_COUNT

        /** 内置宿表：顺序锚定 asterisms.csv 行 5–32；距度 360/28 等分兜底（见文件头 KDoc）。 */
        val TABLE: List<MansionEntry> = listOf(
            MansionEntry("jiao", "角宿", "东方苍龙七宿", EQUAL_SPAN_DEG, "asterisms.csv:5；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("kang", "亢宿", "东方苍龙七宿", EQUAL_SPAN_DEG, "asterisms.csv:6；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("di", "氐宿", "东方苍龙七宿", EQUAL_SPAN_DEG, "asterisms.csv:7；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("fang", "房宿", "东方苍龙七宿", EQUAL_SPAN_DEG, "asterisms.csv:8；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("xin", "心宿", "东方苍龙七宿", EQUAL_SPAN_DEG, "asterisms.csv:9；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("wei", "尾宿", "东方苍龙七宿", EQUAL_SPAN_DEG, "asterisms.csv:10；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("ji", "箕宿", "东方苍龙七宿", EQUAL_SPAN_DEG, "asterisms.csv:11；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("dou", "斗宿", "北方玄武七宿", EQUAL_SPAN_DEG, "asterisms.csv:12；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("niu", "牛宿", "北方玄武七宿", EQUAL_SPAN_DEG, "asterisms.csv:13；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("nv", "女宿", "北方玄武七宿", EQUAL_SPAN_DEG, "asterisms.csv:14；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("xu", "虚宿", "北方玄武七宿", EQUAL_SPAN_DEG, "asterisms.csv:15；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("wei2", "危宿", "北方玄武七宿", EQUAL_SPAN_DEG, "asterisms.csv:16；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("shi", "室宿", "北方玄武七宿", EQUAL_SPAN_DEG, "asterisms.csv:17；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("bi", "壁宿", "北方玄武七宿", EQUAL_SPAN_DEG, "asterisms.csv:18；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("kui", "奎宿", "西方白虎七宿", EQUAL_SPAN_DEG, "asterisms.csv:19；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("lou", "娄宿", "西方白虎七宿", EQUAL_SPAN_DEG, "asterisms.csv:20；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("wei3", "胃宿", "西方白虎七宿", EQUAL_SPAN_DEG, "asterisms.csv:21；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("mao", "昴宿", "西方白虎七宿", EQUAL_SPAN_DEG, "asterisms.csv:22；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("bi2", "毕宿", "西方白虎七宿", EQUAL_SPAN_DEG, "asterisms.csv:23；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("zi", "觜宿", "西方白虎七宿", EQUAL_SPAN_DEG, "asterisms.csv:24；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("shen", "参宿", "西方白虎七宿", EQUAL_SPAN_DEG, "asterisms.csv:25；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("jing", "井宿", "南方朱雀七宿", EQUAL_SPAN_DEG, "asterisms.csv:26；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("gui", "鬼宿", "南方朱雀七宿", EQUAL_SPAN_DEG, "asterisms.csv:27；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("liu", "柳宿", "南方朱雀七宿", EQUAL_SPAN_DEG, "asterisms.csv:28；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("xing", "星宿", "南方朱雀七宿", EQUAL_SPAN_DEG, "asterisms.csv:29；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("zhang", "张宿", "南方朱雀七宿", EQUAL_SPAN_DEG, "asterisms.csv:30；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("yi", "翼宿", "南方朱雀七宿", EQUAL_SPAN_DEG, "asterisms.csv:31；距度等分兜底（切片-27:137/:138）"),
            MansionEntry("zhen", "轸宿", "南方朱雀七宿", EQUAL_SPAN_DEG, "asterisms.csv:32；距度等分兜底（切片-27:137/:138）"),
        )

        /**
         * 黄经定位入口：黄经 → 封闭结论。纯函数，不读时钟、不抛异常。
         *
         * @param longitudeDeg 黄经（度；允许越界，内部回绕到 [0,360)）。
         * @param bandCircumference 环带整圈弧长（默认度弧长；传像素周长得像素口径），仅用于弧长折算。
         * @param table 宿表；默认 [TABLE]，测试可注入自定义表。
         * @param normalizeScale 距度合计 ≠360° 时是否先按比例归一化到整圈；默认否。
         * @param enforceScale 合计 ≠360° 时是否按硬错误拒入（默认是，落 [MansionResult.MismatchedScale]）；
         *   置否时不拒入，按表段实际几何判空档 / 重叠，供越界宿表的形态测试与兜底场景。
         */
        fun resolve(
            longitudeDeg: Double,
            bandCircumference: Double = DEFAULT_BAND_CIRCUMFERENCE,
            table: List<MansionEntry> = TABLE,
            normalizeScale: Boolean = false,
            enforceScale: Boolean = true,
        ): MansionResult {
            // 闸门①：入参须为有限数值；NaN / ±Infinity 不落任何宿界段。
            if (!longitudeDeg.isFinite()) {
                return MansionResult.InvalidInput(
                    "黄经非有限值（NaN / 无穷），本层只收有限角度：$longitudeDeg",
                )
            }
            // 闸门②：宿表为空，无可归属宿。
            if (table.isEmpty()) {
                return MansionResult.EmptyTable("宿表为空，无可归属的二十八宿")
            }
            // 闸门③：存在距度 ≤0，界段无法成环。
            val badSpan = table.firstOrNull { it.spanDeg <= 0.0 }
            if (badSpan != null) {
                return MansionResult.InvalidTable(
                    "宿「${badSpan.name}」距度 ${badSpan.spanDeg}° ≤ 0，界段无法成环",
                )
            }
            val totalDeg = table.sumOf { it.spanDeg }
            val spans: List<Double> = if (normalizeScale) {
                // 归一化：按各宿距度占比缩放到整圈 360°，保持宿间相对宽窄。
                table.map { it.spanDeg / totalDeg * FULL_CIRCLE_DEG }
            } else {
                table.map { it.spanDeg }
            }
            // 严格口径：合计 ≠360° 先拒入；不静默按比例摊平，口径交调用方显式开启。
            if (enforceScale && !normalizeScale && Math.abs(totalDeg - FULL_CIRCLE_DEG) > EPS_DEG) {
                return MansionResult.MismatchedScale(
                    totalDeg,
                    "距度合计 $totalDeg° ≠ 360°，未启用归一化；核对宿表距度口径后重算",
                )
            }

            val lon = normalizeLongitude(longitudeDeg)
                ?: return MansionResult.InvalidInput("黄经归一失败：$longitudeDeg")

            // 累计各宿起度 / 止度（未绕圈坐标）。
            val segments = mutableListOf<Pair<Double, Double>>()
            var cursor = 0.0
            for (span in spans) {
                segments += cursor to (cursor + span)
                cursor += span
            }
            val effectiveTotal = segments.last().second

            // 空档：表段合计不足整圈，点位落在已覆盖段之后。
            if (effectiveTotal < FULL_CIRCLE_DEG - EPS_DEG && lon >= effectiveTotal - EPS_DEG) {
                return MansionResult.OutOfBand(
                    azimuthDeg = lon,
                    reason = "黄经 $lon° 落在宿表合计 $effectiveTotal° 之后的空档，无可归属宿",
                )
            }

            // 命中统计：绕圈段的尾段（止度 >360°）在环首形成重叠覆盖。
            val hits = segments.indices.filter { i -> covers(segments[i].first, segments[i].second, lon) }
            if (hits.isEmpty()) {
                return MansionResult.OutOfBand(
                    azimuthDeg = lon,
                    reason = "黄经 $lon° 未落在任何宿界段内",
                )
            }

            val idx = hits.first()
            val (startDeg, endDeg) = segments[idx]
            val onBoundary = segments.any { (a, b) ->
                Math.abs(lon - a) <= EPS_DEG || Math.abs(lon - b) <= EPS_DEG
            }
            val bandState = when {
                hits.size >= 2 -> BandState.OVERLAP
                else -> BandState.COVERED
            }
            val arcLength = arcLengthPx(spans[idx], effectiveTotal, bandCircumference)
            // 宿内度夹回 [0, 宿宽]：浮点压界噪声不得落成负度数。
            val degreeInMansion = (lon - startDeg).coerceIn(0.0, spans[idx])
            return MansionResult.Resolved(
                name = table[idx].name,
                index = idx,
                group = table[idx].group,
                spanDeg = spans[idx],
                degreeInMansion = degreeInMansion,
                startDeg = startDeg,
                endDeg = endDeg,
                azimuthDeg = lon,
                arcLength = arcLength,
                bandState = bandState,
                onBoundary = onBoundary,
            )
        }

        /**
         * 批量定位：逐条转发 [resolve]，顺序与入参一一对应；纯函数确定性，不随遍历序漂移。
         */
        fun resolveBatch(
            longitudes: List<Double>,
            bandCircumference: Double = DEFAULT_BAND_CIRCUMFERENCE,
            table: List<MansionEntry> = TABLE,
            normalizeScale: Boolean = false,
            enforceScale: Boolean = true,
        ): List<MansionResult> =
            longitudes.map { resolve(it, bandCircumference, table, normalizeScale, enforceScale) }

        /**
         * 单宿环带弧长：宿宽占整圈比例 × 整圈弧长。整圈弧长 ≤0 时返回 0，不抛异常。
         *
         * @param spanDeg 本宿距度（度）。
         * @param totalDeg 整圈距度合计（度）。
         * @param bandCircumference 环带整圈弧长（度弧长或像素周长）。
         */
        fun arcLengthPx(spanDeg: Double, totalDeg: Double, bandCircumference: Double): Double {
            if (totalDeg <= 0.0 || bandCircumference <= 0.0) return 0.0
            return spanDeg / totalDeg * bandCircumference
        }

        /** 黄经归一到 [0,360)；NaN / 无穷返回 null，交上层落 [MansionResult.InvalidInput]。 */
        fun normalizeLongitude(longitudeDeg: Double): Double? {
            if (!longitudeDeg.isFinite()) return null
            val wrapped = longitudeDeg % FULL_CIRCLE_DEG
            return if (wrapped < 0.0) wrapped + FULL_CIRCLE_DEG else wrapped
        }

        /**
         * 单段是否覆盖点位：未绕圈段左闭右开；止度超出整圈的尾段，绕回环首的部分同样覆盖。
         */
        private fun covers(startDeg: Double, endDeg: Double, lon: Double): Boolean {
            if (lon >= startDeg - EPS_DEG && lon < endDeg - EPS_DEG) return true
            if (endDeg > FULL_CIRCLE_DEG + EPS_DEG && lon < endDeg - FULL_CIRCLE_DEG + EPS_DEG) return true
            return false
        }
    }
}

/**
 * 二十八宿环带定位纯函数门面（归功能侧）：规则收口在 [TwentyEightMansionsContract.Contract]，
 * 本对象只做门面转发。写法口径同 chronicle 既有门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object TwentyEightMansionsAdvisor : TwentyEightMansionsContract {

    /** 黄经定位门面：委托 [TwentyEightMansionsContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        longitudeDeg: Double,
        bandCircumference: Double = TwentyEightMansionsContract.Contract.DEFAULT_BAND_CIRCUMFERENCE,
        table: List<TwentyEightMansionsContract.Contract.MansionEntry> = TwentyEightMansionsContract.Contract.TABLE,
        normalizeScale: Boolean = false,
        enforceScale: Boolean = true,
    ): TwentyEightMansionsContract.MansionResult =
        TwentyEightMansionsContract.Contract.resolve(longitudeDeg, bandCircumference, table, normalizeScale, enforceScale)

    /** 批量定位门面：委托 [TwentyEightMansionsContract.Contract.resolveBatch]。 */
    fun resolveBatch(
        longitudes: List<Double>,
        bandCircumference: Double = TwentyEightMansionsContract.Contract.DEFAULT_BAND_CIRCUMFERENCE,
        table: List<TwentyEightMansionsContract.Contract.MansionEntry> = TwentyEightMansionsContract.Contract.TABLE,
        normalizeScale: Boolean = false,
        enforceScale: Boolean = true,
    ): List<TwentyEightMansionsContract.MansionResult> =
        TwentyEightMansionsContract.Contract.resolveBatch(longitudes, bandCircumference, table, normalizeScale, enforceScale)

    /** 弧长折算门面：委托 [TwentyEightMansionsContract.Contract.arcLengthPx]。 */
    fun arcLengthPx(spanDeg: Double, totalDeg: Double, bandCircumference: Double): Double =
        TwentyEightMansionsContract.Contract.arcLengthPx(spanDeg, totalDeg, bandCircumference)
}
