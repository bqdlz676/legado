package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 帧状态契约（纯 JVM 内核，一次派生全层消费）。
 *
 * 出处：切片-27 §4.6.2（371–383 行，字段逐条对齐）、§4.6.4（385 行，派生签名与幂等）、
 * §4.4 跨态约束 1（348 行，重算逐字段相等）、§4.5（351–364 行，边界降级禁空白态）。
 * 口径：[Companion.derive] 为纯函数——任意 t 直算，拨回任意时刻与首达逐字段相等；所有数值钳制在合法区间，
 * 重复调用幂等。边界结果用 [CosmoResult] 四态表达（Ready / Degraded / Empty / Failed），
 * 不用 null 兜底；可空字段仅为规格明示的一期可空项（hou / yueLing / documentaryXiu / todayXiu）。
 * `hourGanzhi` 已按规格 386 行改回非空——可空曾逼出 UI 一层假空态，而 `Chronology.dayGanzhi` 恒两字符。
 *
 * 口径（易被误解的一条）：`jieqi` 取「交节即换」（[Jieqi.jieqiAtExact]），不是最近锚角；
 * `guaQi` / `monthGanzhi` / `yueLing` 与它同批取值，卡面不允许出现「节气已进立春、月建还在丑月」的错位。
 * 最近锚角只用于节气盘拖拽吸附。
 * 适用条件：S1 契约产物交 S2 绘制 / S3 卡片 / S4 装配消费；本对象不碰 UI、资源与 Android 框架。
 */
