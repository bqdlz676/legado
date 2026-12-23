package io.legado.app.core.host.permplan.state

import io.legado.app.core.host.permplan.ask.PermKind

/**
 * 权限状态快照串化 / 反解。纯字符串编解码，不碰 java.io 与平台持久化 API；
 * 坏串一律回落未问口径，反解不出的条目不进快照。
 *
 * 串式：`KIND=STATE` 成对，分号连接，例如 `STORAGE=GRANTED;NETWORK=DENIED_ONCE`。
 * 为什么选平铺键值对：人眼可读、可手改、不引外部序列化库；core 单测直接断言串面。
 */
object PermPersist {

    private const val PAIR_SEPARATOR = ";"
    private const val KV_SEPARATOR = "="

    /** 把快照编成串；空快照编成空串。 */
    fun encode(snapshot: Map<PermKind, PermState>): String {
        return snapshot.entries.joinToString(PAIR_SEPARATOR) { (kind, state) ->
            "${kind.name}${KV_SEPARATOR}${state.name}"
        }
    }

    /**
     * 从串反解快照。
     *
     * 回落口径：整串为空 → 空快照（各类按未问处理）；某段缺等号 / 种类名不认 → 跳过
     * 该段；状态名不认 → 该类落 [PermState.NOT_ASKED]。不在反解路径上抛异常。
     */
    fun decode(raw: String?): Map<PermKind, PermState> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<PermKind, PermState>()
        raw.split(PAIR_SEPARATOR).forEach { segment ->
            val pair = segment.split(KV_SEPARATOR, limit = 2)
            if (pair.size != 2) return@forEach
            val kindName = pair[0].trim()
            val stateName = pair[1].trim()
            val kind = PermKind.entries.firstOrNull { it.name == kindName } ?: return@forEach
            val state = PermState.entries.firstOrNull { it.name == stateName } ?: PermState.NOT_ASKED
            out[kind] = state
        }
        return out
    }
}
