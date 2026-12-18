package io.legado.app.ui.map.ink

/**
 * MAP-INK-01 2D 水墨兜底状态机 · 状态与端口定义（纯 JVM，零 Android / Compose 类型）。
 *
 * 规格原文（§6.4 MAP-INK-01，P0-C）：
 * 「2D 水墨既是用户可选正式"水墨图"模式，也是 GL 丢失自动兜底；兜底轻提示并后台重试 3D，
 *  恢复后自动回 3D。断言：GL 丢失 1 帧内出水墨图 + 提示；恢复后自动回 3D。
 *  kill switch：重试失败保持 2D 不空白。」
 *
 * 这里把「用户选的目标模式」和「当前真正生效的模式」拆成两个枚举：自动兜底不许伪装成
 * 用户主动选择，恢复 3D 时只踢回自动段，不把用户手动选的水墨图踢掉。
 */

/** 用户在图层模式里选的目标模式；不随 GL 探活结果自动改写。 */
enum class UserMode {

    /** 用户选择 3D 主场景（沙盘 / 地球 / 星空）。 */
    GLOBE_3D,

    /** 用户主动选的正式「水墨图」模式；常驻，不是降级态。 */
    INK,
}

/** 当前真正渲染的模式；渲染层按本件快照回填，不反向写状态机。 */
enum class EffectiveMode {

    /** 3D 主场景在位。 */
    GLOBE_3D,

    /** 2D 水墨托底：自动兜底或用户水墨模式，界面恒有水墨层与提示文案，不空白。 */
    INK,
}

/**
 * 提示条语义。
 *
 * 为什么要分四种语义：自动兜底带「正在恢复 3D」的临时语义，用户主动水墨是常驻正式模式，
 * 二者被同一套 2D 水墨层承载，但提示文案与后续重试策略不同；切回 3D 失败与重试用尽又是
 * 另外两种收口，混用会把「主动选择」误报成「降级」。
 */
enum class InkHint {

    /** 不显示提示条。 */
    NONE,

    /** 自动兜底：GL 丢失，后台正在重试 3D。 */
    AUTO_RETRY,

    /** 用户主动选水墨图：常驻模式，不是降级，不报 GL 丢失。 */
    USER_INK,

    /** 用户切回 3D 但 GL 暂不可用：保持水墨并轻提示。 */
    UNAVAILABLE_STILL,

    /** 自动重试用尽：保持水墨可读，3D 暂不可用。 */
    EXHAUSTED,
}

/** 自动兜底轻提示固定文案（MAP-INK-01 口径）。 */
const val INK_PROMPT_AUTO_RETRY = "已切水墨图，正在恢复 3D"

/** 用户主动水墨模式提示文案；语义是常驻模式，不是降级告警。 */
const val INK_PROMPT_USER = "当前为水墨图模式"

/** 用户切回 3D 但 GL 不可用时的保持提示。 */
const val INK_PROMPT_UNAVAILABLE = "3D 暂不可用，保持水墨图"

/** 重试次数用尽后的保持可读文案。 */
const val INK_PROMPT_EXHAUSTED = "水墨图已保持可读，3D 暂不可用"

/**
 * 重试调度端口（可注入）。
 *
 * 状态机只表达「多久之后再探一次」，真正排队到点由端口实现：生产实现走 Handler 或
 * 协程调度，测试实现把回调收进内存供断言。端口不读状态机内部字段，只接延迟与动作回调。
 * 状态机自身不持有时钟、不起协程，步进全靠外部入口函数确定性调用。
 */
interface InkRetryScheduler {

    /** 排一次延迟探活；[delayMillis] 由退避档位给出，[action] 到点执行。 */
    fun scheduleRetry(delayMillis: Long, action: () -> Unit)

    /** 取消未到点的重试：后端恢复、用户切走、重试用尽时清场。 */
    fun cancelPending()
}

/**
 * 指数退避档位配置；配置缺失回落 [DEFAULT] 内置默认值，不允许空配置把状态机卡在首探。
 *
 * [maxAttempts] 是自动重试次数上限（规格要求 ≥3 次）：用尽后保持水墨可读（kill switch），
 * 不再自动排队，等下一次外部事件（用户手动切 3D / 页面重新进入 / 新的 GL 丢失事件）。
 */
data class InkBackoff(
    val baseDelayMillis: Long,
    val factor: Double,
    val maxDelayMillis: Long,
    val maxAttempts: Int,
) {

    companion object {

        /** 内置默认档：首探 800ms，1.6 倍退避，单次延迟上限 8s，最多 3 次自动重试。 */
        val DEFAULT: InkBackoff = InkBackoff(
            baseDelayMillis = 800L,
            factor = 1.6,
            maxDelayMillis = 8_000L,
            maxAttempts = 3,
        )
    }

    /** 第 [attempt] 次（从 1 起算）重试延迟；指数退避夹到上限，非法档位回落首档。纯函数，同输入同输出。 */
    fun delayFor(attempt: Int): Long {
        val index = (attempt - 1).coerceAtLeast(0)
        val raw = baseDelayMillis * Math.pow(factor, index.toDouble())
        return raw.toLong().coerceIn(baseDelayMillis, maxDelayMillis)
    }
}

/**
 * 控制器对外只读快照；渲染层只读本件，不回写状态机。
 *
 * [message] 是提示条文案：[InkHint.NONE] 态为空串，其余态恒非空（空白屏守卫口径）。
 * 所有字段全 val，快照落地后不会被后续事件改写。
 */
data class InkFallbackSnapshot(
    val userMode: UserMode,
    val effective: EffectiveMode,
    val hint: InkHint,
    val retryAttempt: Int,
    val degraded: Boolean,
    val pendingRetry: Boolean,
    val message: String,
)
