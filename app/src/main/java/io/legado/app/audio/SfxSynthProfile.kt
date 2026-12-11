package io.legado.app.audio

/**
 * 临时合成音兜底参数表（〔临时合成音，资产到位后替换〕；禁在播放路径里写死参数）。
 *
 * 为什么存在：仓内尚无 R.raw 音效资产；按「不缺功能、不空白态」口径，缺资产时由
 * AudioTrack 按本表参数合成短音兜底，并经告警口记一条「资产缺失·已用合成音」。
 * 真实 CC0 素材入库后，本表整条退场，播放路径与宿主触发点不改。
 *
 * 时长口径：取自注册表既有 `durationLabel` 首段（ms），不另造时长规则；波形：翻页 /
 * 删除 / 交战取低幅噪声包络，其余取中高频短促衰减音；类别对齐内核
 * `SfxPriorityPolicy.SfxCategory.displayName`（翻页 / 提示 / 气泡 / 长音）。
 */
object SfxSynthProfile {

    /** 单键合成参数。 */
    data class Profile(
        /** 包络长度（毫秒）；与注册表 durationLabel 首段对齐。 */
        val durationMs: Long,
        /** 波形族：正弦衰减音 / 白噪声包络。 */
        val wave: Wave,
        /** 基频（Hz）；噪声档忽略。 */
        val frequencyHz: Int,
        /** 音量 0~1；短音效一律低幅，避免突兀盖过朗读 / BGM。 */
        val volume: Float,
        /** 内核裁决类别显示名；取值见 `SfxPriorityPolicy.SfxCategory.displayName`。 */
        val kernelCategory: String,
    )

    /** 波形族枚举；新增音色只扩枚举，不改播放路径分支。 */
    enum class Wave { TONE, NOISE }

    private val PROFILES: Map<String, Profile> = mapOf(
        SfxAssetKeys.SFX_TAP_BUTTON to Profile(20, Wave.TONE, 3200, 0.20f, "提示"),
        SfxAssetKeys.SFX_PAGE_TURN to Profile(40, Wave.NOISE, 0, 0.25f, "翻页"),
        SfxAssetKeys.SFX_BUBBLE_INK to Profile(60, Wave.TONE, 240, 0.22f, "气泡"),
        SfxAssetKeys.SFX_SHEET_OPEN to Profile(100, Wave.TONE, 1800, 0.20f, "提示"),
        SfxAssetKeys.SFX_SHEET_CLOSE to Profile(80, Wave.TONE, 1600, 0.20f, "提示"),
        SfxAssetKeys.SFX_MAGNIFIER to Profile(50, Wave.TONE, 4200, 0.16f, "提示"),
        SfxAssetKeys.SFX_TAB_SWITCH to Profile(15, Wave.TONE, 5200, 0.20f, "提示"),
        SfxAssetKeys.SFX_SUCCESS to Profile(80, Wave.TONE, 392, 0.22f, "提示"),
        SfxAssetKeys.SFX_ERROR to Profile(30, Wave.TONE, 180, 0.22f, "提示"),
        SfxAssetKeys.SFX_DELETE to Profile(40, Wave.NOISE, 0, 0.20f, "提示"),
        SfxAssetKeys.SFX_BATTLE_CLASH to Profile(120, Wave.NOISE, 0, 0.28f, "提示"),
        SfxAssetKeys.SFX_RIVER_CROSS to Profile(50, Wave.TONE, 900, 0.16f, "提示"),
    )

    /** 按键取合成参数；未登记键返回 null，由调用面走静默 no-op 降级。 */
    fun profileFor(assetKey: String): Profile? = PROFILES[assetKey]
}
