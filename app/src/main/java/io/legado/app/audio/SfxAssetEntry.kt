package io.legado.app.audio

/**
 * D27 音效资产登记状态（对齐 D26 `BgmAssetStatus` 同族口径）。
 *
 * [PLACEHOLDER]：占位条目，真实素材未入库，非 CC0 成品资产，不计入授权成品计数
 * （docs/路线-D27-全App音效.md:171）。
 * [PENDING_ASSET]：真实素材已立项、待落档入库；本批全部为 [PLACEHOLDER]。
 */
enum class SfxAssetStatus {
    PLACEHOLDER,
    PENDING_ASSET,
}

/**
 * 单条音效资产登记条目（机读清单条目；字段面对齐 D26 `BgmAssetEntry`）。
 *
 * 字段对照 docs/路线-D27-全App音效.md:65 至 :80 触发点表：
 * 触发点 / 音效描述 / 目标时长 / 入库文件名 / 来源表条目号 / 状态位。
 * 占位期 [fileName] 与 [sourceTableEntry] 为 null。
 *
 * @property assetKey 资产键位，取值见 [SfxAssetKeys]；键名唯一事实源在键位常量，本条目只引用不另造。
 * @property triggerPoint 触发点（交互），逐字取自切片-23 触发点表。
 * @property soundLabel 音效描述，逐字取自切片-23 音效列；不在此自编曲名。
 * @property durationLabel 目标时长标签，逐字取自切片-23 时长列；不在此换算秒数求和。
 * @property silent 是否明确无声项（气泡消失 / 放大镜消失）；true 时不挂播放资产，`play` 安全 no-op。
 * @property fileName 入库文件名；占位期 null，真实资产入库前回填。
 * @property sourceTableEntry 共用 CC0 来源表条目号；来源表本体待建（docs/路线-D27-全App音效.md:292 同族口径）。
 * @property status 占位 / 待入库状态位。
 * @property countedInLicenseLedger 是否计入 CC0 成品资产计数；占位条目恒为 false。
 */
data class SfxAssetEntry(
    val assetKey: String,
    val triggerPoint: String,
    val soundLabel: String,
    val durationLabel: String,
    val silent: Boolean,
    val fileName: String?,
    val sourceTableEntry: String?,
    val status: SfxAssetStatus,
    val countedInLicenseLedger: Boolean,
) {
    /** 是否缺真实资产的占位条目：状态占位或入库文件名未落档。 */
    val isPlaceholder: Boolean
        get() = status == SfxAssetStatus.PLACEHOLDER || fileName == null
}
