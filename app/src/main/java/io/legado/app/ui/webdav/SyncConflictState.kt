package io.legado.app.ui.webdav

/**
 * 落文 · WebDAV 同步冲突三态判定与合并方向：三方（本地 / 远端 / 基线）条目镜像、sealed 结论族、
 * 合并方向枚举与集中阈值。纯 Kotlin 纯规则内核：不读系统时钟、不碰网络、不引平台类型。
 *
 * 为什么存在：既有 WebDAV 链路（`lib/webdav/WebDav`、`help/AppWebDav`、`model/remote/RemoteBookWebDav`）
 * 只做传输与单向 `lastModify <= syncTime` 比较，没有基线三方参照、没有「双方皆改」冲突态、没有
 * 删除-改动对峙判定，也没有时钟偏差容忍带；本件把每个出口钉成 sealed 分支，消费方按态穷尽，
 * 禁 `null` 兜底、禁静默降级、禁默认值兜底。
 *
 * 〔语义边界 · 六类输入口径，逐条写进类型〕
 *  1. 时间戳为零 / 负：存在侧携带 `modifiedAt <= 0` → [SyncConflictState.InvalidTimestamp]，
 *     带侧身份与原值交上层提示，不按「未改」静默放过。
 *  2. 时间戳相同：两侧时刻相等（含带内并列）视为同时刻；未改侧并列归 [SyncConflictState.UpToDate]，
 *     双方皆改且时刻并列仍入 [SyncConflictState.BothModified]，不凭毫秒抖动替选方向。
 *  3. 时钟偏差在容忍带内：两侧时刻差绝对值 ≤ [SyncConflictLimits.CLOCK_SKEW_TOLERANCE_MS]
 *     即视为同时刻；带外才允许按时间先后走单向同步。
 *  4. 三方缺失：基线缺失 → [SyncConflictState.MissingBaseline]，无参照不做三方比对，不按新条目
 *     单向兜底；本地 / 远端缺失视为「该侧已删」，走删除确定序分支。
 *  5. 远端条目被删而本地有改（或镜像的本地删而远端改）→ [SyncConflictState.EditDeleteConflict]，
 *     方向 [SyncMergeDirection.MANUAL]，判定器只标注对峙两侧，不替选保留谁。
 *  6. 双方皆删 → [SyncConflictState.BothDeleted]，方向 [SyncMergeDirection.NONE]，双侧无副本可同步。
 *
 * 〔分域边界〕本件与 [SyncConflictJudger] 只做冲突态与合并方向的数值判定：不发起上传 / 下载 /
 * 删除等传输动作，不读写存储，不解析网络响应。传输归 `app/lib/webdav` 与 `app/help/AppWebDav`；
 * 备份包分卷归 `app/ui/backup`（`BackupShardState` / `BackupShardPlanner`）；文件列表多键排序归
 * `app/ui/file`（`FileSortPlanner`）；设置项互斥联动归 `app/ui/config`（`SettingRuleResolver`）。
 * 本件不引用上述任一域的符号。
 *
 * 〔纯度承诺〕不 import `android.*` / `androidx.*`；同包 `io.legado.app.ui.webdav` 内类型直接引用，
 * 不跨包引平台 API；时间与基线均由入参传入，判定器内部不取 `System.currentTimeMillis()`。
 */

/**
 * 同步一侧的条目镜像：只承载判定所需的存在性与最后修改时刻（epoch ms）。
 *
 * @property exists 该侧是否存在条目；`false` 表示该侧已删，[modifiedAt] 记 0 哨兵、不参与时刻比较
 * @property modifiedAt 最后修改时刻（epoch ms）；存在侧必须 > 0，零 / 负由判定器落拒绝态
 */
data class SyncEndpoint(
    val exists: Boolean,
    val modifiedAt: Long,
)

/**
 * 合并方向：判定结论携带的确定去向。[MANUAL] 表示需人工介入合并，判定器不替选内容、不执行覆盖。
 */
enum class SyncMergeDirection {

    /** 无动作：双方相对基线一致，或双方皆删。 */
    NONE,

    /** 本地覆盖远端：本地相对基线有改，远端未改；由接线层执行本地 → 远端上传。 */
    LOCAL_TO_REMOTE,

    /** 远端覆盖本地：远端相对基线有改，本地未改；由接线层执行远端 → 本地拉取。 */
    REMOTE_TO_LOCAL,

    /** 人工介入：双方皆改、或删除-改动对峙；判定器只标注，不选内容、不自动覆盖。 */
    MANUAL,
}

/**
 * 判定链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object SyncConflictLimits {

    /**
     * 时钟偏差容忍带（ms，含边界）：两侧时刻差绝对值 ≤ 本值即视为同时刻。
     *
     * 兜底说明：仓内既有件无 WebDAV 时钟偏差规格锚点——`core/host/SheetHostContract.kt:94` 的
     * 0.15f 为半屏关闭占比阈值、`:98` 的 600f 为下甩速度阈值（px/s），均与时间偏差无关，不可借用。
     * 取值 2_000ms：WebDAV PROPFIND 返回的 `lastModify` 为秒级精度，两端设备时钟漂移与秒级舍入
     * 合计通常落在 2s 内；带内并列不再凭毫秒抖动选边，带外才允许按时间先后判单向同步。
     */
    const val CLOCK_SKEW_TOLERANCE_MS: Long = 2_000L
}

