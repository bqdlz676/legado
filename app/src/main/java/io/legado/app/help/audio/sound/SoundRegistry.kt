package io.legado.app.help.audio.sound

/**
 * 音效资产可观测状态（切片-23:83「资产缺失/解码失败：play 静默 no-op 不崩」）：
 * - [PRESENT]：注册表条目绑定的采样资源在位，可试听 / 可播放；
 * - [MISSING]：条目可发声但资源尚未落地（当前 `res/raw/` 无任何 `ink_*` 采样），
 *   面板显缺失徽标，播放侧静默 no-op，不抛异常；
 * - [SILENT]：规格显式无声项（气泡消失、放大镜消失），不绑定资源、永不发声。
 */
enum class SoundAssetStatus { PRESENT, MISSING, SILENT }

/**
 * 资产解析器契约：资源在位判定从注册表 / 面板层抽离，Android 侧按资源名解析，
 * 单测用假解析器覆盖在位 / 缺失两态，不触碰系统服务。
 */
fun interface SoundAssetResolver {
    /** 资源名（不含扩展名）是否能在 raw 资源表中解析到非 0 资源 id。 */
    fun rawResourceExists(rawName: String): Boolean
}

/**
 * 注册表条目：key / 资产路径 / 音量 / 优先级 / 是否可叠加 / 时长上限 / 无声标记 / 展示文案。
 *
 * 条目口径对齐切片-23 §音效设计表（:15–28）；资产路径取 raw 资源名，落盘路径为
 * `app/src/main/res/raw/<assetPath>.<ext>`。
 */
data class SoundRegistryEntry(
    val eventKey: String,
    val title: String,
    val description: String,
    val assetPath: String?,
    val volume: Float,
    val priority: Int,
    val stackable: Boolean,
    val durationMs: Int,
    val silent: Boolean,
)

/** 注册表条目 + 解析后的资产状态；面板行视图与缺失清单共用同一快照。 */
data class ResolvedSoundEntry(
    val entry: SoundRegistryEntry,
    val status: SoundAssetStatus,
)

/**
 * D27 音效注册表（纯 Kotlin，无 Android 依赖，可在 JVM 单测中直接驱动）。
 *
 * 注册表只持有契约与状态判定；预加载 / 播放收口在 [SoundPlayer] 后端，
 * 面板与设置页只读本对象，不直接持有 SoundPool（切片-23:70 统一调用面）。
 */
object SoundRegistry {

    /** 全量注册表条目；顺序与切片-23 音效表一致。 */
    val entries: List<SoundRegistryEntry> = SoundEffect.entries.map { effect ->
        SoundRegistryEntry(
            eventKey = effect.eventKey,
            title = titleFor(effect),
            description = descriptionFor(effect),
            assetPath = effect.rawResourceName,
            volume = effect.volume,
            priority = effect.priority,
            stackable = effect.stackable,
            durationMs = effect.durationMs,
            silent = effect.silent,
        )
    }

    /** 按 key 反查条目；未登记 key 返回 null（调用方按静默 no-op 处理）。 */
    fun entry(key: String): SoundRegistryEntry? = entries.firstOrNull { it.eventKey == key }

    /** 解析单条目的资产状态；无声项恒为 [SoundAssetStatus.SILENT]，不查资源表。 */
    fun resolveStatus(entry: SoundRegistryEntry, resolver: SoundAssetResolver): SoundAssetStatus = when {
        entry.silent -> SoundAssetStatus.SILENT
        entry.assetPath == null -> SoundAssetStatus.MISSING
        resolver.rawResourceExists(entry.assetPath) -> SoundAssetStatus.PRESENT
        else -> SoundAssetStatus.MISSING
    }

    /** 全量条目 + 状态快照；面板渲染与缺失清单共用。 */
    fun resolveAll(resolver: SoundAssetResolver): List<ResolvedSoundEntry> =
        entries.map { ResolvedSoundEntry(it, resolveStatus(it, resolver)) }

    /** 缺失资产清单（仅可发声但资源未落地的条目；无声项不计入缺失）。 */
    fun missingEntries(resolver: SoundAssetResolver): List<SoundRegistryEntry> =
        resolveAll(resolver).filter { it.status == SoundAssetStatus.MISSING }.map { it.entry }

    /** 显式无声条目（气泡消失 / 放大镜消失）。 */
    fun silentEntries(): List<SoundRegistryEntry> = entries.filter { it.silent }

    private fun titleFor(effect: SoundEffect): String = when (effect) {
        SoundEffect.TAP_BUTTON -> "点按钮 / 图标"
        SoundEffect.PAGE_TURN -> "翻页"
        SoundEffect.BUBBLE_INK -> "气泡墨爆"
        SoundEffect.BUBBLE_DISMISS -> "气泡消失"
        SoundEffect.SHEET_OPEN -> "半屏 Sheet 弹起"
        SoundEffect.SHEET_CLOSE -> "半屏 Sheet 关闭"
        SoundEffect.MAGNIFIER_SHOW -> "长按放大镜出现"
        SoundEffect.MAGNIFIER_HIDE -> "放大镜消失"
        SoundEffect.TAB_SWITCH -> "胶囊 Tab 切换"
        SoundEffect.SUCCESS -> "成功（保存 / 导出完成）"
        SoundEffect.ERROR -> "失败 / 错误"
        SoundEffect.DELETE -> "删除（右滑碎墨）"
        SoundEffect.BATTLE_CLASH -> "推演交战"
        SoundEffect.RIVER_CROSS -> "推演渡口闪光"
    }

    private fun descriptionFor(effect: SoundEffect): String = when (effect) {
        SoundEffect.TAP_BUTTON -> "极短促木鱼单敲 20ms，指尖轻叩桌面，不是机械 click"
        SoundEffect.PAGE_TURN -> "宣纸两层：掀角摩擦 80ms + 落纸闷响 40ms"
        SoundEffect.BUBBLE_INK -> "浓墨落水闷响 60ms + 金粉飞溅细碎响 30ms"
        SoundEffect.BUBBLE_DISMISS -> "规格明确无声，不提"
        SoundEffect.SHEET_OPEN -> "竹简展开轻擦 100ms"
        SoundEffect.SHEET_CLOSE -> "竹简卷回 80ms"
        SoundEffect.MAGNIFIER_SHOW -> "极轻玻璃嗡鸣 50ms"
        SoundEffect.MAGNIFIER_HIDE -> "规格明确无声"
        SoundEffect.TAB_SWITCH -> "短促金石相叩 15ms，两枚铜钱轻碰"
        SoundEffect.SUCCESS -> "极短编钟单音 80ms，玉器轻击"
        SoundEffect.ERROR -> "极短促低音木鱼 30ms，不刺耳"
        SoundEffect.DELETE -> "墨滴碎开细碎声 40ms，跟碎墨动画同步"
        SoundEffect.BATTLE_CLASH -> "大鼓重击 120ms"
        SoundEffect.RIVER_CROSS -> "极轻水波拍岸 50ms"
    }
}
