package io.legado.app.core.campaign

import io.legado.app.core.campaign.WeatherRoadwaySpeedContract.RoadwayKind
import io.legado.app.core.campaign.WeatherRoadwaySpeedContract.WeatherKind
/**
 * 战役沙盘 · 天候 / 路况 → 行军速度系数契约（功能侧冻结项，规则收口在 core）。
 *
 * 边界口径同 [io.legado.app.core.campaign.MapFocusContract]：本契约只声明天候枚举
 * [WeatherKind]、路况枚举 [RoadwayKind]、速度系数封闭结果 [SpeedOutcome] 与查表纯函数
 * [WeatherRoadwaySpeedContract.Contract]；行军动画、箭头缓急、配色归视觉侧，core 零
 * `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格依据〕落文切片口径：`行军速度 = 基础速度 × 路况系数 × 疲劳惩罚`
 * （`docs/落文-原文/落文-原文-06-四渡赤水引擎.md:80`）；路况梯度「平地 > 丘陵 > 山地 >
 * 河流」（同件 :64）；`河流格不可直穿，必须走 fords`（`落文-原文-01-全端性能加强.md:447`）。
 * 切片未列天候分项与本单路况细分档，枚举取值与系数为按上述口径推演，判断理由逐条写在
 * 枚举 KDoc 与系数表注释里，供 B 段回源复核。
 *
 * 〔边界口径·冻结〕输入缺项（天气 / 路况为 null）或外部标签无法识别时，返回
 * [SpeedOutcome.Undetermined]，不抛异常、不静默取默认 1.0；不可通行组合返回
 * [SpeedOutcome.Impassable]，由上层决定是绕路还是原地待命，core 不替上层做决策。
 */
interface WeatherRoadwaySpeedContract {

    /**
     * 天候枚举：五类影响行军速度的天气。
     *
     * @param factor 天候速度系数（与路况系数相乘前的单因子，基准 1.00 = 晴）；系数表集中在
     * [Contract]，枚举条目本身不散落魔法数。
     */
    enum class WeatherKind(val factor: Double) {
        /** 晴：无降水、能见度正常，基准天气档，系数 1.00。 */
        SUNNY(1.00),

        /** 雨：路面湿滑、步幅受限，推演自切片「路况系数」口径，系数 0.80。 */
        RAIN(0.80),

        /** 雪：积雪掩埋路面、抓地力下降，推演自山地行军常识档，系数 0.55。 */
        SNOW(0.55),

        /** 雾：能见度低需减速辨向，推演自能见度约束档，系数 0.65。 */
        FOG(0.65),

        /** 沙尘：扬尘遮目、呼吸受限，推演自西北战场环境档，系数 0.70。 */
        DUST(0.70),
    }

    /**
     * 路况枚举：四类行军地面。
     *
     * @param factor 路况速度系数（与天候系数相乘前的单因子，基准 1.00 = 官道）；系数表集中在
     * [Contract]，枚举条目本身不散落魔法数。
     */
    enum class RoadwayKind(val factor: Double) {
        /** 官道：平整大路，对应切片路况梯度「平地」档，系数 1.00。 */
        HIGHWAY(1.00),

        /** 山径：崎岖小路，对应切片梯度「山地」一档（丘陵并入山径细分），系数 0.70。 */
        MOUNTAIN_PATH(0.70),

        /** 泥泞：陷足拖拽，切片未单列，按湿软地面推演档，系数 0.50。 */
        MUD(0.50),

        /** 涉水：渡口涉渡，对应切片「河流 / fords」档；河流格不可直穿，只许走渡口，系数 0.60。 */
        FORD(0.60),
    }

    /** 速度系数封闭结果：可通行 / 不可通行 / 数据未定三态，禁 null 兜底。 */
    sealed interface SpeedOutcome {

        /**
         * 可通行：[coefficient] 为天候因子与路况因子的乘积，取值落在 (0, 1]。
         *
         * @param coefficient 综合速度系数，上层按 `基础速度 × coefficient × 疲劳惩罚` 解释
         * @param weather 命中的天候条目
         * @param roadway 命中的路况条目
         * @param weatherFactor 天候单因子（回源核对用，不参与二次计算）
         * @param roadwayFactor 路况单因子（回源核对用，不参与二次计算）
         */
        data class Passable(
            val coefficient: Double,
            val weather: WeatherKind,
            val roadway: RoadwayKind,
            val weatherFactor: Double,
            val roadwayFactor: Double,
        ) : SpeedOutcome

        /**
         * 不可通行：该天候 + 路况组合在规则表里封死，[reason] 记录封死理由供视觉侧挂标识。
         *
         * @param weather 命中的天候条目
         * @param roadway 命中的路况条目
         * @param reason 不可通行理由（中文短句，可直接展示）
         */
        data class Impassable(
            val weather: WeatherKind,
            val roadway: RoadwayKind,
            val reason: String,
        ) : SpeedOutcome

        /**
         * 数据未定：缺输入项、外部标签无法识别等边界态；[reason] 说明缺哪一项。
         * 上层不得把本态解释为「速度正常」，必须走待补数据 / 绕路分支。
         */
        data class Undetermined(val reason: String) : SpeedOutcome
    }

    /** 查表规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 不可通行组合表：天候 × 路况封死集合；集中一处定义，禁在函数体里散落判断。 */
        private val IMPASSABLE_PAIRS: Set<Pair<WeatherKind, RoadwayKind>> = setOf(
            // 雨大河涨：渡口水流湍急，对应切片「河流格不可直穿，必须走 fords」，涨水期渡口亦不可涉。
            WeatherKind.RAIN to RoadwayKind.FORD,
            // 雪天渡口结冰 / 流冰：踏冰涉渡无安全把握，封死。
            WeatherKind.SNOW to RoadwayKind.FORD,
            // 雾中辨不出渡口与水流走向：无导航参照，封死。
            WeatherKind.FOG to RoadwayKind.FORD,
        )

