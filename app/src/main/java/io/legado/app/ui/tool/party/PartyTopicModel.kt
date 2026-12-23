package io.legado.app.ui.tool.party

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.help.data.DataAssets
import io.legado.app.ui.card.SourceLicense

/**
 * D19 党史专题数据模型（契约索引 D19 行：仅四渡赤水反事实可交付，其余长征段只展示不反事实）。
 *
 * 适用条件：本模型只承载「专题类别 / 节点条目 / 出处许可」三类事实位；不接数据源、不写死推演结论。
 * 非可交付类别一律落 [PartyTopicState.DEGRADED]，不臆造条目、不补占位内容；节点全空落 [PartyTopicState.EMPTY]。
 */

/** 专题可交付状态：READY 可上卡并可反事实推演；DEGRADED 仅展示既有公开条目，不提供推演；EMPTY 无数据。 */
enum class PartyTopicState { READY, DEGRADED, EMPTY }

/**
 * 党史专题类别。
 *
 * [deliverable] 为 true 的类别本轮才允许挂反事实推演；false 的类别（长征时间轴 / 根据地 / 长征段 /
 * 关键会议 / 人物关系）只做展示，推演位不开放。契约 D19：「推演仅四渡赤水反事实特例，其余长征段只展示」。
 *
 * @param label 类别中文名，与资产 / 发现页文案口径一致
 * @param deliverable 是否可交付反事实推演
 */
enum class PartyTopicCategory(
    val label: String,
    val deliverable: Boolean,
) {
    /** 唯一可交付特例：四渡赤水反事实推演（A* + 规则意图 + 兰彻斯特结算，结论显式标「非史实」）。 */
    CHISHUI_COUNTERFACTUAL("四渡赤水反事实", true),

    /** 长征百年双线时间轴：只展示，不反事实。 */
    MARCH_TIMELINE("长征时间轴", false),

    /** 根据地逐年多边形：只展示，不反事实。 */
    BASE_AREAS("根据地逐年多边形", false),

    /** 长征其余 17 段：只展示，不反事实。 */
    MARCH_SEGMENTS("长征段", false),

    /** 关键会议：只展示，不反事实。 */
    KEY_MEETINGS("关键会议", false),

    /** 人物关系：只展示，不反事实。 */
    PERSON_RELATIONS("人物关系", false),

    /** 未核实 / 未知类别：兜底落 DEGRADED，禁止按可交付处理。 */
    UNKNOWN("未核实专题", false);

    companion object {
        /**
         * 类别解析：先按英文枚举名（忽略大小写）、再按中文 label 精确匹配；未命中落 [UNKNOWN]。
         * 未知字符串不得抛异常，由调用侧按 DEGRADED 口径降级。
         */
        fun fromLabel(label: String?): PartyTopicCategory {
            val raw = label?.trim().orEmpty()
            if (raw.isEmpty()) return UNKNOWN
            return entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label == raw
            } ?: UNKNOWN
        }
    }
}

/**
 * 四渡赤水节点条目（一渡 / 二渡 / 三渡 / 四渡）。
 *
 * 事实位（日期 / 地点 / 决策要点）回源公开大事记与包内资产 `assets/topics/cpc/chishui_phases.json`；
 * 反事实分支结论位 [counterfactualBranch] 在引擎结算前为 null，结算后必须随 [nonFactual] 标记「非史实」。
 *
 * @param id 节点锚点，口径 `chishui-1` … `chishui-4`
 * @param order 渡次序 1..4；非法值（≤0）由时间线纯函数兜底排到末尾
 * @param name 渡次名（一渡赤水 / 二渡赤水 / 三渡赤水 / 四渡赤水）
 * @param dateText 日期串（如 `1935-01-29`；起讫同日只落一个日期）；缺考 null
 * @param placeText 渡口 / 地点清单串；缺考 null
 * @param decisionPoint 决策要点（当时决策意图）；缺考 null
 * @param counterfactualBranch 反事实分支结论；null / 空白 = 尚未推演，不得当作史实展示
 * @param source 出处锚点（来源名或资产路径）；缺考 null
 * @param nonFactual 本条结论是否为反事实推演结果；史实展示条目为 false
 * @param disclaimer 口径声明（推演非史实、仅战术探讨）；缺考 null
 */
