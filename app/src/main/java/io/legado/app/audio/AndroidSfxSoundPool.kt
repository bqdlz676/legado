package io.legado.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import io.legado.app.R
import io.legado.app.audio.sfx.SfxAssetMapping

/**
 * D27 音效池 · 生产适配器（`android.media.SoundPool` 真实现）。
 *
 * 为什么存在：`InkSoundPool` 在批 0/1 只定义了 `SfxSoundPool` / `SfxPoolFactory` 两个抽象口，
 * 仓内没有任何生产实现（`bindFactory` 全仓 0 调用方），所以「音效」这条链在 `InkSoundPool.play`
 * 第 175 行拿到 `pool == null` 后一律走「音效池未绑定」告警并返回 —— 即**从来不发声**。
 * 本类是那个缺失的实现方。
 *
 * 口径：
 * - 流配额由 [InkSoundPool.MAX_STREAMS]（固定 4）传入，本类不自设第二套上限。
 * - 音频属性 `USAGE_ASSISTANCE_SONIFICATION` + `CONTENT_TYPE_SONIFICATION`：UI 短音效，
 *   不申请长持有音频焦点，不与 D26 BGM / 朗读抢通道（对齐 `InkSoundPool` 类注释的通道隔离口径）。
 * - 资产键 → `R.raw` 槽位 id 的解析收口在 [SfxAssetSlots]，槽位名与 `SfxAssetMapping.SLOT_NAMES`
 *   同源，本类不另造键表。
 * - `SoundPool.load` 是异步解码：`load` 返回的 soundId 立即可用但**未必已就绪**，
 *   未就绪时 `play` 会静默丢声。因此本类按 soundId 记 `ready` 与 `pendingVolume`，
 *   在 `setOnLoadCompleteListener` 回调里补播一次，保证「首触也能出声」。
 * - 左右声道同增益（单声道 UI 短音效，无空间化需求）。
 */
class AndroidSfxSoundPool(
    context: Context,
    maxStreams: Int,
) : InkSoundPool.SfxSoundPool {

    private val appContext: Context = context.applicationContext

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(maxStreams)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val lock = Any()

    /** 已完成解码的 soundId；未就绪的播放请求落 [pendingVolume] 等解码回调补播。 */
    private val ready = HashSet<Int>()

    /** soundId → 待补播增益。 */
    private val pendingVolume = HashMap<Int, Float>()

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status != 0) return@setOnLoadCompleteListener
            val queued = synchronized(lock) {
                ready += sampleId
                pendingVolume.remove(sampleId)
            }
            if (queued != null) {
                pool.play(sampleId, queued, queued, 1, 0, 1f)
            }
        }
    }

    /** 按资产键加载；未登记槽位 / 池拒绝加载一律返回 -1（调用方按解码失败静默跳过）。 */
    override fun load(assetKey: String): Int {
        val resId = SfxAssetSlots.rawResIdOf(assetKey) ?: return -1
        val soundId = pool.load(appContext, resId, 1)
        return if (soundId > 0) soundId else -1
    }

    /** 播放已加载 soundId；未就绪则登记待补播（增益钳制到 0–1）。 */
    override fun playSound(soundId: Int, volume: Float, priority: Int) {
        val gain = volume.coerceIn(0f, 1f)
        val alreadyReady = synchronized(lock) {
            if (soundId in ready) {
                true
            } else {
                pendingVolume[soundId] = gain
                false
            }
        }
        if (alreadyReady) {
            pool.play(soundId, gain, gain, priority, 0, 1f)
        }
    }

    /** 释放底层池；进程退出或测试复位时调用，释放后本实例不可再用。 */
    fun release() {
        pool.release()
    }
}

/**
 * 池工厂生产实现：按 [InkSoundPool] 给定的流配额建真池。
 * 绑定点在 `SfxPlaybackWiring.ensure`（Application 启动异步段），本类不自行触发。
 */
class AndroidSfxPoolFactory(
    private val context: Context,
) : InkSoundPool.SfxPoolFactory {

    override fun create(maxStreams: Int): InkSoundPool.SfxSoundPool =
        AndroidSfxSoundPool(context, maxStreams)
}

/**
 * 资产键 → `R.raw` 槽位 id。
 *
 * 槽位名取自 `SfxAssetMapping.SLOT_NAMES`（同源，不另造），本表只把槽位名翻译成编译期常量，
 * 因为 `R.raw.*` 无法在运行时按字符串取（`getIdentifier` 反射取 id 会拖慢首触且被 shrinker 干扰）。
 * 未登记键返回 null，由调用方走「资产缺失」降级。
 */
object SfxAssetSlots {

    /** 资产键 → raw 资源 id；未知键 / 非可播键返回 null。 */
    fun rawResIdOf(assetKey: String): Int? =
        when (SfxAssetMapping.descriptorFor(assetKey)?.rawSlotName) {
            "ink_tap" -> R.raw.ink_tap
            "ink_page_turn" -> R.raw.ink_page_turn
            "ink_bubble" -> R.raw.ink_bubble
            "ink_sheet_open" -> R.raw.ink_sheet_open
            "ink_sheet_close" -> R.raw.ink_sheet_close
            "ink_magnifier" -> R.raw.ink_magnifier
            "ink_tab" -> R.raw.ink_tab
            "ink_success" -> R.raw.ink_success
            "ink_error" -> R.raw.ink_error
            "ink_delete" -> R.raw.ink_delete
            "ink_battle" -> R.raw.ink_battle
            "ink_river" -> R.raw.ink_river
            else -> null
        }
}