        /** 不可通行理由表：与 [IMPASSABLE_PAIRS] 一一对应，避免理由字符串散落在分支里。 */
        private fun impassableReason(weather: WeatherKind, roadway: RoadwayKind): String =
            when (weather to roadway) {
                WeatherKind.RAIN to RoadwayKind.FORD -> "雨大河涨，渡口不可涉渡"
                WeatherKind.SNOW to RoadwayKind.FORD -> "雪天渡口结冰流冰，不可涉渡"
                WeatherKind.FOG to RoadwayKind.FORD -> "雾中难辨渡口水流，不可涉渡"
                else -> "该组合不可通行"
            }

        /**
         * 由 (天气, 路况) 求速度系数。
         *
         * 输入任一为 null → [SpeedOutcome.Undetermined]；命中封死组合 →
         * [SpeedOutcome.Impassable]；其余 → [SpeedOutcome.Passable]，系数为两因子乘积。
         * 本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun resolve(weather: WeatherKind?, roadway: RoadwayKind?): SpeedOutcome {
            if (weather == null) return SpeedOutcome.Undetermined("缺天候数据，无法求速度系数")
            if (roadway == null) return SpeedOutcome.Undetermined("缺路况数据，无法求速度系数")
            if (weather to roadway in IMPASSABLE_PAIRS) {
                return SpeedOutcome.Impassable(
                    weather = weather,
                    roadway = roadway,
                    reason = impassableReason(weather, roadway),
                )
            }
            val coefficient = weather.factor * roadway.factor
            return SpeedOutcome.Passable(
                coefficient = coefficient,
                weather = weather,
                roadway = roadway,
                weatherFactor = weather.factor,
                roadwayFactor = roadway.factor,
            )
        }

        /**
         * 外部标签解析天候：接受中文别名、英文别名与枚举名；识别不出返回 null（交 [resolve]
         * 走 Undetermined 分支），不抛异常、不猜最近条目。
         */
        fun parseWeather(label: String?): WeatherKind? {
            val key = label?.trim().orEmpty()
            return WeatherKind.entries.firstOrNull { entry ->
                entry.name == key || WEATHER_ALIASES[entry].orEmpty().contains(key)
            }
        }

        /** 外部标签解析路况：口径同 [parseWeather]，识别不出返回 null。 */
        fun parseRoadway(label: String?): RoadwayKind? {
            val key = label?.trim().orEmpty()
            return RoadwayKind.entries.firstOrNull { entry ->
                entry.name == key || ROADWAY_ALIASES[entry].orEmpty().contains(key)
            }
        }

        /** 天候别名表：中文 / 英文常见叫法集中登记，供标签解析回源核对。 */
        private val WEATHER_ALIASES: Map<WeatherKind, List<String>> = mapOf(
            WeatherKind.SUNNY to listOf("晴", "晴朗", "晴好", "sunny", "clear"),
            WeatherKind.RAIN to listOf("雨", "下雨", "降雨", "rain", "rainy"),
            WeatherKind.SNOW to listOf("雪", "下雪", "降雪", "snow", "snowy"),
            WeatherKind.FOG to listOf("雾", "大雾", "浓雾", "fog", "foggy"),
            WeatherKind.DUST to listOf("沙尘", "风沙", "扬尘", "dust", "sandstorm"),
        )

        /** 路况别名表：中文 / 英文常见叫法集中登记，供标签解析回源核对。 */
        private val ROADWAY_ALIASES: Map<RoadwayKind, List<String>> = mapOf(
            RoadwayKind.HIGHWAY to listOf("官道", "大路", "平地", "highway", "road"),
            RoadwayKind.MOUNTAIN_PATH to listOf("山径", "山路", "山地", "mountain", "trail"),
            RoadwayKind.MUD to listOf("泥泞", "泥路", "烂泥", "mud", "muddy"),
            RoadwayKind.FORD to listOf("涉水", "渡口", "涉渡", "ford", "crossing"),
        )
    }
}

/**
 * 天候 / 路况系数纯函数查表器（归功能侧）：规则全部收口在 [WeatherRoadwaySpeedContract.Contract]，
 * 本对象只做门面转发，供壳层按 `Contract.resolve(...)` 同一口径调用。
 *
 * 〔写法口径·勿回退〕同 [io.legado.app.core.campaign.MapFocusReducer]：object 实现接口时
 * 实现体内一律用全限定名 [WeatherRoadwaySpeedContract.SpeedOutcome]，不裸写嵌套类型。
 */
object WeatherRoadwaySpeedResolver : WeatherRoadwaySpeedContract {

    /** 查表门面：委托 [WeatherRoadwaySpeedContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        weather: WeatherRoadwaySpeedContract.WeatherKind?,
        roadway: WeatherRoadwaySpeedContract.RoadwayKind?,
    ): WeatherRoadwaySpeedContract.SpeedOutcome =
        WeatherRoadwaySpeedContract.Contract.resolve(weather, roadway)

    /** 标签解析门面：委托 [WeatherRoadwaySpeedContract.Contract.parseWeather]。 */
    fun parseWeather(label: String?): WeatherRoadwaySpeedContract.WeatherKind? =
        WeatherRoadwaySpeedContract.Contract.parseWeather(label)

    /** 标签解析门面：委托 [WeatherRoadwaySpeedContract.Contract.parseRoadway]。 */
    fun parseRoadway(label: String?): WeatherRoadwaySpeedContract.RoadwayKind? =
        WeatherRoadwaySpeedContract.Contract.parseRoadway(label)
}
