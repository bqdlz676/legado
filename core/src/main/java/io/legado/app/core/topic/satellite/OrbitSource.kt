package io.legado.app.core.topic.satellite

/**
 * 单星轨道根数来源与置信度裁决（纯 JVM，不读盘、不联网、不读时钟）。
 *
 * TLE 只对北斗两颗（beidou_geo / beidou_igso）生效；缺 TLE、坏 TLE、超期一律回落离线
 * 根数，不抛异常、不留空白态。三处视角只读这一份裁决结果，展示层不另算第二套数字；
 * 不接 TLE 时固定标「离线标称根数」，不得伪装精密定轨。
 * 时效口径回源 ground_track.json `stalenessPolicy`：≤okDays OK、≤warnDays WARN、超出 LOW。
 */

/** 根数来源。 */
enum class OrbitSourceKind(val label: String) {
    TLE_LIVE("TLE 实时根数"),
    OFFLINE_NOMINAL("离线标称根数"),
}

/** 时效置信度三档；[tag] 落数据枚举，[label] 供界面直显。 */
enum class OrbitConfidence(val tag: String, val label: String) {
    OK("ok", "可用"),
    WARN("warn", "时效偏旧"),
    LOW("low", "置信度低"),
}

/** 时效策略；字段对齐 ground_track.json `stalenessPolicy`。 */
data class StalenessPolicy(val okDays: Int, val warnDays: Int) {
    companion object {
        /** 默认口径：okDays 7 / warnDays 30。 */
        val DEFAULT = StalenessPolicy(okDays = 7, warnDays = 30)
    }
}

/**
 * 单星裁决产物（不可变）。
 *
 * @param elements 生效根数；TLE 不可用时即离线根数，永不返 null
 * @param note 兜底原因可读说明；TLE 正常接入为 null
 */
data class SatelliteOrbitSource(
    val id: String,
    val elements: OrbitalElements,
    val kind: OrbitSourceKind,
    val confidence: OrbitConfidence,
    val note: String?,
) {
    /** 是否走实时 TLE；接线层据此点亮「实时」标识。 */
    val liveFromTle: Boolean get() = kind == OrbitSourceKind.TLE_LIVE

    /** 来源直显文案。 */
    val sourceLabel: String get() = kind.label

    /** 置信度直显文案。 */
    val confidenceLabel: String get() = confidence.label
}

/**
 * 裁决器：离线根数 + 可选 TLE → 生效根数与置信度。纯函数，时刻由 nowUtcMillis 注入。
 */
object SatelliteOrbitResolver {

    /** 可接 TLE 的北斗两颗；其余四星不接。 */
    val TLE_ELIGIBLE_IDS: Set<String> = setOf("beidou_geo", "beidou_igso")

    private const val MILLIS_PER_DAY = 86_400_000L

    /**
     * 裁决单星。
     *
     * @param offline 包内离线根数（R1 冻结数据，本层不改写字段）
     * @param tleText 可选 TLE 文本；null / 空白 = 未接实时更新
     */
    fun resolve(
        id: String,
        offline: OrbitalElements,
        tleText: String?,
        policy: StalenessPolicy = StalenessPolicy.DEFAULT,
        nowUtcMillis: Long,
    ): SatelliteOrbitSource {
        if (id in TLE_ELIGIBLE_IDS && !tleText.isNullOrBlank()) {
            val parsed = TleParser.parse(tleText)
            if (parsed == null) {
                return offlineSource(id, offline, policy, nowUtcMillis, "TLE 解析失败，沿用离线标称根数")
            }
            val ageDays = ageDays(parsed.epochUtcMillis, nowUtcMillis)
            if (ageDays > policy.warnDays) {
                return offlineSource(
                    id, offline, policy, nowUtcMillis,
                    "TLE 超期（${ageDays.toInt()} 天），沿用离线标称根数",
                )
            }
            return SatelliteOrbitSource(
                id = id,
                elements = parsed.toOrbitalElements(),
                kind = OrbitSourceKind.TLE_LIVE,
                confidence = tier(ageDays, policy),
                note = null,
            )
        }

        val reason = if (!tleText.isNullOrBlank() && id !in TLE_ELIGIBLE_IDS) {
            "非北斗混合星座，不接 TLE，沿用离线标称根数"
        } else null
        return offlineSource(id, offline, policy, nowUtcMillis, reason)
    }

    /** 批量裁决六星；次序与离线表一致，未收录 id 视为未接 TLE。 */
    fun resolveAll(
        offline: List<Pair<String, OrbitalElements>>,
        tleBySatellite: Map<String, String>,
        policy: StalenessPolicy = StalenessPolicy.DEFAULT,
        nowUtcMillis: Long,
    ): List<SatelliteOrbitSource> = offline.map { (id, elements) ->
        resolve(id, elements, tleBySatellite[id], policy, nowUtcMillis)
    }

    /** 回落离线根数：来源标离线标称，置信度按离线历元龄期分档。 */
    private fun offlineSource(
        id: String,
        offline: OrbitalElements,
        policy: StalenessPolicy,
        nowUtcMillis: Long,
        note: String?,
    ): SatelliteOrbitSource = SatelliteOrbitSource(
        id = id,
        elements = offline,
        kind = OrbitSourceKind.OFFLINE_NOMINAL,
        confidence = tier(ageDays(offline.epochUtcMillis, nowUtcMillis), policy),
        note = note,
    )

    /** 历元龄期（天）；非有限 / 未来时刻回落 0 天，不产负龄期。 */
    private fun ageDays(epochUtcMillis: Long, nowUtcMillis: Long): Double {
        val diff = (nowUtcMillis - epochUtcMillis).toDouble() / MILLIS_PER_DAY
        return if (diff.isFinite()) diff.coerceAtLeast(0.0) else 0.0
    }

    /** 三档：≤okDays OK；≤warnDays WARN；超出 LOW。 */
    private fun tier(ageDays: Double, policy: StalenessPolicy): OrbitConfidence = when {
        ageDays <= policy.okDays -> OrbitConfidence.OK
        ageDays <= policy.warnDays -> OrbitConfidence.WARN
        else -> OrbitConfidence.LOW
    }
}
