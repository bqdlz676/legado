package io.legado.app.core.theme

import io.legado.app.core.theme.ThemeTierScheduleContract.BookKind
import io.legado.app.core.theme.ThemeTierScheduleContract.FollowMode
/**
 * 主题档位调度契约（功能侧冻结项，纯 JVM 策略层，只「定档位 + 定烛光 / 暗角开关」，不做绘制）。
 *
 * 本件只做「档位调度」：由四套主题档位与三类外部信号（系统暗色开关、省电模式、当前时段）
 * 决定实际生效档位，并按档位硬规则给出烛光 / 暗角开关，产出 sealed 结论。明暗反转、对比度
 * 自修正归同包 [ThemeTokenDerive] / [InkPaletteContract] / [ContrastAudit]，本件不重复其职责。
 * core 零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import（纯度闸机械判红）。
 *
 * 〔硬规则口径〕纸白 / 护眼：烛光 ON、暗角 ON；暗色 / 纯黑：烛光 OFF、暗角 OFF。该开关由档位
 * 自身决定，任何外部信号都不得把「暗色也开烛光」反转出来。
 *
 * 〔信号口径〕三类信号只影响「跟随时段自动切档」这一层，不改变档位自身的烛光 / 暗角硬规则：
 * 系统暗色开启且用户选跟随系统 → 切暗色；省电模式开启 → 允许由暗色降到纯黑并显式标注；
 * 时段夜间 22:00–06:00 且用户选跟随时间 → 切暗色，其余时段回纸白。
 *
 * 〔边界口径〕未知档位名 / 空串回落纸白并标注；显式选档与跟随信号冲突时显式优先并标注被覆盖信号；
 * 时段入参非法落独立 sealed 态，不猜、不截断、不抛异常；书类仅作入参透传，古籍 / 现代文都可切四档。
 * 纯函数、确定性：同输入两次结论逐项相等；不读系统时钟、不持有平台类型。
 */
interface ThemeTierScheduleContract {

    /** 四套主题档位：纸白 / 护眼为亮纸本，暗色 / 纯黑为夜读本；core 只认枚举，不收自由字符串。 */
    enum class ThemeTier {
        /** 纸白：宣纸暖底，烛光 + 暗角 ON，默认回落档。 */
        PAPER_WHITE,

        /** 护眼：低饱和暖绿纸，烛光 + 暗角 ON。 */
        EYE_CARE,

        /** 暗色：深灰底夜读，烛光 + 暗角 OFF。 */
        DARK,

        /** 纯黑：OLED 纯黑底，烛光 + 暗角 OFF，省电降档落点。 */
        PURE_BLACK,
    }

    /** 用户选档模式：显式选档 / 跟随系统 / 跟随时间；决定信号是否参与自动切档。 */
    enum class FollowMode {
        /** 显式选档：用户点名档位，跟随信号再冲突也以显式为准。 */
        EXPLICIT,

        /** 跟随系统：按系统暗色开关切亮色 / 暗色。 */
        FOLLOW_SYSTEM,

        /** 跟随时间：按入参小时判夜间 / 白昼切暗色 / 纸白。 */
        FOLLOW_TIME,
    }

    /** 书类：古籍 / 现代文；本件只透传，不按书类限制可选档位。 */
    enum class BookKind {
        /** 古籍：竖排 / 繁体底本，仍可在四档间切换。 */
        ANCIENT,

        /** 现代文：横排底本，仍可在四档间切换。 */
        MODERN,
    }

    /** 参与调度的外部信号名；显式选档覆盖跟随信号时，逐条记录被覆盖的是哪一路。 */
    enum class SignalSource {
        /** 系统暗色开关：跟随系统时指向暗色。 */
        SYSTEM_DARK,

        /** 省电模式：允许由暗色降到纯黑。 */
        POWER_SAVE,

        /** 时段夜间：跟随时间时指向暗色。 */
        TIME_NIGHT,
    }

    /** 调度结论上的可读标记；每条标记都对应一条可回源规则，供上层展示与审计。 */
    enum class ScheduleFlag {
        /** 未知档位名 / 空串：回落纸白，未崩溃也未猜近邻档位。 */
        UNKNOWN_TIER_FALLBACK,

        /** 显式选档覆盖了跟随信号；被覆盖信号名见 [ScheduleConclusion.overwrittenSignals]。 */
        FOLLOW_SIGNAL_OVERRIDDEN,

        /** 省电降档：由暗色降到纯黑。 */
        POWER_SAVE_DOWNGRADE,

        /** 跟随系统且系统暗色开启，本档由系统信号切到暗色。 */
        SYSTEM_DARK_SLOT,

        /** 跟随系统且系统亮色，本档回纸白。 */
        SYSTEM_LIGHT_SLOT,

        /** 跟随时间且处于夜间窗，本档由时段信号切到暗色。 */
        TIME_NIGHT_SLOT,

        /** 跟随时间且处于白昼窗，本档回纸白。 */
        TIME_DAY_SLOT,
    }