data class PartyCrossingNode(
    val id: String,
    val order: Int,
    val name: String,
    val dateText: String?,
    val placeText: String?,
    val decisionPoint: String?,
    val counterfactualBranch: String?,
    val source: String?,
    val nonFactual: Boolean,
    val disclaimer: String?,
) {
    /** 是否已有反事实分支结论：分支文本非空白才算已推演；空白视同未推演。 */
    val hasCounterfactualBranch: Boolean
        get() = !counterfactualBranch.isNullOrBlank()
}

/**
 * 党史专题快照：类别 + 状态 + 节点表 + 出处许可。
 *
 * @param category 专题类别；不可交付类别即便有节点也落 DEGRADED
 * @param state 可交付 / 降级 / 空态
 * @param nodes 已清洗（剔空白名）的节点；EMPTY 时为空表
 * @param license 出处许可（FU-403 口径，复用卡片包既有 [SourceLicense]）；未核实 null
 */
data class PartyTopicModel(
    val category: PartyTopicCategory,
    val state: PartyTopicState,
    val nodes: List<PartyCrossingNode>,
    val license: SourceLicense?,
) {
    /** 是否可进入专题：状态 READY 且类别可交付；DEGRADED / EMPTY 一律不进入推演视图。 */
    val ready: Boolean
        get() = state == PartyTopicState.READY && category.deliverable

    companion object {
        /**
         * 装配口径（纯 JVM，单测直调）：
         * 1. 节点表剔空白名后为空 → [PartyTopicState.EMPTY]；
         * 2. 类别不可交付 → [PartyTopicState.DEGRADED]（有节点也只展示）；
         * 3. 其余 → [PartyTopicState.READY]。
         * 许可字段原样透传，不在模型内补「公版」等未核实结论。
         */
        fun resolve(
            category: PartyTopicCategory,
            nodes: List<PartyCrossingNode>?,
            license: SourceLicense?,
        ): PartyTopicModel {
            val clean = nodes.orEmpty().filter { it.name.isNotBlank() }
            val state = when {
                clean.isEmpty() -> PartyTopicState.EMPTY
                !category.deliverable -> PartyTopicState.DEGRADED
                else -> PartyTopicState.READY
            }
            return PartyTopicModel(
                category = category,
                state = state,
                nodes = clean,
                license = license,
            )
        }
    }
}

/**
 * 四渡赤水事实位内置名册（只读参照包内资产 `topics/cpc/chishui_phases.json` 的公开大事记口径）。
 *
 * 为什么保留名册：契约要求节点表覆盖一渡 / 二渡 / 三渡 / 四渡；事实位（日期 / 渡口 / 决策要点）均为
 * 公开史料明载，反事实分支结论位一律留 null——待 crossing 引擎结算后由适配层回填，本名册不写死推演结果。
 * 后续接入公开源适配后，本名册仅作缺源兜底，不随包把推演结论当史实分发。
 *
 * 〔归属与双源标注〕名册内 dateText / placeText / decisionPoint 与资产 phases[].from/to、
 * crossings[]、intent/objective 字段重复；按 `docs/wins/07-四渡双源收敛方案.md` 第三节，
 * 推演侧 phases 解析先接、卡片侧字面量后删，本批只先收口免责声明，事实位字面量保留待迁移。
 * 事实位事实源属 cpc / replay 数据域，本名册是其缺源兜底副本，不持史实解释权。
 */
object PartyChishuiRoster {

    /** 出处锚点：包内资产路径；公开史料谱系见资产内 sources.md。 */
    private const val SOURCE_ANCHOR = "assets/topics/cpc/chishui_phases.json"

