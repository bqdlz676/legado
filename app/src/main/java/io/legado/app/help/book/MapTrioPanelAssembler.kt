package io.legado.app.help.book

import io.legado.app.help.person.ConfidenceTier
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.place.PlaceConfidence
import io.legado.app.help.place.PlaceEntry

/**
 * KNOW-TRIO-01 · 沙盘四要素面板装配（地点志 / 人物志 / 事件志 / 原典出处）。
 *
 * 本件只做跨志归并与置信口径转换：地点快照取自 D3 [PlaceEntry]；人物快照取自 D2
 * [PersonDirectory] 出场记录（记录行 / 章节标题提及地名者归并）；事件快照由宿主注入
 * 事件层 tssv 文本（坐标就近 + 地名提及归并）。缺条目走 [TrioPanelBridge] 空清单 /
 * 未收录卡兜底，不塞假条目、不编出处。
 *
 * 纯 JVM：事件文本由宿主经 [eventsText] 注入（资产读取不进本件），不持 Context；
 * 人物 / 事件清单各封顶 [PERSON_LIMIT] / [EVENT_LIMIT]，面板上不堆长清单。
 */
object MapTrioPanelAssembler {

    /** 事件就近半径（度）：超出半径且地名未被提及的事件不并入面板。 */
    private const val EVENT_NEAR_DEG = 1.2
    private const val PERSON_LIMIT = 3
    private const val EVENT_LIMIT = 3

    /**
     * 聚合四要素。
     *
     * @param place      地点命中条目；null / 无名 → 面板落未收录卡
     * @param eventsText 事件层 tssv 原文（`map/events/events.tssv`）；缺件 / 空串 → 事件清单为空
     * @param citation   原典出处串（篇 / 卷 / 行锚点）
     */
    fun assemble(
        place: PlaceEntry?,
        eventsText: String?,
        citation: String,
    ): TrioPanel {
        val trioPlace = place?.let { entry ->
            TrioPlace(
                placeId = entry.placeId,
                name = entry.name,
                note = entry.note,
                source = entry.source.label,
                confidence = placeConfidence(entry.confidence),
            )
        }
        val persons = personsOf(place)
        val events = eventsOf(place, eventsText)
        return TrioPanelBridge.assemble(trioPlace, persons, events, citation)
    }

    /** 地点置信分层 → 三源置信口径；三档一一对应，不跨档兜底。 */
    private fun placeConfidence(raw: PlaceConfidence): TrioConfidence = when (raw) {
        PlaceConfidence.HIGH -> TrioConfidence.HIGH
        PlaceConfidence.MEDIUM -> TrioConfidence.MEDIUM
        PlaceConfidence.LOW -> TrioConfidence.LOW
    }

    /** 人物分层 → 三源置信口径：L1 手校 = high，L2 核验 = medium，L3 孤证 = low。 */
    private fun personConfidence(tier: ConfidenceTier): TrioConfidence = when (tier) {
        ConfidenceTier.L1 -> TrioConfidence.HIGH
        ConfidenceTier.L2 -> TrioConfidence.MEDIUM
        ConfidenceTier.L3 -> TrioConfidence.LOW
    }

    /** 归并出场记录提及该地名的人物；角色取身份，空则回落国籍；出处直取档案 source.label。 */
    private fun personsOf(place: PlaceEntry?): List<TrioPerson> {
        if (place == null) return emptyList()
        val name = place.name
        return PersonDirectory.allRecords().mapNotNull { profile ->
            val mentioned = PersonDirectory.appearancesOf(profile.name).any { record ->
                record.line.contains(name) || record.chapterTitle.contains(name)
            }
            if (!mentioned) return@mapNotNull null
            TrioPerson(
                personId = profile.personId,
                name = profile.name,
                role = profile.identity.ifBlank { profile.nationality },
                source = profile.source.label,
                confidence = personConfidence(profile.tier),
            )
        }.take(PERSON_LIMIT)
    }

    /**
     * 归并就近事件：坐标在半径内，或事件名 / 注记提及地名；章节定位取典籍 + 行号。
     * tssv 列序：id / name / year / lat / lng / category / battle / book / line / note / confidence。
     */
    private fun eventsOf(place: PlaceEntry?, eventsText: String?): List<TrioEvent> {
        if (place == null || eventsText.isNullOrBlank()) return emptyList()
        val placeName = place.name
        val geo = place.geo
        val baseLat = geo?.lat
        val baseLng = geo?.lng
        return eventsText.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { row -> row.split("\t") }
            .filter { it.size >= 10 }
            .map { cols ->
                val id = cols[0].trim()
                val title = cols[1].trim()
                val lat = cols[3].trim().toDoubleOrNull()
                val lng = cols[4].trim().toDoubleOrNull()
                val book = cols[7].trim()
                val line = cols[8].trim()
                val note = cols[9].trim()
                val confidence = cols.getOrElse(10) { "" }.trim()
                val near = baseLat != null && baseLng != null && lat != null && lng != null &&
                    (lat - baseLat) * (lat - baseLat) + (lng - baseLng) * (lng - baseLng) <=
                        EVENT_NEAR_DEG * EVENT_NEAR_DEG
                val named = title.contains(placeName) || note.contains(placeName)
                if (!near && !named) return@map null
                val chapter = buildString {
                    if (book.isNotBlank()) append(book)
                    if (line.isNotBlank()) append(" · 行 ").append(line)
                }
                TrioEvent(
                    eventId = id,
                    title = title,
                    chapter = chapter,
                    source = book.ifBlank { note },
                    confidence = TrioConfidence.of(confidence),
                )
            }
            .filterNotNull()
            .take(EVENT_LIMIT)
            .toList()
    }
}
