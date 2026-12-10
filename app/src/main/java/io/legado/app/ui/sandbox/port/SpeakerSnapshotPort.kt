package io.legado.app.ui.sandbox.port

/**
 * FU-704 喇叭状态快照端口（乙组 W10 沙盘与路由依赖端口）。
 *
 * 〔持久化边界〕Host 经本口落 / 取模式快照；端口实现对接持久化存储，Host 不直触
 * `SharedPreferences`。重启后由新实例按留存快照恢复；坏数据回落到
 * [SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM]，不抛穿透、不留非法态。
 *
 * 〔三态口径〕
 *  - [SpeakerSnapshotPort.MODE_ON] 有声；
 *  - [SpeakerSnapshotPort.MODE_MUTED] 静音；
 *  - [SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM] 跟随系统（默认与回落态）。
 */
interface SpeakerSnapshotPort {

    /** 写入模式快照；非法模式不落库（由实现拒收）。 */
    fun save(mode: String)

    /** 回读模式快照；无留存或留存为坏数据时回落 [MODE_FOLLOW_SYSTEM]。 */
    fun restore(): String

    companion object {
        /** 有声模式。 */
        const val MODE_ON: String = "ON"

        /** 静音模式。 */
        const val MODE_MUTED: String = "MUTED"

        /** 跟随系统模式（默认 / 回落态）。 */
        const val MODE_FOLLOW_SYSTEM: String = "FOLLOW_SYSTEM"

        /** 合法模式封闭集。 */
        val VALID_MODES: Set<String> = setOf(MODE_ON, MODE_MUTED, MODE_FOLLOW_SYSTEM)

        /** 判定留存字符串是否为合法模式；坏数据交回落口径处理。 */
        fun isValidMode(mode: String?): Boolean = mode != null && mode in VALID_MODES
    }
}

/**
 * 内存快照默认壳：生产由装配层替换为持久化适配器；测试用本壳模拟「重启保持」。
 *
 * @param seed 模拟上次进程留存的快照键；null 表示无留存，非法键按坏数据回落。
 */
class MemorySpeakerSnapshotPort(seed: String? = null) : SpeakerSnapshotPort {

    private var saved: String? = if (SpeakerSnapshotPort.isValidMode(seed)) seed else null

    override fun save(mode: String) {
        // 非法模式拒收：不写入，避免坏数据进入留存快照。
        if (SpeakerSnapshotPort.isValidMode(mode)) {
            saved = mode
        }
    }

    override fun restore(): String {
        val retained = saved
        return if (SpeakerSnapshotPort.isValidMode(retained)) {
            retained!!
        } else {
            SpeakerSnapshotPort.MODE_FOLLOW_SYSTEM
        }
    }
}