    /** 赤水阶段资产（DataAssets 相对路径，无前缀 `assets/`）；与回放侧 ChishuiPhases.ASSET_PATH 同一文件。 */
    private const val PHASES_ASSET_PATH = "topics/cpc/chishui_phases.json"

    /**
     * 免责声明单一真值：包内资产 `topics/cpc/chishui_phases.json` 顶层 `disclaimer`。
     *
     * 〔选型：party 侧同向读资产，不让回放侧反向引用本模型常量〕回放链已有资产解析器
     * （ChishuiPhases）；若回放侧改依赖 ui.tool.party 模型，等于给 replay 层耦合党史专题模型。
     * 本名册只同向读同一份资产，不新增跨域依赖边。两侧读同一资产后，Kotlin 源码不再保留
     * 第二份「推演非史实…」中文字面量，文案以资产为唯一真值。
     *
     * 缺件 / 解析失败回落 null（节点 disclaimer 本就可空），不抛、不臆造兜底文案。
     */
    private val disclaimerText: String? by lazy { readAssetDisclaimer() }

    /** 读资产顶层 disclaimer；任意环节失败返 null，不穿透到装配层。 */
    private fun readAssetDisclaimer(): String? = runCatching {
        val raw = DataAssets.readText(PHASES_ASSET_PATH) ?: return@runCatching null
        val root = JsonParser.parseString(raw)
        if (!root.isJsonObject) return@runCatching null
        root.asJsonObject.strOrNull("disclaimer")
    }.getOrNull()

    /** 取 JSON 字符串字段；缺键 / 空白返 null，口径同仓内其他资产解析器。 */
    private fun JsonObject.strOrNull(key: String): String? {
        val el = get(key) ?: return null
        return el.asString?.takeIf { it.isNotBlank() }
    }

    /**
     * 四渡节点名册；[PartyCrossingNode.counterfactualBranch] 恒 null（未推演），
     * [PartyCrossingNode.nonFactual] 恒 false（事实位展示条目）。
     */
    fun nodes(): List<PartyCrossingNode> = listOf(
        PartyCrossingNode(
            id = "chishui-1",
            order = 1,
            name = "一渡赤水",
            dateText = "1935-01-29",
            placeText = "土城浑溪口 · 蔡家沱 · 猿猴场（今元厚）",
            decisionPoint = "土城战斗未能得手后，西渡赤水甩开当面川军，进入川南寻求新的机动方向。",
            counterfactualBranch = null,
            source = SOURCE_ANCHOR,
            nonFactual = false,
            disclaimer = disclaimerText,
        ),
        PartyCrossingNode(
            id = "chishui-2",
            order = 2,
            name = "二渡赤水",
            dateText = "1935-02-18 – 1935-02-21",
            placeText = "淋滩 · 太平渡 · 二郎滩",
            decisionPoint = "回师黔北，再占遵义，调动敌军于运动中予以打击。",
            counterfactualBranch = null,
            source = SOURCE_ANCHOR,
            nonFactual = false,
            disclaimer = disclaimerText,
        ),
        PartyCrossingNode(
            id = "chishui-3",
            order = 3,
            name = "三渡赤水",
            dateText = "1935-03-16 – 1935-03-17",
            placeText = "茅台渡口 · 茅台附近渡口",
            decisionPoint = "由茅台西渡示形于北，诱使敌军主力再向川南集结，调动敌人。",
            counterfactualBranch = null,
            source = SOURCE_ANCHOR,
            nonFactual = false,
            disclaimer = disclaimerText,
        ),
        PartyCrossingNode(
            id = "chishui-4",
            order = 4,
            name = "四渡赤水",
            dateText = "1935-03-21 – 1935-03-22",
            placeText = "二郎滩 · 九溪口 · 太平渡",
            decisionPoint = "折返东渡赤水，南渡乌江跳出合围，威逼贵阳转进云南。",
            counterfactualBranch = null,
            source = SOURCE_ANCHOR,
            nonFactual = false,
            disclaimer = disclaimerText,
        ),
    )
}
