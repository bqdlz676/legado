package io.legado.app.help.audio.sound

/**
 * 音效面板单行视图：展示文案 + 资产状态 + 开关态 + 是否可试听。
 *
 * @param status 资产可观测状态；[SoundAssetStatus.MISSING] 时面板显缺失徽标，试听不发声。
 * @param enabled 逐条开关态；显式无声项恒为 true（开关不参与无声项）。
 * @param previewable 仅资源在位且可发声时为 true；缺失 / 无声条目试听按钮禁用。
 */
data class SoundPanelRowView(
    val key: String,
    val title: String,
    val summary: String,
    val status: SoundAssetStatus,
    val enabled: Boolean,
    val previewable: Boolean,
)

/**
 * 音效面板视图模型（纯 JVM，无 Android / Compose 依赖）。
 *
 * 装配口径：注册表条目、偏好存储、试听端口、资产解析器全部构造注入，单测用假实现覆盖；
 * 试听只走 [previewPlayer] 端口，本模型与面板不直接持有 SoundPool（切片-23:70 统一调用面）。
 *
 * 降级口径（验收判据 8）：未登记 key、无声项、缺失资产、逐条关闭的条目试听均静默 no-op，
 * 不抛异常；缺失条目在视图上显式标出，不崩。
 */
class SoundPanelModel(
    private val entries: List<SoundRegistryEntry>,
    private val store: SoundSettingStore,
    private val previewPlayer: SoundPlayer,
    private val resolver: SoundAssetResolver,
) {

    /** 全量面板行（按注册表顺序）；状态由解析器快照，不落第二份本地布尔。 */
    fun rows(): List<SoundPanelRowView> = entries.map { entry ->
        val status = SoundRegistry.resolveStatus(entry, resolver)
        SoundPanelRowView(
            key = entry.eventKey,
            title = entry.title,
            summary = entry.description,
            status = status,
            enabled = entry.silent || store.isEntryEnabled(entry.eventKey),
            previewable = status == SoundAssetStatus.PRESENT && !entry.silent,
        )
    }

    /** 逐条开关落盘；无声项不写存储。未登记 key 静默忽略。 */
    fun toggle(key: String, enabled: Boolean) {
        val entry = SoundRegistry.entry(key) ?: return
        if (!entry.silent) store.setEntryEnabled(key, enabled)
    }

    /**
     * 试听入口：经注册表查归宿 → 校验无声 / 缺失 / 开关 → 交试听端口播放。
     * 任一不满足即静默 no-op，不触碰播放后端。
     */
    fun preview(key: String) {
        val entry = SoundRegistry.entry(key) ?: return
        if (entry.silent) return
        if (SoundRegistry.resolveStatus(entry, resolver) != SoundAssetStatus.PRESENT) return
        if (!store.isEntryEnabled(key)) return
        val effect = SoundEffect.byEventKey(key) ?: return
        previewPlayer.play(effect)
    }

    /** 缺失资产条数（可发声但资源未落地）；无声项不计入。 */
    fun missingCount(): Int = entries.count {
        SoundRegistry.resolveStatus(it, resolver) == SoundAssetStatus.MISSING
    }

    /** 注册表为空时面板落空态兜底文案，不留白页。 */
    fun isEmpty(): Boolean = entries.isEmpty()

    /** 当前三态。 */
    fun mode(): SoundMode = store.mode()

    /** 落盘三态。 */
    fun setMode(mode: SoundMode) = store.setMode(mode)
}
