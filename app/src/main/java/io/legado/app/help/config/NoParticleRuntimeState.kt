package io.legado.app.help.config

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * R14 关粒子实时态（纯 JVM，零 Android / Compose 依赖，可直接单测）。
 *
 * 背景：偏好键 [io.legado.app.constant.PreferKey.noParticle] 在设置页落盘后，已组合的墨爆 /
 * 粒子层若只在组合期单次读 SharedPreferences，不会跟随刷新。本持有物只做「通知 / 版本号」：
 * 持久化唯一真源在 [AppConfig.noParticle]，本流首触时按落盘值回填初值，落盘口
 * （[AppConfig.noParticle] setter / B3 设置桥写入口）publish 后渲染侧当场跳过或恢复，不依赖重组合。
 *
 * 初始化顺序：本 object 与 [AppConfig] 互不递归——[AppConfig.noParticle] getter 直接读持久化字段，
 * 不回流读本流；本流只在首触时经 getter 读落盘值，不反向写。两 object 构造期互不调用，
 * 不存在初始化顺序死锁。
 */
object NoParticleRuntimeState {

    /**
     * 持久化值读取桩口：生产侧不绑定，回落 [AppConfig.noParticle]；普通 JVM 单测可绑桩直接喂初值，
     * 不触达 appCtx。
     */
    @Volatile
    private var persistedReader: (() -> Boolean)? = null

    /** 绑定 / 解绑持久化读取桩；传 null 解绑（测试复位用）。 */
    fun bindPersistedReader(reader: (() -> Boolean)?) {
        persistedReader = reader
    }

    /** 首触才按落盘值建流的底层流；null 表示尚未构造。 */
    @Volatile
    private var flow: MutableStateFlow<Boolean>? = null

    /** 首触回填后的对外包装流；与 [flow] 同生命周期，复位时一并拆。 */
    @Volatile
    private var stateFlow: StateFlow<Boolean>? = null

    /**
     * 首触才解析落盘值：object 构造期不碰 [AppConfig]，避免两 object 初始化顺序互锁。
     * AppCtx 尚未初始化（Paparazzi 纯 JVM 截图 / 进程早期）时按偏好缺省 false 兜底，
     * 不让截图或组合期因 getProcessName 为空崩溃；生产就绪后仍以落盘值为准。
     */
    private fun resolveSeed(): Boolean =
        persistedReader?.invoke() ?: runCatching { AppConfig.noParticle }.getOrDefault(false)

    private val _particleDisabled: MutableStateFlow<Boolean>
        get() = flow ?: synchronized(this) {
            flow ?: MutableStateFlow(resolveSeed()).also { flow = it }
        }

    /** 关粒子当前实时态；渲染侧订阅此流，不再组合期单次读偏好。 */
    val particleDisabledState: StateFlow<Boolean>
        get() {
            val f = _particleDisabled
            return stateFlow ?: f.asStateFlow().also { stateFlow = it }
        }

    /** 当前快照（非组合期直读取值用）。 */
    val current: Boolean get() = _particleDisabled.value

    /**
     * 落盘口回写：同步刷新流值。StateFlow 对同值去重，重复写 true 不会产生多余变更回调。
     */
    fun publish(disabled: Boolean) {
        _particleDisabled.value = disabled
    }

    /** 兼容旧名：等价 [publish]。 */
    fun setNoParticle(disabled: Boolean) = publish(disabled)

    /** 测试复位：解绑桩并拆流，下次访问重新按落盘值回填，避免用例间串扰。 */
    fun resetForTest() {
        persistedReader = null
        flow = null
        stateFlow = null
    }
}