data class CosmoState(
    val utcMillis: Long,
    val solarLongitudeDeg: Double,
    val declinationDeg: Double,
    val jieqi: Jieqi.Jieqi,
    val hou: Jieqi.Hou?,
    val yearGanzhi: String,
    val monthGanzhi: String,
    val dayGanzhi: String,
    val hourGanzhi: String,
    val reigningElement: Wuxing.Wuxing,
    val yinYangPhase: Float,
    val guaQi: Guaqi.GuaQi,
    val lü: Lüli.Lü,
    val yueLing: Yueling.Yueling?,
    val documentaryXiu: String?,
    val todayXiu: String?,
) {

    /**
     * 边界结果四态（§4.5 禁空白态；§4.4 第 6/7 条空 / 错误降级）。
     * - [Ready] 全字段就绪；
     * - [Degraded] 可派生但有降级项（如公元前年干支回退），附一行原因；
     * - [Empty] 无可用历法输入（不构造成态）；
     * - [Failed] 常量校验 / 派生失败，附原因，不崩、不留半套叠加。
     */
    sealed interface CosmoResult {
        data class Ready(val state: CosmoState) : CosmoResult
        data class Degraded(val state: CosmoState, val reason: String) : CosmoResult
        data object Empty : CosmoResult
        data class Failed(val reason: String) : CosmoResult
    }

    companion object {

        /**
         * 纯函数派生入口（§4.6.4 签名逐字：`fun derive(utcMillis: Long, zoneOffsetHours: Int = 8): CosmoState`）。
         * 幂等：同一 utcMillis 重复派生逐字段相等；数值全部钳制，不抛受控异常之外的错误。
         */
        fun derive(
            utcMillis: Long,
            zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS,
        ): CosmoState {
            val longitude = Jieqi.solarLongitudeDeg(utcMillis)
            val declination = Jieqi.declinationDeg(longitude)
            // 交节即换，不是最近锚角：后者会提前 7.5°（约 7.6 天）改月，年柱已换、月柱未换。
            val jieqi = Jieqi.jieqiAtExact(longitude)
            val hou = Jieqi.houOf(jieqi.name)

            val yearGz = GanzhiCosmo.yearGanzhi(utcMillis, zoneOffsetHours)
            val monthGz = GanzhiCosmo.monthGanzhi(utcMillis, zoneOffsetHours)
            val dayGz = GanzhiCosmo.dayGanzhi(utcMillis, zoneOffsetHours)
            val hourGz = GanzhiCosmo.hourGanzhi(utcMillis, zoneOffsetHours)

            val element = Wuxing.reigningElementAt(longitude)
            val guaQi = Guaqi.guaOf(jieqi.monthBranch)
            // 月建 → 月令行交给 Yueling 的单一映射源，本层不自留 12 支表（旧实现各写一份，改一处必漏另一处）。
            val yueLing = Yueling.monthOfBranch(jieqi.monthBranch)
            // 律以节气表为准（[Jieqi.Jieqi.lüName] 是 T2 明文字段），月令行只作交叉校验
            // （`CosmoProvenanceTest` 已锁「二十四气律名与所属月令律中逐条一致」）。
            // 旧写法 `yueLing?.let { lüOf(it.monthName) } ?: lüByName(jieqi.lüName) ?: 黄钟` 有**两个死分支**：
            // `Lüli.lüOf` 恒返回非空（查不到时自己兜底黄钟），所以后两个 `?:` 永远走不到——
            // 读代码的人会以为「节气律名优先级更高」，实际一天也没执行过。
            val lü = Lüli.lüByName(jieqi.lüName)
                ?: yueLing?.let { Lüli.lüOf(it.monthName) }
                ?: Lüli.LÜ_TABLE.first { it.lüName == "黄钟" }

            val phase = yinYangPhase(declination)

            return CosmoState(
                utcMillis = utcMillis,
                solarLongitudeDeg = longitude,
                declinationDeg = declination,
                jieqi = jieqi,
                hou = hou,
                yearGanzhi = yearGz,
                monthGanzhi = monthGz,
                dayGanzhi = dayGz,
                hourGanzhi = hourGz,
                reigningElement = element,
                yinYangPhase = phase,
                guaQi = guaQi,
                lü = lü,
                yueLing = yueLing,
                documentaryXiu = yueLing?.documentaryXiu,
                todayXiu = yueLing?.todayXiu,
            )
        }

        /**
         * 派生并按四态收口（§4.5 边界迂回）。
         *
         * 为什么只有「公元前年干支取不到」算 Degraded、而「今测宿待核」不算：
         * 今测宿一期按设计就恒空（冲突 4 第 4 条），若把它计入降级，四态里就永远只有 Degraded、
         * Ready 永不出现，降级信号随之失效。降级只留给「本可给出却退一步」的情形；
         * 非法时区 / 常量表异常记 Failed（不崩、不留半套叠加）；极值时刻记 Empty。
         */
        fun deriveResult(
            utcMillis: Long,
            zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS,
        ): CosmoResult {
            if (utcMillis == Long.MIN_VALUE || utcMillis == Long.MAX_VALUE) return CosmoResult.Empty
            // 时区越界在收口层记 Failed（契约要求「非法输入可见」），而 derive 自身对脏值钳到 ±18 不抛。
            // 两处分工不同：derive 保证「画得出东西」，deriveResult 保证「画错了能看见」。
            if (zoneOffsetHours !in -18..18) {
                return CosmoResult.Failed("时区偏移越界：$zoneOffsetHours（允许 -18…+18）")
            }
            val state = try {
                derive(utcMillis, zoneOffsetHours)
            } catch (t: Throwable) {
                return CosmoResult.Failed(t.message ?: "cosmo derive failed")
            }
            // 判据 `yearGanzhi.isEmpty()` 是**可达**的：`GanzhiCosmo.yearGanzhi` 在公元前主动返回空串
            // （`if (calendarYear <= 0) return ""`，T7 第 4 条「历法牌隐藏年干支行」）。
            // 不要把年干支与 `hourGanzhi` 混为一谈：后者才是恒两字符（规格 386 行非空契约，已改回）。
            // 上一轮我曾把两者混同、把这里判成死条件，是错的——见 wins 第八十八节的自查。
            return if (state.yearGanzhi.isEmpty()) {
                CosmoResult.Degraded(state, "公元前纪年年干支回退，历法牌隐藏年干支行")
            } else {
                CosmoResult.Ready(state)
            }
        }

        /**
         * 阴阳相位：冬至赤纬最低 → 0，夏至赤纬最高 → 1（§4.6.2.8）。
         * 以历算倾角 23.44° 归一；结果钳制 [0,1]，幂等。
         *
         * 非有限值为什么回落 0.5 而不是 0：`coerceIn` / `min` / `max` 对 NaN 全部不生效
         * （比较恒 false，原样传 NaN），NaN 相位一旦进 UI 就是「渐变停在一个非法位置」或整层不画。
         * 0.5 是盘心、也是春秋分读数——**无信息时最不误导**的位置。同口径见 `CosmoGeometry` 的 NaN 兜底（第四十六、四十七节）。
         * 由 private 提为 internal 的原因：这是纯函数，必须在测试里直接喂 NaN/∞ 才能证伪，绕 `derive` 喂不进去（λ 已有 0° 兜底）。
         */
        internal fun yinYangPhase(declinationDeg: Double): Float {
            val tilt = CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG
            val raw = ((declinationDeg + tilt) / (2.0 * tilt))
            if (!raw.isFinite()) return 0.5f
            return raw.coerceIn(0.0, 1.0).toFloat()
        }
    }
}
