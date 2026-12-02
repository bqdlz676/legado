package io.legado.app.core.backup

import io.legado.app.core.backup.BackupRestoreArbiter.BackupDataKind
import io.legado.app.core.backup.BackupRestoreArbiter.BackupPackageMeta
import io.legado.app.core.backup.BackupRestoreArbiter.BackupSegmentMeta
import io.legado.app.core.backup.BackupRestoreArbiter.EncryptionTier
import io.legado.app.core.backup.BackupRestoreArbiter.RestoreGrade
import io.legado.app.core.backup.BackupRestoreArbiter.RestoreVerdict
import io.legado.app.core.backup.BackupRestoreArbiter.SegmentState
import io.legado.app.core.backup.BackupRestoreArbiter.VersionBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BackupRestoreArbiter] 恢复前校验与版本兼容裁决单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件 KDoc 口径：版本高于上限拒绝试读；低于下限逐版迁移不跳版；校验失败片
 * 计入影响范围不静默跳过；核心类别受损不可部分恢复；加密档位未知数据不足；覆盖现有数据
 * 必须快照 + 用户确认。每条用例标注「改坏哪条生产规则会让它红」。
 */
class BackupRestoreArbiterTest {

    private val bounds = VersionBounds(minSupported = 2, maxSupported = 4)
    private const val NOW = 2_000L

    /** 夹具快捷分片：默认到齐、100 字节、带校验值。 */
    private fun seg(
        no: Int,
        state: SegmentState = SegmentState.PRESENT,
        bytes: Long = 100L,
        kinds: List<BackupDataKind> = emptyList(),
    ) = BackupSegmentMeta(
        segmentNo = no,
        byteSize = bytes,
        checksum = "checksum-$no",
        state = state,
        kinds = kinds,
    )

    /** 夹具快捷包：默认格式版本 3、已到齐两片、未加密、生成时间早于当前时刻。 */
    private fun meta(
        version: Int = 3,
        segments: List<BackupSegmentMeta>,
        encrypted: Boolean = false,
        tier: EncryptionTier? = null,
        appVersion: String = "1.0.0",
        generatedAt: Long = 1_000L,
    ) = BackupPackageMeta(
        formatVersion = version,
        appVersion = appVersion,
        segments = segments,
        generatedAtMillis = generatedAt,
        encrypted = encrypted,
        encryptionTier = tier,
    )

    /** 默认可恢复夹具：片 1 承载书库与进度，片 2 承载章节书签批注。 */
    private fun intactSegments(): List<BackupSegmentMeta> = listOf(
        seg(1, kinds = listOf(BackupDataKind.Book, BackupDataKind.Progress)),
        seg(2, kinds = listOf(BackupDataKind.Chapter, BackupDataKind.Bookmark, BackupDataKind.Annotation)),
    )

    private fun arbitrate(
        m: BackupPackageMeta,
        existing: Boolean = false,
        b: VersionBounds = bounds,
    ) = BackupRestoreArbiter.arbitrate(m, b, hasExistingLocalData = existing, nowMillis = NOW)

    @Test
    fun `版本区间内全片完好落直读且可恢复`() {
        val verdict = arbitrate(meta(segments = intactSegments()))
        assertEquals(RestoreVerdict.Recoverable::class.java, verdict::class.java)
        assertEquals(RestoreGrade.DIRECT_READ, verdict.grade)
        assertTrue(verdict.migrationSteps.isEmpty())
        assertFalse(verdict.requireSnapshot)
        assertFalse(verdict.requireUserConfirmation)
    }

    @Test
    fun `版本低于下限落迁移后读且迁移链逐版不跳版`() {
        val verdict = arbitrate(meta(version = 1, segments = intactSegments()))
        assertEquals(RestoreGrade.MIGRATED_READ, verdict.grade)
        assertEquals(1, verdict.migrationSteps.size)
        assertEquals(1, verdict.migrationSteps.first().fromVersion)
        assertEquals(2, verdict.migrationSteps.first().toVersion)
        assertFalse(verdict.migrationSteps.first().reversible)
    }

    @Test
    fun `版本低于下限多步迁移链连续递进`() {
        val wide = VersionBounds(minSupported = 3, maxSupported = 5)
        val verdict = arbitrate(meta(version = 1, segments = intactSegments()), b = wide)
        assertEquals(RestoreGrade.MIGRATED_READ, verdict.grade)
        assertEquals(2, verdict.migrationSteps.size)
        assertEquals(1, verdict.migrationSteps[0].fromVersion)
        assertEquals(2, verdict.migrationSteps[0].toVersion)
        assertEquals(2, verdict.migrationSteps[1].fromVersion)
        assertEquals(3, verdict.migrationSteps[1].toVersion)
    }

    @Test
    fun `版本高于上限落不可受理拒绝试读`() {
        val verdict = arbitrate(meta(version = 5, segments = intactSegments()))
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
        assertEquals(RestoreGrade.REJECTED, verdict.grade)
        assertTrue(verdict.migrationSteps.isEmpty())
    }