    /**
     * 一份生效结论（不可变纯数据；烛光 / 暗角布尔由档位硬规则推出，信号不得改写）。
     *
     * @param tier 实际生效档位
     * @param candleOn 烛光是否开：纸白 / 护眼 ON，暗色 / 纯黑 OFF
     * @param vignetteOn 暗角是否开：纸白 / 护眼 ON，暗色 / 纯黑 OFF
     * @param bookKind 书类透传值，本件不据其改档
     * @param flags 命中的调度标记列表，空列表表示无附加标记
     * @param overwrittenSignals 被显式选档覆盖的信号名列表；无覆盖为空
     * @param note 可读说明（回落 / 覆盖 / 降档缘由），供上层展示，不参与判定
     */
    data class ScheduleConclusion(
        val tier: ThemeTier,
        val candleOn: Boolean,
        val vignetteOn: Boolean,
        val bookKind: BookKind,
        val flags: List<ScheduleFlag>,
        val overwrittenSignals: List<SignalSource>,
        val note: String,
    )

    /** 调度封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface ThemeTierOutcome {

        /** 正常生效：档位 / 烛光 / 暗角与标记齐备。 */
        data class Resolved(val conclusion: ScheduleConclusion) : ThemeTierOutcome

        /** 未知档位回落：档位名识别失败或为空串，回落纸白，烛光 / 暗角按纸白硬规则 ON。 */
        data class UnknownTierFallback(val conclusion: ScheduleConclusion) : ThemeTierOutcome

