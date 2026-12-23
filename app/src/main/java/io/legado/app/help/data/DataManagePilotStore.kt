package io.legado.app.help.data

import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefLong
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefLong
import io.legado.app.utils.putPrefString
import splitties.init.appCtx

/**
 * 数据管理面板 · 数据包巡检快照持久化（默认 SP，键位单点定义于此）。
 *
 * 为什么单独成件：巡检时刻 / 结论此前只留在面板组合态（remember），进程重启回落「未巡检」；
 * 本件把最近一次巡检的时刻、缺包数、失败原因、成败结论落到默认 SP，面板与其它读取口共用
 * 同一份快照，不在 model / DB 回写第二份状态。
 *
 * 边界口径：
 * - SP 无值（首启 / 偏好被清）→ [snapshot] 返 [PilotSnapshot.at] = 0，调用方显「未巡检」，
 *   不把缺包数冒充 0；写盘异常 runCatching 收口，不抛到面板链。
 * - 本件只存巡检快照；装机摘要归 `model/bookshelf` 装机链，不混用键位。
 */
object DataManagePilotStore {

    /** 最近一次巡检时刻（epoch 毫秒）；与自动编排节流键 / 选择集偏好分键，不共用。 */
    private const val PREF_LAST_AT = "data_manage_pilot_last_at"

    /** 最近一次巡检缺口片数；无巡检记录时读取口不得拿默认 0 上屏。 */
    private const val PREF_MISSING = "data_manage_pilot_missing"

    /** 最近一次巡检失败原因（收口文案）；成功为 null / 空串。 */
    private const val PREF_ERROR = "data_manage_pilot_error"

    /** 最近一次巡检结论是否成功；失败结论与原因一并留档，重启后仍可区分。 */
    private const val PREF_OK = "data_manage_pilot_ok"

    /** 巡检快照：[at] 为 0 表示无记录（未巡检），不是「巡检过且缺 0 包」。 */
    data class PilotSnapshot(
        val at: Long,
        val missing: Int,
        val error: String?,
        val ok: Boolean,
    )

    /** 落盘一次巡检结论；写盘失败收口到 runCatching，不影响面板主流程。 */
    fun record(at: Long, missing: Int, error: String?, ok: Boolean) {
        runCatching {
            appCtx.putPrefLong(PREF_LAST_AT, at)
            appCtx.putPrefInt(PREF_MISSING, missing)
            appCtx.putPrefString(PREF_ERROR, error?.ifBlank { null })
            appCtx.putPrefBoolean(PREF_OK, ok)
        }
    }

    /** 读取最近巡检快照；SP 无值返 [PilotSnapshot.at] = 0 的未巡检态，计数不冒充 0。 */
    fun snapshot(): PilotSnapshot {
        val at = appCtx.getPrefLong(PREF_LAST_AT, 0L)
        if (at <= 0L) return PilotSnapshot(0L, 0, null, false)
        return PilotSnapshot(
            at = at,
            missing = appCtx.getPrefInt(PREF_MISSING, 0),
            error = appCtx.getPrefString(PREF_ERROR, null)?.ifBlank { null },
            ok = appCtx.getPrefBoolean(PREF_OK, false),
        )
    }
}