    @Test
    fun `格式版本为零落不可受理`() {
        val verdict = arbitrate(meta(version = 0, segments = intactSegments()))
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
        assertEquals(RestoreGrade.REJECTED, verdict.grade)
    }

    @Test
    fun `格式版本为负落不可受理`() {
        val verdict = arbitrate(meta(version = -2, segments = intactSegments()))
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
    }

    @Test
    fun `格式版本极大落不可受理`() {
        val verdict = arbitrate(meta(version = Int.MAX_VALUE, segments = intactSegments()))
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
    }

    @Test
    fun `版本区间为空落不可受理`() {
        val bad = VersionBounds(minSupported = 5, maxSupported = 2)
        val verdict = arbitrate(meta(segments = intactSegments()), b = bad)
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
        assertEquals(RestoreGrade.REJECTED, verdict.grade)
    }

    @Test
    fun `空分片清单落数据不足`() {
        val verdict = arbitrate(meta(segments = emptyList()))
        assertEquals(RestoreVerdict.InsufficientData::class.java, verdict::class.java)
        assertEquals(RestoreGrade.REJECTED, verdict.grade)
    }

    @Test
    fun `加密包档位未知落数据不足`() {
        val verdict = arbitrate(
            meta(segments = intactSegments(), encrypted = true, tier = null),
        )
        assertEquals(RestoreVerdict.InsufficientData::class.java, verdict::class.java)
    }

    @Test
    fun `加密包档位已知不判数据不足`() {
        val verdict = arbitrate(
            meta(segments = intactSegments(), encrypted = true, tier = EncryptionTier.STRONG),
        )
        assertEquals(RestoreVerdict.Recoverable::class.java, verdict::class.java)
        assertEquals(RestoreGrade.DIRECT_READ, verdict.grade)
    }

    @Test
    fun `未加密包档位未知不判数据不足`() {
        val verdict = arbitrate(meta(segments = intactSegments(), encrypted = false, tier = null))
        assertEquals(RestoreVerdict.Recoverable::class.java, verdict::class.java)
    }

    @Test
    fun `生成时间在未来落数据不足`() {
        val verdict = arbitrate(meta(segments = intactSegments(), generatedAt = 3_000L))
        assertEquals(RestoreVerdict.InsufficientData::class.java, verdict::class.java)
    }

    @Test
    fun `同片号重复落不可受理`() {
        val duplicated = listOf(seg(1), seg(1, kinds = listOf(BackupDataKind.Bookmark)))
        val verdict = arbitrate(meta(segments = duplicated))
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
    }

    @Test
    fun `片号非正落不可受理`() {
        val bad = listOf(seg(0))
        val verdict = arbitrate(meta(segments = bad))
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
    }

    @Test
    fun `分片字节量为负落不可受理`() {
        val bad = listOf(seg(1, bytes = -1L, kinds = listOf(BackupDataKind.Book)))
        val verdict = arbitrate(meta(segments = bad))
        assertEquals(RestoreVerdict.NotAcceptable::class.java, verdict::class.java)
    }