        /** 时段非法：小时越界（<0 / >23）或缺省；不猜白天 / 黑夜，交上层修正入参。 */
        data class InvalidHour(val reason: String, val bookKind: BookKind) : ThemeTierOutcome
    }

    /** 调度规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 夜间窗起点（含）：22:00 起进入夜读。 */
        const val NIGHT_START_HOUR: Int = 22

        /** 夜间窗结束点（不含）：06:00 起退出夜读。 */
        const val NIGHT_END_HOUR: Int = 6

        /** 合法小时闭区间下界。 */
        const val HOUR_MIN: Int = 0

        /** 合法小时闭区间上界。 */
        const val HOUR_MAX: Int = 23

        /**
         * 档位调度入口：校验时段 → 解析档位名 → 按跟随模式选基础档 → 省电降档 → 套烛光 / 暗角硬规则。
         *
         * @param requestedTierName 用户点名的档位名：接受枚举名与中文别名；空串 / 未知落回落态
         * @param followMode 选档模式：显式 / 跟随系统 / 跟随时间
         * @param systemDarkOn 系统暗色开关信号（跟随系统时生效）
         * @param powerSaveOn 省电模式信号（允许暗色降纯黑）
         * @param hour 当前时段小时（入参，不读系统时钟）；null / <0 / >23 落 [ThemeTierOutcome.InvalidHour]
         * @param bookKind 书类，仅透传不限制
         */
        fun schedule(
            requestedTierName: String,
            followMode: FollowMode,
            systemDarkOn: Boolean,
            powerSaveOn: Boolean,
            hour: Int?,
            bookKind: BookKind,
        ): ThemeTierOutcome {
            // ① 时段非法先于一切判档：越界或缺值不猜昼夜，直接落独立态。
            if (hour == null || hour < HOUR_MIN || hour > HOUR_MAX) {
                return ThemeTierOutcome.InvalidHour(
                    "时段非法：hour=$hour；合法区间 [$HOUR_MIN, $HOUR_MAX]，不就近夹取、不猜昼夜",
                    bookKind,
                )
            }

            // ② 档位名解析失败 / 空串：回落纸白并标注，跟随信号不再改写回落档。
            val requested = parseTier(requestedTierName)
            if (requested == null) {
                val fallback = buildConclusion(
                    tier = ThemeTier.PAPER_WHITE,
                    bookKind = bookKind,
                    flags = listOf(ScheduleFlag.UNKNOWN_TIER_FALLBACK),
                    overwrittenSignals = emptyList(),
                    note = "档位名 `$requestedTierName` 未知或为空串，回落纸白；不猜近邻档位",
                )
                return ThemeTierOutcome.UnknownTierFallback(fallback)
            }

            val night = isNight(hour)

            // ③ 显式选档：基础档即用户点名；逐路比对信号，冲突者记入被覆盖列表。
            if (followMode == FollowMode.EXPLICIT) {
                val overwritten = ArrayList<SignalSource>(3)
                if (systemDarkOn) overwritten += SignalSource.SYSTEM_DARK
                if (powerSaveOn) overwritten += SignalSource.POWER_SAVE
                if (night) overwritten += SignalSource.TIME_NIGHT
                val flags = ArrayList<ScheduleFlag>(2)
                if (overwritten.isNotEmpty()) flags += ScheduleFlag.FOLLOW_SIGNAL_OVERRIDDEN
                val conclusion = buildConclusion(
                    tier = requested,
                    bookKind = bookKind,
                    flags = flags,
                    overwrittenSignals = overwritten,
                    note = "显式选档 $requested；${
                        if (overwritten.isEmpty()) "无跟随信号冲突"
                        else "覆盖信号 ${overwritten.joinToString { it.name }}"
                    }",
                )
                return ThemeTierOutcome.Resolved(conclusion)
            }

            // ④ 跟随模式先出基础档：跟随系统看暗色开关，跟随时间看夜间窗。
            val base = when (followMode) {
                FollowMode.FOLLOW_SYSTEM ->
                    if (systemDarkOn) ThemeTier.DARK else ThemeTier.PAPER_WHITE
                FollowMode.FOLLOW_TIME ->
                    if (night) ThemeTier.DARK else ThemeTier.PAPER_WHITE
                FollowMode.EXPLICIT -> requested
            }

            val flags = ArrayList<ScheduleFlag>(2)
            when (followMode) {
                FollowMode.FOLLOW_SYSTEM ->
                    flags += if (systemDarkOn) ScheduleFlag.SYSTEM_DARK_SLOT else ScheduleFlag.SYSTEM_LIGHT_SLOT
                FollowMode.FOLLOW_TIME ->
                    flags += if (night) ScheduleFlag.TIME_NIGHT_SLOT else ScheduleFlag.TIME_DAY_SLOT
                FollowMode.EXPLICIT -> Unit
            }

            // ⑤ 省电降档：仅对暗色基础档允许降到纯黑；亮色基础档不强压黑，显式标注降档缘由。
            var tier = base
            if (powerSaveOn && base == ThemeTier.DARK) {
                tier = ThemeTier.PURE_BLACK
                flags += ScheduleFlag.POWER_SAVE_DOWNGRADE
            }

            val conclusion = buildConclusion(
                tier = tier,
                bookKind = bookKind,
                flags = flags,
                overwrittenSignals = emptyList(),
                note = when {
                    powerSaveOn && base == ThemeTier.DARK -> "省电模式开启，由暗色降到纯黑"
                    followMode == FollowMode.FOLLOW_SYSTEM ->
                        "跟随系统：系统暗色=${systemDarkOn}，定档 $tier"
                    else -> "跟随时间：hour=$hour，夜间=$night，定档 $tier"
                },
            )
            return ThemeTierOutcome.Resolved(conclusion)
        }

        /**
         * 档位名解析：接受枚举原名与中文别名；去空白后仍空串 / 不匹配返回 null，由入口统一回落。
         * 别名集中一处，避免上层各自散落对照表。
         */
        fun parseTier(raw: String): ThemeTier? {
            val text = raw.trim()
            if (text.isEmpty()) return null
            return when (text) {
                "PAPER_WHITE", "纸白", "paper" -> ThemeTier.PAPER_WHITE
                "EYE_CARE", "护眼", "eye" -> ThemeTier.EYE_CARE
                "DARK", "暗色", "dark" -> ThemeTier.DARK
                "PURE_BLACK", "纯黑", "black" -> ThemeTier.PURE_BLACK
                else -> null
            }
        }

        /** 夜间窗判定：22:00（含）至次日 06:00（不含）；边界 06:00 与 22:00 均按窗口口径归类。 */
        fun isNight(hour: Int): Boolean = hour >= NIGHT_START_HOUR || hour < NIGHT_END_HOUR

        /** 烛光硬规则：仅亮纸本两档 ON；信号路径不可能把暗色 / 纯黑翻成 ON。 */
        fun candleOn(tier: ThemeTier): Boolean = tier == ThemeTier.PAPER_WHITE || tier == ThemeTier.EYE_CARE

        /** 暗角硬规则：与烛光同口径，仅亮纸本两档 ON。 */
        fun vignetteOn(tier: ThemeTier): Boolean = candleOn(tier)

        /** 装配结论：烛光 / 暗角由档位硬规则推出，标记与覆盖信号以不可变列表收口。 */
        private fun buildConclusion(
            tier: ThemeTier,
            bookKind: BookKind,
            flags: List<ScheduleFlag>,
            overwrittenSignals: List<SignalSource>,
            note: String,
        ): ScheduleConclusion = ScheduleConclusion(
            tier = tier,
            candleOn = candleOn(tier),
            vignetteOn = vignetteOn(tier),
            bookKind = bookKind,
            flags = flags.toList(),
            overwrittenSignals = overwrittenSignals.toList(),
            note = note,
        )
    }
}

/**
 * 主题档位调度纯函数门面（归功能侧）：规则全部收口在 [ThemeTierScheduleContract.Contract]，
 * 本对象只做转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [ThemeTierScheduleContract.ThemeTierOutcome]，不裸写嵌套类型。
 */
object ThemeTierScheduler : ThemeTierScheduleContract {

    /** 调度门面：委托 [ThemeTierScheduleContract.Contract.schedule]，纯函数无附加状态。 */
    fun schedule(
        requestedTierName: String,
        followMode: ThemeTierScheduleContract.FollowMode,
        systemDarkOn: Boolean,
        powerSaveOn: Boolean,
        hour: Int?,
        bookKind: ThemeTierScheduleContract.BookKind,
    ): ThemeTierScheduleContract.ThemeTierOutcome =
        ThemeTierScheduleContract.Contract.schedule(
            requestedTierName, followMode, systemDarkOn, powerSaveOn, hour, bookKind,
        )
}
