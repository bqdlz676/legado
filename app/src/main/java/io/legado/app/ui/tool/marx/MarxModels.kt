package io.legado.app.ui.tool.marx

/**
 * D18 马克思研究工具 · 纯 JVM 不可变模型层（规格：`docs/问题清单.md` D18 行；
 * 路线：`docs/路线-D18-马克思.md` §4.3）。
 *
 * 分层口径：本层只描述条目 / 关系 / 行迹数据，不持 Context、不碰渲染线程、不订阅生命周期；
 * 力导向渲染复用 D14 组件（只换数据，不改渲染代码，F-10），行迹出图交 D17 地图壳。
 *
 * 合规口径（路线 §4.4）：每条史料必带来源；出处缺失条目不入库；不用内部 / 涉密数据；
 * Wikipedia 侧本轮只取结构化事实，不直灌正文段落（F-20 与清单⑤张力待裁，登记在报告）。
 */

/** 时间轴双人物位：马克思 / 恩格斯。wire 值对齐 assets `topics/marx` 目录的 json。 */
enum class MarxPerson(val wire: String) {
    MARX("marx"),
    ENGELS("engels");

    companion object {
        fun fromWire(wire: String?): MarxPerson? =
            entries.firstOrNull { it.wire == wire?.trim()?.lowercase() }
    }
}

/** 生平事件条目：本年事件（生卒 / 婚姻 / 寓居 / 学位等）。 */
data class MarxEvent(
    val person: MarxPerson,
    val year: Int,
    val age: Int?,
    val text: String,
    val worldContext: List<String>,
    val source: String,
    val license: String?,
) {
    companion object {
        /** 出处缺失（source 空白）的条目按合规闸门拒绝，返回 null。 */
        fun fromMap(entry: Map<String, Any?>, raw: Map<String, Any?>): MarxEvent? {
            val person = MarxPerson.fromWire(MarxMaps.str(entry, "person")) ?: return null
            val year = MarxMaps.int(entry, "year") ?: return null
            val text = MarxMaps.str(raw, "text") ?: return null
            val source = MarxMaps.str(raw, "source") ?: return null
            return MarxEvent(
                person = person,
                year = year,
                age = MarxMaps.int(entry, "age"),
                text = text,
                worldContext = MarxMaps.strList(entry, "worldContext"),
                source = source,
                license = MarxMaps.str(raw, "license"),
            )
        }
    }
}

/** 著作年表条目：著作 / 论文 / 手稿 / 书信；点开半屏 Sheet 显示概念摘要 + 原文摘录。 */
data class MarxWork(
    val person: MarxPerson,
    val title: String,
    val year: Int,
    val kind: String?,
    val excerpt: String?,
    val source: String,
    val license: String?,
    /** 核心概念摘要（著作 Sheet 上半屏）。摘要须回源公版译本 / 编译局选本；未核到前为 null，界面回落「摘要待核」，不 AI 脑补。 */
    val conceptSummary: String? = null,
) {
    companion object {
        fun fromMap(entry: Map<String, Any?>, raw: Map<String, Any?>): MarxWork? {
            val person = MarxPerson.fromWire(MarxMaps.str(entry, "person")) ?: return null
            val title = MarxMaps.str(raw, "title") ?: return null
            val year = MarxMaps.int(raw, "year") ?: MarxMaps.int(entry, "year") ?: return null
            val source = MarxMaps.str(raw, "source") ?: return null
            return MarxWork(
                person = person,
                title = title,
                year = year,
                kind = MarxMaps.str(raw, "kind"),
                excerpt = MarxMaps.str(raw, "excerpt"),
                source = source,
                license = MarxMaps.str(raw, "license"),
                conceptSummary = MarxMaps.str(raw, "conceptSummary"),
            )
        }
    }
}

/** 概念地图节点：首次提出年份 + 著作 + 原文摘录 + 前后概念标签。 */
data class MarxConcept(
    val id: String,
    val label: String,
    val firstYear: Int?,
    val work: String,
    val excerpt: String?,
    val predecessors: List<String>,
    val successors: List<String>,
    val source: String,
    val license: String?,
) {
    companion object {
        fun fromMap(raw: Map<String, Any?>): MarxConcept? {
            val id = MarxMaps.str(raw, "id") ?: return null
            val label = MarxMaps.str(raw, "label") ?: return null
            val work = MarxMaps.str(raw, "work") ?: return null
            val source = MarxMaps.str(raw, "source") ?: return null
            return MarxConcept(
                id = id,
                label = label,
                firstYear = MarxMaps.int(raw, "firstYear"),
                work = work,
                excerpt = MarxMaps.str(raw, "excerpt"),
                predecessors = MarxMaps.strList(raw, "prev"),
                successors = MarxMaps.strList(raw, "next"),
                source = source,
                license = MarxMaps.str(raw, "license"),
            )
        }
    }
}

/** 全球行迹点：坐标缺失（null）由行迹构建层跳过，不画断线；出处 / 许可随竹简信息卡展示。 */
data class MarxRoutePoint(
    val person: MarxPerson,
    val place: String,
    val lat: Double?,
    val lng: Double?,
    val fromYear: Int?,
    val toYear: Int?,
    val note: String? = null,
    val source: String? = null,
    val license: String? = null,
) {
    companion object {
        fun fromMap(raw: Map<String, Any?>): MarxRoutePoint? {
            val person = MarxPerson.fromWire(MarxMaps.str(raw, "person")) ?: return null
            val place = MarxMaps.str(raw, "place") ?: return null
            return MarxRoutePoint(
                person = person,
                place = place,
                lat = MarxMaps.dbl(raw, "lat"),
                lng = MarxMaps.dbl(raw, "lng"),
                fromYear = MarxMaps.int(raw, "fromYear"),
                toYear = MarxMaps.int(raw, "toYear"),
                note = MarxMaps.str(raw, "note"),
                source = MarxMaps.str(raw, "source"),
                license = MarxMaps.str(raw, "license"),
            )
        }
    }
}
