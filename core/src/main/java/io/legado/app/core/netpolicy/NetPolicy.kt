// DL-NET-01 网络策略三档（落文3.0 总规格 v3 §6.6）
// 纯 JVM 内核：只回答「此刻是否允许该自动动作」，不触碰 Android 网络与下载组件；
// 边界（策略缺失/未知枚举/断网/网络未知/已下载标记为空）一律兜底，不抛异常、不留空白态。
package io.legado.app.core.netpolicy

/** 自动发起的动作类型；策略档位统一作用于全部自动动作，手动动作不走本策略。 */
enum class NetAction {
    AUTO_DOWNLOAD,
    AUTO_UPDATE,
    AUTO_PLAY;

    /** 面向文案的可读名，reason 中引用便于定位是哪类自动行为被拦。 */
    val label: String
        get() = when (this) {
            AUTO_DOWNLOAD -> "自动下载"
            AUTO_UPDATE -> "自动更新"
            AUTO_PLAY -> "自动播放"
        }
}

/** 设备当前网络链路；NONE 为断网，UNKNOWN 用于状态读取失败兜底（保守拦截）。 */
enum class NetNetwork {
    WIFI,
    CELLULAR,
    NONE,
    UNKNOWN
}

/**
 * 三档网络策略（v3 §6.6 DL-NET-01）。
 *
 * - [WIFI_ONLY] 默认档：仅 WiFi 放行自动动作；
 * - [MANUAL_OFF] 关闭自动下载：任何网络下自动行为一律拦截，仅保留手动入口；
 * - [MOBILE_ALLOWED] 移动网络允许：WiFi 与计费移动网络都放行自动下载。
 */
enum class NetworkMode {
    WIFI_ONLY,
    MANUAL_OFF,
    MOBILE_ALLOWED;

    companion object {
        /** 配置读取失败/缺失/未知枚举值一律回落 [WIFI_ONLY]（kill switch），不抛异常不空白。 */
        fun fromRaw(raw: String?): NetworkMode {
            val token = raw?.trim().orEmpty()
            return entries.firstOrNull { it.name.equals(token, ignoreCase = true) } ?: WIFI_ONLY
        }
    }
}

/** 决策结果分类；allowed 仅取 [ALLOWED] / [ALREADY_DOWNLOADED] 为真。 */
enum class DecisionKind {
    ALLOWED,
    ALREADY_DOWNLOADED,
    BLOCKED_BY_POLICY,
    OFFLINE,
    NETWORK_UNKNOWN
}

/**
 * 一次策略决策的不可变结果。
 *
 * @param kind 决策分类；
 * @param allowed 是否放行（已下载副本同样放行）；
 * @param reason 可直接展示给用户的决策原因；
 * @param changePathHint 被策略拦下时引导修改策略的入口路径；非策略原因（断网/未知/已下载）为 null。
 */
data class NetDecision(
    val kind: DecisionKind,
    val allowed: Boolean,
    val reason: String,
    val changePathHint: String?
) {
    companion object {
        /** 规格固定文案：策略被拦时提示用户去「设置-下载管理」修改路径与档位，供 UI 引用。 */
        const val CHANGE_PATH_HINT = "设置-下载管理"
    }
}

/**
 * 网络策略纯函数内核：对一次自动动作给出放行/拦截决策。
 *
 * 判定顺序（先命中先返回）：
 * 1. 本地已有完整离线副本（isAlreadyDownloaded=true）→ 任何档位/网络都可读，不受策略阻断；
 * 2. 断网 NONE → 拒绝并给离线说明；网络未知 → 保守拒绝；
 * 3. 档位拦截：MANUAL_OFF 一律拦；WIFI_ONLY 仅放行 WiFi；MOBILE_ALLOWED 放行 WiFi 与移动网络。
 *
 * kill switch：mode 为 null（策略读取失败/未配置）时等效 [NetworkMode.WIFI_ONLY]，
 * 并在 reason 中标注兜底；network 为 null 按 UNKNOWN 保守处理；已下载标记为 null 视为未下载。
 */
object NetPolicy {

    fun decide(
        mode: NetworkMode?,
        action: NetAction,
        network: NetNetwork?,
        isAlreadyDownloaded: Boolean?
    ): NetDecision {
        // 已下载副本优先级最高：本地离线内容不被网络策略阻断，断网也可读。
        if (isAlreadyDownloaded == true) {
            return NetDecision(
                kind = DecisionKind.ALREADY_DOWNLOADED,
                allowed = true,
                reason = "本地已有离线副本，不受网络策略阻断，可继续阅读",
                changePathHint = null
            )
        }

        // kill switch：策略读取失败/配置缺失按最保守的仅 WiFi 兜底，避免缺失档位偷跑流量。
        val effectiveMode = mode ?: NetworkMode.WIFI_ONLY
        val fallbackPrefix = if (mode == null) "策略读取失败，已按默认仅 WiFi 兜底；" else ""

        return when (network ?: NetNetwork.UNKNOWN) {
            NetNetwork.NONE -> NetDecision(
                kind = DecisionKind.OFFLINE,
                allowed = false,
                reason = fallbackPrefix + "当前断网，在线内容暂不可取，已缓存内容可继续阅读",
                changePathHint = null
            )

            NetNetwork.UNKNOWN -> NetDecision(
                kind = DecisionKind.NETWORK_UNKNOWN,
                allowed = false,
                reason = fallbackPrefix + "网络状态未知，保守不发起" + action.label,
                changePathHint = null
            )

            NetNetwork.WIFI -> decideByMode(effectiveMode, action, NetNetwork.WIFI, fallbackPrefix)
            NetNetwork.CELLULAR -> decideByMode(effectiveMode, action, NetNetwork.CELLULAR, fallbackPrefix)
        }
    }

    private fun decideByMode(
        mode: NetworkMode,
        action: NetAction,
        network: NetNetwork,
        fallbackPrefix: String
    ): NetDecision = when (mode) {
        NetworkMode.MANUAL_OFF -> NetDecision(
            kind = DecisionKind.BLOCKED_BY_POLICY,
            allowed = false,
            reason = fallbackPrefix + "自动行为已关闭，" + action.label + "需手动操作",
            changePathHint = NetDecision.CHANGE_PATH_HINT
        )

        NetworkMode.WIFI_ONLY -> if (network == NetNetwork.WIFI) {
            NetDecision(
                kind = DecisionKind.ALLOWED,
                allowed = true,
                reason = fallbackPrefix + "当前为 WiFi，允许" + action.label,
                changePathHint = null
            )
        } else {
            NetDecision(
                kind = DecisionKind.BLOCKED_BY_POLICY,
                allowed = false,
                reason = fallbackPrefix + "仅 WiFi 档下计费移动网络不自动跑流量",
                changePathHint = NetDecision.CHANGE_PATH_HINT
            )
        }

        NetworkMode.MOBILE_ALLOWED -> NetDecision(
            kind = DecisionKind.ALLOWED,
            allowed = true,
            reason = fallbackPrefix + "当前网络允许" + action.label,
            changePathHint = null
        )
    }
}
