package io.legado.app.ui.map.sandbox

/**
 * 名著场景 → 沙盘只读展示适配层（纯 JVM，零 Android / Compose 依赖）。
 *
 * 边界（GAP-P0-20261218-03 小单1）：[SandboxScene] 是战役/DEM 球面模型，[LiteratureScene]
 * 是名著虚构平面模型；本层只做单向只读映射，两套模型不合并、不互相回写。后续路由、信息卡、
 * 贴片位都消费这里的 DTO，不直接读骨架模型字段，避免战役模型被名著字段污染。
 */

/** 展示用地点标记：坐标已从场景平面 0..100 归一到 0..1，渲染层不再做量程换算。 */
data class LiteratureMark(
    val id: String,
    val name: String,
    val type: String,
    val nx: Float,
    val ny: Float,
    val elevation: Double,
    val patchRef: String?,
    val sourceChapter: Int?,
    val sourceQuote: String?,
    val tags: List<String>,
    val parentId: String?,
)

/** 贴片槽位：只有带 patchRef 的地点出槽；assetPath 供资产读取层开流，解码失败由渲染层画占位。 */
data class LiteraturePatchSlot(
    val placeId: String,
    val name: String,
    val patchRef: String,
    val assetPath: String,
    val nx: Float,
    val ny: Float,
)

/** 关联人物（信息卡用）：只带卡片需要的字段，不暴露骨架模型，避免卡片改动回渗解析层。 */
data class LiteratureLinkedPerson(
    val id: String,
    val name: String,
    val role: String,
    val aliases: List<String>,
)

/** 关联事件（信息卡用）：yearNote 回目文字兜底；原著多缺纪年，卡片不展示空年份。 */
data class LiteratureLinkedEvent(
    val id: String,
    val name: String,
    val yearNote: String?,
    val sourceChapter: Int?,
    val sourceQuote: String?,
)

/**
 * 地点信息卡：地点 + 人物 + 事件 + 原典出处。
 * 回原文跳转路由由 GAP-03 小单2 接入；本单只预留出处字段与按钮位，不在此接阅读页。
 */
data class LiteraturePlaceCard(
    val placeId: String,
    val name: String,
    val type: String,
    val sourceChapter: Int?,
    val sourceQuote: String?,
    val tags: List<String>,
    val persons: List<LiteratureLinkedPerson>,
    val events: List<LiteratureLinkedEvent>,
)

object LiteratureSceneAdapter {

    /** 场景平面量程：honglou.json 约定 x/y 0..100；超出按钳制处理，不抛异常。 */
    const val PLANE_MIN: Double = 0.0
    const val PLANE_MAX: Double = 100.0

    /** 点击命中容差（归一化边长）：与渲染层 24dp 半径点击区对齐，标记点小也能点中。 */
    const val HIT_TOLERANCE: Float = 0.06f

    /** 归一化坐标：平面 0..100 → 0..1；越界钳制，保证贴片/标记不会画出画布外。 */
    fun planeToNormal(value: Double): Float {
        val t = ((value - PLANE_MIN) / (PLANE_MAX - PLANE_MIN)).coerceIn(0.0, 1.0)
        return t.toFloat()
    }

    /** 场景 JSON 资产路径：sandbox/<bookKey>.json。bookKey 只作文件名分量，不拼目录。 */
    fun sceneAssetPath(bookKey: String): String = "sandbox/$bookKey.json"

    /**
     * 贴片资产路径：patchRef 为空 → null；含 `..`、绝对路径前缀或目录分量 → null，
     * 防止外置解包目录被路径穿越（对齐 ExternalAssetResolver 内核口径）。
     */
    fun patchAssetPath(patchRef: String?): String? {
        if (patchRef.isNullOrBlank()) return null
        if (patchRef.contains("..") || patchRef.startsWith("/") || patchRef.contains("/")) return null
        return "sandbox/patches/$patchRef"
    }

    /** 地点标记列表；场景为 null（缺件/解析失败）时返回空表，渲染层走既有兜底不白屏。 */
    fun marks(scene: LiteratureScene?): List<LiteratureMark> {
        scene ?: return emptyList()
        return scene.places.map { p ->
            LiteratureMark(
                id = p.id,
                name = p.name,
                type = p.type,
                nx = planeToNormal(p.x),
                ny = planeToNormal(p.y),
                elevation = p.elevation,
                patchRef = p.patchRef,
                sourceChapter = p.sourceChapter,
                sourceQuote = p.sourceQuote,
                tags = p.tags,
                parentId = p.parentId,
            )
        }
    }

    /** 贴片槽位列表；无贴片引用的地点不出槽。 */
    fun patchSlots(scene: LiteratureScene?): List<LiteraturePatchSlot> {
        scene ?: return emptyList()
        return scene.places.mapNotNull { p ->
            val ref = p.patchRef ?: return@mapNotNull null
            val path = patchAssetPath(ref) ?: return@mapNotNull null
            LiteraturePatchSlot(
                placeId = p.id,
                name = p.name,
                patchRef = ref,
                assetPath = path,
                nx = planeToNormal(p.x),
                ny = planeToNormal(p.y),
            )
        }
    }

    /**
     * 地点卡：人物按 homePlaceId 关联，事件按 placeIds 关联；悬空引用骨架层已置空/过滤，
     * 这里不再二次判空。地点不存在或场景为 null → null，调用方收起卡片。
     */
    fun card(scene: LiteratureScene?, placeId: String?): LiteraturePlaceCard? {
        scene ?: return null
        val place = scene.places.firstOrNull { it.id == placeId } ?: return null
        val persons = scene.persons
            .filter { it.homePlaceId == place.id }
            .map { LiteratureLinkedPerson(it.id, it.name, it.role, it.aliases) }
        val events = scene.events
            .filter { it.placeIds.contains(place.id) }
            .map { LiteratureLinkedEvent(it.id, it.name, it.yearNote, it.sourceChapter, it.sourceQuote) }
        return LiteraturePlaceCard(
            placeId = place.id,
            name = place.name,
            type = place.type,
            sourceChapter = place.sourceChapter,
            sourceQuote = place.sourceQuote,
            tags = place.tags,
            persons = persons,
            events = events,
        )
    }

    /** 命中标记：归一化坐标落在容圈内取第一个；纯函数，单测可直接喂坐标断言。 */
    fun hitMark(marks: List<LiteratureMark>, nx: Float, ny: Float): LiteratureMark? =
        marks.firstOrNull { m ->
            kotlin.math.abs(m.nx - nx) <= HIT_TOLERANCE && kotlin.math.abs(m.ny - ny) <= HIT_TOLERANCE
        }
}
