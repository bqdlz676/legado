package io.legado.app.ui.main

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.ui.map.crossing.model.EventDef
import io.legado.app.ui.map.crossing.model.Morale

/**
 * 战役相位桥接层（app 侧纯 JVM，不引 android.*）。
 *
 * 职责：把名册 JSON `phases[]` 登记的真实相位（对峙坚壁 / 前锋接战 / 围城 / 火攻连营…）
 * 逐相折成只读视图；名册触发器事件按回合归入所属相位区间。相位的士气 / 疲劳 states 为
 * 名册登记的相位基准态，供面板与逐回合运行态对照；本层不造相位、不随机、不读时钟。
 *
 * 为什么独立成件：相位解析口径集中在此，便于单测逐例对账；解析失败 / 字段错位一律回落空表，
 * 不外抛异常，不把残缺相位冒充连续战局。
 */
object BattlePhaseBridge {

    /** 单阵营相位基准态：名册 `states[]` 登记的士气档与疲劳值。 */
    data class PhaseSideState(
        val sideId: String,
        val morale: Morale,
        val fatigue: Double,
    )

    /**
     * 单相位只读视图。
     *
     * @param phase 相位名（名册 `phase` 字段）
     * @param start 相位起始回合（含）
     * @param end 相位结束回合（含）
     * @param action 相位主动作（名册 `action`：advance / hold / flank / rout / seize…）
     * @param note 相位史实叙述（名册 `note`）
     * @param source 史料出处（名册 `source`）
     * @param states 各阵营相位基准态
     * @param events 回合落在 [start, end] 内的名册触发器事件
     */
    data class PhaseView(
        val phase: String,
        val start: Int,
        val end: Int,
        val action: String,
        val note: String?,
        val source: String?,
        val states: List<PhaseSideState>,
        val events: List<EventDef>,
    )

    /**
     * 解析名册原始 JSON 中的相位表；事件按回合归入相位。
     *
     * 兜底口径：JSON 为空 / 解析失败 / 根非对象 / 无 `phases` 数组 → 空表；
     * 相位缺回合号按 0 收口；states 元素错位逐条跳过，不拖垮整组相位。
     */
    fun parsePhases(rawJson: String?, events: List<EventDef>): List<PhaseView> {
        if (rawJson.isNullOrBlank()) return emptyList()
        val root = try {
            JsonParser.parseString(rawJson)
        } catch (_: Throwable) {
            return emptyList()
        }
        if (!root.isJsonObject) return emptyList()
        val arr: JsonArray = root.asJsonObject.array("phases") ?: return emptyList()

        return arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val p: JsonObject = el.asJsonObject
            val start = int(p, "start", 0)
            val end = int(p, "end", start)
            val states = p.array("states")?.mapNotNull { st ->
                if (!st.isJsonObject) return@mapNotNull null
                val so = st.asJsonObject
                PhaseSideState(
                    sideId = str(so, "side", ""),
                    morale = Morale.fromLabel(strOrNull(so, "morale")),
                    fatigue = dbl(so, "fatigue", 0.0),
                )
            } ?: emptyList()
            val phaseEvents = events.filter { ev ->
                val turn = ev.trigger.turn ?: return@filter false
                turn in start..end
            }
            PhaseView(
                phase = str(p, "phase", "未名相位"),
                start = start,
                end = end,
                action = str(p, "action", ""),
                note = strOrNull(p, "note"),
                source = strOrNull(p, "source"),
                states = states,
                events = phaseEvents,
            )
        }
    }

    /** 数组守卫：缺失 / JsonNull / 非数组回落 null，不抛 IllegalStateException。 */
    private fun JsonObject.array(key: String): JsonArray? {
        val el = this.get(key) ?: return null
        if (el.isJsonNull || !el.isJsonArray) return null
        return el.asJsonArray
    }

    private fun str(obj: JsonObject, key: String, default: String): String =
        strOrNull(obj, key) ?: default

    private fun strOrNull(obj: JsonObject, key: String): String? {
        val el = obj.get(key) ?: return null
        return if (el.isJsonPrimitive) el.asString.trim().ifBlank { null } else null
    }

    private fun int(obj: JsonObject, key: String, default: Int): Int =
        dbl(obj, key, default.toDouble()).toInt()

    private fun dbl(obj: JsonObject, key: String, default: Double): Double {
        val el = obj.get(key) ?: return default
        return try {
            if (el.isJsonPrimitive) el.getAsNumber().toDouble() else default
        } catch (_: Throwable) {
            default
        }
    }
}
