package io.legado.app.help.artifact.entry

import io.legado.app.help.person.ConfidenceTier

/**
 * D16 名物条目（注册表路由命中后的最小数据载体）。
 *
 * 为什么字段收敛在「气泡壳 + 详情挂点」两层：09:73 最小共同气泡字段——气泡壳只放名称 +
 * 一句话，完整释义进半屏 Sheet；本类的 [body] 供气泡壳，[detail] 供后续详情 Sheet，
 * 十八类共用同一基础结构；deity 专属字段以默认值形参挂在尾部，不为旧类另扩必传字段。
 *
 * 纯 JVM 数据类：不 import Android / Compose 类型，普通 JVM 单测可直接构造断言。
 *
 * @param id                  条目主键（注册表内稳定 id，供 [io.legado.app.help.bubble.contract.Action.OpenArtifact] 回链）。
 * @param name                正名 / 本名；别名放 [aliases]，不塞进主名。
 * @param type                schema type 取值（见 [io.legado.app.help.artifact.ArtifactSchema] 各表 types）。
 * @param headline            一行摘要（气泡 headline）；空白由装配层回退到 [name]，不猜释义。
 * @param body                气泡内一句话 / 两到三行解释。
 * @param detail              进半屏 Sheet 的完整内容；本片种子只落摘要口径，全量详文归后续数据片。
 * @param aliases             别名 / 别称 / 异称列表；查询时与主名同权匹配。
 * @param source              出处标注（古籍篇目 / 库名 / 条目号），未收录条目不写来路（09:75）。
 * @param relatedPlaceId      两级跳转挂点：条目关联的地名主键（归 D3 place 表）；
 *                            非空时详情链可再走 OpenMap 定位，本片只挂数据点，不接 UI；
 *                            无关联地名时为 null，不造占位地名。
 * @param relatedArtifactIds  相关名物主键列表（人物→持有物、地名→所在建筑等，09:64 入口 4）；
 *                            供后续「相关名物 → 详情 Sheet」一级跳转展开，本片只留挂点。
 * @param longitude           经度；山川坐标归 D16 landscape 域，城邑坐标归 D3 place 域（09:37）。
 * @param latitude            纬度；不可考为 null，不猜值。
 *
 * 以下为第 18 类 deity（神仙）专属扩展形参，全部带默认值：既有十七类 61 个构造点不传这些形参，
 * 零改动编译通过；非 deity 条目保持默认口径，不替条目猜体系 / 职司 / 分层（裁决 N-020 deity 字段类型口径）。
 * @param system              神祇体系 wire，钉死小写四值 `state_cult / myth / taoist / folk`；非 deity 条目为 null。
 * @param duty                职司一句话，独立结构化承载；与 [body] 分工：body 放引文 / 语境短述，职司不双写。
 * @param originCitation      出处篇卷（公版书名 + 篇名）；非 deity 条目留空串。
 * @param sourceAnchor        库内回源锚点（形如 `礼记.txt:875`）；外部公版 / 骨架条目为 null。
 * @param licenseRegistered   许可登记闸：外部公版典籍先登许可台账才置 true；骨架池条目为 false。
 * @param parentId            从属神祇条目 id（如句芒 → 大皞）；不与目录树父子节点混读。
 * @param relations           同列 / 配祀 / 从属文字注记列表；不强行建图。
 * @param variantNote         诸说并存标注；只列异说，不写取舍结论。
 * @param disambiguation      同名消歧注记（后土 / 土地 / 东君等同名异轨条目分立说明）。
 * @param tier                置信分层，复用人物库 [ConfidenceTier]；孤证 / 骨架兜底 L3，不另造 DeityTier。
 * @param proofread           校核标记；口径同人物库「confidence 管可靠性、proofread 管校没校过」两轴分离。
 * @param reviewTag           三源展示标注（待校 / 待考·来源冲突）；null 不标。
 * @param wuxing              五行（木 / 火 / 土 / 金 / 水）；道相五行筛神键，无归属置 null。
 * @param direction           方位（东 / 南 / 中 / 西 / 北）；五方锚点筛神键，不造第六锚点。
 * @param yueLingMonth        月令月次（孟春 / 仲春 … 中央土）；节气盘筛神键，与月令全谱表同值。
 * @param guardianStar        所司星宿名，回链既有 astronomy 星宿条目；不新建星宿条目，无对应置 null。
 */
data class ArtifactEntry(
    val id: String,
    val name: String,
    val type: String,
    val headline: String,
    val body: String,
    val detail: String,
    val aliases: List<String>,
    val source: String,
    val relatedPlaceId: String?,
    val relatedArtifactIds: List<String>,
    val longitude: Double?,
    val latitude: Double?,
    // ---- deity（第 18 类）专属扩展，默认值兜底；既有十七类构造点不传 ----
    val system: String? = null,
    val duty: String = "",
    val originCitation: String = "",
    val sourceAnchor: String? = null,
    val licenseRegistered: Boolean = false,
    val parentId: String? = null,
    val relations: List<String> = emptyList(),
    val variantNote: String? = null,
    val disambiguation: String? = null,
    val tier: ConfidenceTier = ConfidenceTier.L3,
    val proofread: Boolean = false,
    val reviewTag: String? = null,
    val wuxing: String? = null,
    val direction: String? = null,
    val yueLingMonth: String? = null,
    val guardianStar: String? = null,
)