    @Test
    fun `非核心片缺失落部分恢复且列出缺口`() {
        val segments = listOf(
            seg(1, kinds = listOf(BackupDataKind.Book, BackupDataKind.Progress)),
            seg(2, state = SegmentState.MISSING, kinds = listOf(BackupDataKind.Bookmark, BackupDataKind.Annotation)),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(RestoreVerdict.Recoverable::class.java, verdict::class.java)
        assertEquals(RestoreGrade.PARTIAL_RESTORE, verdict.grade)
        assertEquals(listOf(2), verdict.scope.missingSegmentNos)
        assertEquals(listOf(BackupDataKind.Bookmark, BackupDataKind.Annotation), verdict.scope.incompleteKinds)
        assertTrue(verdict.scope.coreIntact)
    }

    @Test
    fun `书库片缺失落不可恢复`() {
        val segments = listOf(
            seg(1, state = SegmentState.MISSING, kinds = listOf(BackupDataKind.Book)),
            seg(2, kinds = listOf(BackupDataKind.Progress)),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(RestoreVerdict.Unrecoverable::class.java, verdict::class.java)
        assertEquals(RestoreGrade.REJECTED, verdict.grade)
        assertFalse(verdict.scope.coreIntact)
    }

    @Test
    fun `进度片校验失败落不可恢复`() {
        val segments = listOf(
            seg(1, kinds = listOf(BackupDataKind.Book)),
            seg(2, state = SegmentState.CHECKSUM_FAILED, kinds = listOf(BackupDataKind.Progress)),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(RestoreVerdict.Unrecoverable::class.java, verdict::class.java)
        assertEquals(listOf(2), verdict.scope.failedSegmentNos)
    }

    @Test
    fun `校验失败片计入失败清单不静默跳过`() {
        val segments = listOf(
            seg(1, kinds = listOf(BackupDataKind.Book, BackupDataKind.Progress)),
            seg(2, state = SegmentState.CHECKSUM_FAILED, kinds = listOf(BackupDataKind.Bookmark)),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(listOf(2), verdict.scope.failedSegmentNos)
        assertTrue(verdict.notes.any { it.contains("校验失败片") })
    }

    @Test
    fun `全部片缺失且类别未知收口不可恢复`() {
        val segments = listOf(
            seg(1, state = SegmentState.MISSING),
            seg(2, state = SegmentState.MISSING),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(RestoreVerdict.Unrecoverable::class.java, verdict::class.java)
        assertFalse(verdict.scope.coreIntact)
    }

    @Test
    fun `零字节片列入零字节缺口`() {
        val segments = listOf(
            seg(1, bytes = 0L, kinds = listOf(BackupDataKind.Book, BackupDataKind.Progress)),
            seg(2, kinds = listOf(BackupDataKind.Bookmark)),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(RestoreGrade.PARTIAL_RESTORE, verdict.grade)
        assertEquals(listOf(1), verdict.scope.zeroByteSegmentNos)
    }

    @Test
    fun `本地已有数据落需确认并要求快照`() {
        val verdict = arbitrate(meta(segments = intactSegments()), existing = true)
        assertEquals(RestoreVerdict.NeedsConfirmation::class.java, verdict::class.java)
        assertTrue(verdict.requireSnapshot)
        assertTrue(verdict.requireUserConfirmation)
    }

    @Test
    fun `迁移链叠加本地数据时要求快照`() {
        val verdict = arbitrate(meta(version = 1, segments = intactSegments()), existing = true)
        assertEquals(RestoreVerdict.NeedsConfirmation::class.java, verdict::class.java)
        assertTrue(verdict.requireSnapshot)
        assertTrue(verdict.requireUserConfirmation)
        assertEquals(1, verdict.migrationSteps.size)
    }

    @Test
    fun `单分片完好落直读`() {
        val single = listOf(seg(1, kinds = listOf(BackupDataKind.Book, BackupDataKind.Progress)))
        val verdict = arbitrate(meta(segments = single))
        assertEquals(RestoreGrade.DIRECT_READ, verdict.grade)
        assertTrue(verdict.scope.missingSegmentNos.isEmpty())
    }

    @Test
    fun `受损类别并集去重按枚举顺序`() {
        val segments = listOf(
            seg(1, state = SegmentState.MISSING, kinds = listOf(BackupDataKind.Bookmark, BackupDataKind.Chapter)),
            seg(2, state = SegmentState.MISSING, kinds = listOf(BackupDataKind.Chapter, BackupDataKind.Annotation)),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(
            listOf(BackupDataKind.Chapter, BackupDataKind.Bookmark, BackupDataKind.Annotation),
            verdict.scope.incompleteKinds,
        )
    }

    @Test
    fun `部分恢复叠加本地数据落需确认`() {
        val segments = listOf(
            seg(1, kinds = listOf(BackupDataKind.Book, BackupDataKind.Progress)),
            seg(2, state = SegmentState.MISSING, kinds = listOf(BackupDataKind.Bookmark)),
        )
        val verdict = arbitrate(meta(segments = segments), existing = true)
        assertEquals(RestoreVerdict.NeedsConfirmation::class.java, verdict::class.java)
        assertEquals(RestoreGrade.PARTIAL_RESTORE, verdict.grade)
        assertTrue(verdict.requireSnapshot)
    }

    @Test
    fun `全部片校验失败落不可恢复`() {
        val segments = listOf(
            seg(1, state = SegmentState.CHECKSUM_FAILED, kinds = listOf(BackupDataKind.Book)),
            seg(2, state = SegmentState.CHECKSUM_FAILED, kinds = listOf(BackupDataKind.Progress)),
        )
        val verdict = arbitrate(meta(segments = segments))
        assertEquals(RestoreVerdict.Unrecoverable::class.java, verdict::class.java)
        assertEquals(listOf(1, 2), verdict.scope.failedSegmentNos)
    }

    @Test
    fun `不可恢复结论不带用户确认要求`() {
        val segments = listOf(
            seg(1, state = SegmentState.MISSING, kinds = listOf(BackupDataKind.Book)),
            seg(2, kinds = listOf(BackupDataKind.Progress)),
        )
        val verdict = arbitrate(meta(segments = segments), existing = true)
        assertEquals(RestoreVerdict.Unrecoverable::class.java, verdict::class.java)
        assertFalse(verdict.requireSnapshot)
        assertFalse(verdict.requireUserConfirmation)
    }

    @Test
    fun `App 版本串回写留痕进备注`() {
        val verdict = arbitrate(meta(segments = intactSegments(), appVersion = "2.3.7-rc1"))
        assertTrue(verdict.notes.any { it.contains("2.3.7-rc1") })
    }

    @Test
    fun `未加密包带档位不判数据不足`() {
        val verdict = arbitrate(
            meta(segments = intactSegments(), encrypted = false, tier = EncryptionTier.NONE),
        )
        assertEquals(RestoreVerdict.Recoverable::class.java, verdict::class.java)
    }
}