/**
 * 判定被拒绝 / 对峙归属的一侧身份；拒绝分支与对峙分支随态携带枚举，不靠匹配字符串猜状态。
 */
enum class SyncRejectSide {

    /** 本地侧。 */
    LOCAL,

    /** 远端侧。 */
    REMOTE,

    /** 基线侧（上次同步留存的参照快照）。 */
    BASELINE,
}

/**
 * 同步冲突结论（sealed 族；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 *
 * 每个确定序分支自带 [direction]；冲突态方向为 [SyncMergeDirection.MANUAL]，
 * 拒绝态与无动作态方向为 [SyncMergeDirection.NONE]。
 */
sealed interface SyncConflictState {

    /** 合并方向：接线层按此值决定上传 / 拉取 / 待人工；判定器本身不执行任何方向动作。 */
    val direction: SyncMergeDirection

    /**
     * 一致：本地与远端相对基线均未改，两侧时刻在容忍带内对齐；无合并动作。
     *
     * @property localAt 本地侧时刻（参照用，不回写）
     * @property remoteAt 远端侧时刻（参照用，不回写）
     */
    data class UpToDate(
        val localAt: Long,
        val remoteAt: Long,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.NONE
    }

    /**
     * 本地先行：本地相对基线有改，远端与基线一致；方向 [SyncMergeDirection.LOCAL_TO_REMOTE]。
     *
     * @property localAt 本地侧改后时刻
     * @property remoteAt 远端侧时刻（与基线一致）
     */
    data class LocalModified(
        val localAt: Long,
        val remoteAt: Long,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.LOCAL_TO_REMOTE
    }

    /**
     * 远端先行：远端相对基线有改，本地与基线一致；方向 [SyncMergeDirection.REMOTE_TO_LOCAL]。
     *
     * @property localAt 本地侧时刻（与基线一致）
     * @property remoteAt 远端侧改后时刻
     */
    data class RemoteModified(
        val localAt: Long,
        val remoteAt: Long,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.REMOTE_TO_LOCAL
    }

    /**
     * 双方皆改：两侧相对基线都有改；方向 [SyncMergeDirection.MANUAL]，需人工合并。
     * 时刻在容忍带内并列或带外先后均入此态，先后差随态记录，判定器不选覆盖方。
     *
     * @property localAt 本地侧时刻
     * @property remoteAt 远端侧时刻
     * @property localRemoteGapMs 两侧时刻差绝对值（ms，参照用）
     * @property withinBand 两侧时刻是否落在容忍带内；带内并列不再凭时刻抖动选边
     */
    data class BothModified(
        val localAt: Long,
        val remoteAt: Long,
        val localRemoteGapMs: Long,
        val withinBand: Boolean,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.MANUAL
    }

    /**
     * 远端删除 · 本地未改：远端相对基线删除，本地与基线一致；方向
     * [SyncMergeDirection.REMOTE_TO_LOCAL]，本地副本随远端删除。
     *
     * @property localAt 本地侧时刻（与基线一致）
     */
    data class RemoteDeletedLocalKept(
        val localAt: Long,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.REMOTE_TO_LOCAL
    }

    /**
     * 本地删除 · 远端未改：本地相对基线删除，远端与基线一致；方向
     * [SyncMergeDirection.LOCAL_TO_REMOTE]，远端副本随本地删除。
     *
     * @property remoteAt 远端侧时刻（与基线一致）
     */
    data class LocalDeletedRemoteKept(
        val remoteAt: Long,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.LOCAL_TO_REMOTE
    }

    /**
     * 删除-改动对峙：一侧相对基线已删，另一侧相对基线有改；方向 [SyncMergeDirection.MANUAL]。
     * 典型情形：远端条目被删而本地有改，或镜像的本地被删而远端有改；判定器只标注两侧，不替选保留谁。
     *
     * @property deletedSide 已删的一侧身份
     * @property modifiedSide 有改的一侧身份
     * @property modifiedAt 有改一侧的时刻（参照用）
     */
    data class EditDeleteConflict(
        val deletedSide: SyncRejectSide,
        val modifiedSide: SyncRejectSide,
        val modifiedAt: Long,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.MANUAL
    }

    /**
     * 双方皆删：本地与远端相对基线均不存在；方向 [SyncMergeDirection.NONE]，双侧无副本可同步。
     */
    data object BothDeleted : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.NONE
    }

    /**
     * 非法时间戳：存在侧携带 0 或负时刻；带侧身份与原值交上层提示，不静默按未改处理。
     *
     * @property side 时间戳非法的一侧身份
     * @property actual 非法原值（0 或负数），供上层提示与排查
     */
    data class InvalidTimestamp(
        val side: SyncRejectSide,
        val actual: Long,
    ) : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.NONE
    }

    /**
     * 基线缺失：无三方参照，无法判定相对改动；拒绝出结论，不按「新条目」做单向兜底同步。
     */
    data object MissingBaseline : SyncConflictState {
        override val direction: SyncMergeDirection = SyncMergeDirection.NONE
    }
}
