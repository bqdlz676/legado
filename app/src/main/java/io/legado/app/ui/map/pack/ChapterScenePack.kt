package io.legado.app.ui.map.pack

/**
 * MAP-CHAPTER-01 · 名著章节场景包模型（纯 JVM）。
 *
 * 〔口径〕每部名著 / 历史剧本独立场景包：包内点位、人物、贴图补丁与回链原文锚点；
 * 包可独立挂载 / 卸载，卸载不影响核心阅读。场景点位来自随包 JSON，不新造假数据。
 *
 * @param bookKey 书名稳定键（对应 sandbox JSON 的 bookKey）
 * @param bookTitle 书名展示
 * @param synthetic 是否合成点位（identity.synthetic；true 表示局部平面坐标、不对应真实经纬度）
 * @param places 场景点位
 * @param persons 人物行迹
 */
data class ChapterScenePack(
    val bookKey: String,
    val bookTitle: String,
    val synthetic: Boolean,
    val places: List<ScenePlace>,
    val persons: List<ScenePerson>,
)

/**
 * 场景点位。
 *
 * @param id 点位稳定键
 * @param name 地名
 * @param type 点位类型（garden / palace / pavilion / temple …）
 * @param x / y 局部平面坐标（合成口径，非经纬度）
 * @param elevation 高程示意
 * @param parentId 父点位（如大观园下辖居所）
 * @param patchRef 贴图补丁键；null 无补丁
 * @param sourceChapter 回链章节号；null 未挂章节
 * @param sourceQuote 回链原文摘录；null 无
 * @param tags 分类标签
 */
data class ScenePlace(
    val id: String,
    val name: String,
    val type: String,
    val x: Double,
    val y: Double,
    val elevation: Double,
    val parentId: String?,
    val patchRef: String?,
    val sourceChapter: Int?,
    val sourceQuote: String?,
    val tags: List<String>,
)

/** 人物行迹点位。 */
data class ScenePerson(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val role: String,
    val homePlaceId: String?,
    val sourceChapter: Int?,
)

/** 章节 → 场景回链锚点（阅读页入景 / 回放退出回原文用）。 */
data class SceneReturnAnchor(
    val bookKey: String,
    val chapterRef: Int?,
    val sceneId: String,
    /** 回原文锚点标识（章节内段落 / 位置）；空串表示回章节首。 */
    val returnAnchor: String,
)
