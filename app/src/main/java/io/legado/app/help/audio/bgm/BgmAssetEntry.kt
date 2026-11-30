package io.legado.app.help.audio.bgm

/**
 * D26 推演 BGM 资产登记状态。
 *
 * [PLACEHOLDER]：占位条目，真实素材未入库，非 CC0 成品资产，不计入授权成品计数
 * （docs/路线-D26-推演BGM.md:171）。
 * [PENDING_ASSET]：真实素材已立项、待落档入库；批 1 清单五段均为 [PLACEHOLDER]。
 */
enum class BgmAssetStatus {
    PLACEHOLDER,
    PENDING_ASSET,
}

/**
 * 单段 BGM 资产登记条目（机读清单条目）。
 *
 * 字段对齐 docs/路线-D26-推演BGM.md:137 与 docs/路线-D26-推演BGM.md:172：
 * 片段键 / 用途阶段 / 目标乐器 / 来源采样计划 / 授权类型 / 目标时长 /
 * 入库文件名 / 来源表条目号 / 状态位。占位期 [fileName] 与 [sourceTableEntry] 为 null。
 *
 * @property assetKey 资产键位，取值见 [BgmAssetKeys]；键名唯一事实源在键位常量，本条目只引用不另造。
 * @property usagePhases 该片段承担的推演阶段（docs/落文-规格切片/切片-22-推演BGM.md:17 至 :21）。
 * @property intendedInstrument 目标乐器 / 音色，逐字取自阶段配乐表，禁自编曲名。
 * @property sourcePlan 来源采样计划，逐字取自音源表（docs/落文-规格切片/切片-22-推演BGM.md:39 至 :43）。
 * @property licenseType 授权类型；占位期为待登记说明，真实授权链入库前不可验。
 * @property targetDurationLabel 目标时长标签，逐字取自阶段表时长列；不在此换算秒数求和（总时长 <60s 待真实资产核验）。
 * @property fileName 入库文件名；占位期 null，真实资产入库前回填。
 * @property sourceTableEntry 共用 CC0 来源表条目号；来源表本体待建（docs/路线-D26-推演BGM.md:292）。
 * @property status 占位 / 待入库状态位。
 * @property countedInLicenseLedger 是否计入 CC0 成品资产计数；占位条目恒为 false。
 */
data class BgmAssetEntry(
    val assetKey: String,
    val usagePhases: List<BgmPhase>,
    val intendedInstrument: String,
    val sourcePlan: String,
    val licenseType: String,
    val targetDurationLabel: String,
    val fileName: String?,
    val sourceTableEntry: String?,
    val status: BgmAssetStatus,
    val countedInLicenseLedger: Boolean,
) {
    /** 是否缺真实资产的占位条目：状态占位或入库文件名未落档。 */
    val isPlaceholder: Boolean
        get() = status == BgmAssetStatus.PLACEHOLDER || fileName == null
}
