package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShelfGroupPolicy] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把既有公开入口尚未被 [ShelfGroupPolicyTest]
 * 钉死的分支逐条补钉：每条断言注释标注被 pin 的源码文件与行号；阈值沿用既有实现，不新增口径。
 *
 * 〔与既有测试分工〕状态 / 作者 / 标签 / 平铺主路径、歧义、合并、截断、超 500 拒收、脏进度、
 * 折叠铺平、确定性等已由 [ShelfGroupPolicyTest] 覆盖；本件只补：字符串别名映射、组键 / 展示名、
 * 上限等值放行、标签长度等值放行、偏好键留白修剪、进度越上界、多脏值同拒、未知键折叠。
 */
class ShelfGroupPolicyPinContractTest {

    private fun entry(
        id: String,
        title: String = id,
        author: String = "作者$id",
        progress: Float = 0f,
        tags: List<String> = emptyList(),
    ) = ShelfBookEntry(
        id = id,
        title = title,
        author = author,
        lastReadTime = 0L,
        addedTime = 0L,
        series = null,
        tags = tags,
        progress = progress,
        isNew = false,
    )

    /** 取常态成功分支；非 [ShelfGroupResult.Grouped] 直接断言失败。 */
    private fun asGrouped(result: ShelfGroupResult): ShelfGroupResult.Grouped =
        when (result) {
            is ShelfGroupResult.Grouped -> result
            else -> error("期望 Grouped 分支，实际：${result::class.simpleName}")
        }

    /** 取拒收分支；非 [ShelfGroupResult.Rejected] 直接断言失败。 */
    private fun asRejected(result: ShelfGroupResult): ShelfGroupResult.Rejected =
        when (result) {
            is ShelfGroupResult.Rejected -> result
            else -> error("期望 Rejected 分支，实际：${result::class.simpleName}")
        }

    // ---- 字符串偏好别名映射 ----

    /** 字符串偏好键经归一映射到四维度；别名命中后走对应枚举分支，不落未分组。 */
    @Test
    fun pin_stringPreferenceAliasesRouteToBasis() {
        // ShelfGroupPolicy.kt:283 raw.trim().lowercase() 后查表
        // ShelfGroupPolicy.kt:284 "status"/"状态"/"在读"/"未读"/"已读完" → STATUS
        val status = asGrouped(
            ShelfGroupPolicy.group(listOf(entry("r", progress = 0.5f)), "状态")
        )
        assertEquals(ShelfGroupLabel.Reading, status.groups.single().label)

        // ShelfGroupPolicy.kt:285 "author"/"作者" → AUTHOR
        val author = asGrouped(
            ShelfGroupPolicy.group(
                listOf(entry("a", author = "司马迁"), entry("b", author = "司马迁")),
                "作者",
            )
        )
        assertTrue(author.groups.single().label is ShelfGroupLabel.Author)

        // ShelfGroupPolicy.kt:286 "tag"/"标签"/"自定义标签" → TAG
        val tag = asGrouped(
            ShelfGroupPolicy.group(listOf(entry("a", tags = listOf("诗词"))), "标签")
        )
        assertTrue(tag.groups.single().label is ShelfGroupLabel.Tag)

        // ShelfGroupPolicy.kt:287 "none"/"无分组"/"平铺"/"全部" → NONE
        val none = asGrouped(
            ShelfGroupPolicy.group(listOf(entry("a"), entry("b")), "无分组")
        )
        assertEquals(ShelfGroupLabel.Flat, none.groups.single().label)
    }

    // ---- 组键确定性生成 ----

    /** 七类标签的组键逐类钉死；同一标签两次生成的键一致，不含随机序。 */
    @Test
    fun pin_groupKey_deterministicKeysPerLabel() {
        // ShelfGroupPolicy.kt:261-269 groupKey 按标签封闭集合确定性生成
        assertEquals("status:reading", ShelfGroupPolicy.groupKey(ShelfGroupLabel.Reading)) // :262
        assertEquals("status:unread", ShelfGroupPolicy.groupKey(ShelfGroupLabel.Unread)) // :263
        assertEquals("status:finished", ShelfGroupPolicy.groupKey(ShelfGroupLabel.Finished)) // :264
        assertEquals(
            "author:simma",
            ShelfGroupPolicy.groupKey(ShelfGroupLabel.Author("simma", "司马迁")), // :265
        )
        assertEquals(
            "tag:诗词",
            ShelfGroupPolicy.groupKey(ShelfGroupLabel.Tag("诗词")), // :266
        )
        assertEquals("flat", ShelfGroupPolicy.groupKey(ShelfGroupLabel.Flat)) // :267
        assertEquals("ungrouped", ShelfGroupPolicy.groupKey(ShelfGroupLabel.Ungrouped)) // :268
    }

    // ---- 展示名口径 ----

    /** 状态 / 平铺 / 未分组取常量名；作者组取首现原文；标签组取标签原文。 */
    @Test
    fun pin_displayName_labelConstantsAndForms() {
        // ShelfGroupPolicy.kt:272-280 displayName 逐标签分支
        assertEquals(ShelfGroupPolicy.GROUP_READING, ShelfGroupPolicy.displayName(ShelfGroupLabel.Reading)) // :273
        assertEquals(ShelfGroupPolicy.GROUP_UNREAD, ShelfGroupPolicy.displayName(ShelfGroupLabel.Unread)) // :274
        assertEquals(ShelfGroupPolicy.GROUP_FINISHED, ShelfGroupPolicy.displayName(ShelfGroupLabel.Finished)) // :275
        assertEquals(
            "司马迁",
            ShelfGroupPolicy.displayName(ShelfGroupLabel.Author("simma", "司马迁")), // :276
        )
        assertEquals("诗词", ShelfGroupPolicy.displayName(ShelfGroupLabel.Tag("诗词"))) // :277
        assertEquals(ShelfGroupPolicy.GROUP_NONE, ShelfGroupPolicy.displayName(ShelfGroupLabel.Flat)) // :278
        assertEquals(ShelfGroupPolicy.GROUP_UNGROUPED, ShelfGroupPolicy.displayName(ShelfGroupLabel.Ungrouped)) // :279
    }

    // ---- 上限等值放行 ----

    /** 单组条目等于 [ShelfGroupPolicy.MAX_GROUP_SIZE] 不触发拒收；判定为严格大于。 */
    @Test
    fun pin_groupAtMaxGroupSizeAcceptedNotRejected() {
        // ShelfGroupPolicy.kt:453 it.entries.size > MAX_GROUP_SIZE（等值不触发）
        // ShelfGroupPolicy.kt:174 MAX_GROUP_SIZE = 500（沿用既有实现，不新增口径）
        val books = List(ShelfGroupPolicy.MAX_GROUP_SIZE) { i -> entry("b$i") }
        val result = asGrouped(ShelfGroupPolicy.group(books, ShelfGroupBasis.NONE))
        assertEquals(ShelfGroupPolicy.MAX_GROUP_SIZE, result.groups.single().entries.size)
    }

    /** 标签字数等于 [ShelfGroupPolicy.MAX_TAG_LENGTH] 不截断；判定为严格小于等于放行。 */
    @Test
    fun pin_tagAtMaxLengthAcceptedWithoutTruncation() {
        // ShelfGroupPolicy.kt:418 raw.length <= MAX_TAG_LENGTH 原样返回（等值不截断）
        // ShelfGroupPolicy.kt:177 MAX_TAG_LENGTH = 32（沿用既有实现，不新增口径）
        val tag = "唐".repeat(ShelfGroupPolicy.MAX_TAG_LENGTH)
        val result = asGrouped(
            ShelfGroupPolicy.group(listOf(entry("a", tags = listOf(tag))), ShelfGroupBasis.TAG)
        )
        val groupTag = (result.groups.single().label as ShelfGroupLabel.Tag).tag
        assertEquals(tag, groupTag)
        assertTrue(result.traces.none { it is ShelfGroupTrace.TagTruncated })
    }

    // ---- 偏好键留白修剪 ----

    /** 未知偏好键入参首尾留白在留痕记录前被 trim；原始键不带着空白落痕。 */
    @Test
    fun pin_unknownPreferenceKeyRawIsTrimmed() {
        // ShelfGroupPolicy.kt:248 UnknownBasis(preferenceKey.trim(), GROUP_UNGROUPED)
        val result = asGrouped(
            ShelfGroupPolicy.group(listOf(entry("a")), "  random-mode-未知键  ")
        )
        val trace = result.traces.single() as ShelfGroupTrace.UnknownBasis
        assertEquals("random-mode-未知键", trace.rawPreference)
        assertEquals(ShelfGroupPolicy.GROUP_UNGROUPED, trace.fallbackGroup)
    }

    // ---- 进度上界边界 ----

    /** 进度大于 1f 仍落已读完组；脏值只拦负进度，>1 不另立拒收口径。 */
    @Test
    fun pin_progressAboveOneMapsToFinished() {
        // ShelfGroupPolicy.kt:300 book.progress >= 1f → ShelfGroupLabel.Finished
        val result = asGrouped(
            ShelfGroupPolicy.group(listOf(entry("f", progress = 1.5f)), ShelfGroupBasis.STATUS)
        )
        assertEquals(ShelfGroupLabel.Finished, result.groups.single().label)
    }

    // ---- 多脏值同拒 ----

    /** 多条负进度一起被拒收：被拒列表只含脏值条目，干净条目不进 rejected。 */
    @Test
    fun pin_multipleDirtyProgressRejectedTogetherCarriesOnlyDirty() {
        // ShelfGroupPolicy.kt:211 books.filter { it.progress < 0f }
        // ShelfGroupPolicy.kt:213-217 Rejected(rejected = dirty, traces = DirtyProgress)
        val dirtyA = entry("a", progress = -0.1f)
        val dirtyB = entry("b", progress = -0.2f)
        val clean = entry("c", progress = 0.5f)
        val result = asRejected(
            ShelfGroupPolicy.group(listOf(dirtyA, dirtyB, clean), ShelfGroupBasis.STATUS)
        )
        assertEquals(listOf("a", "b"), result.rejected.map { it.id })
        assertEquals(2, result.traces.count { it is ShelfGroupTrace.DirtyProgress })
        assertTrue(result.reason.contains("2"))
    }

    // ---- 未知键折叠态贴附 ----

    /** 未知偏好键回落未分组时，折叠集合命中该组键则贴折叠标记，可见序列不含成员。 */
    @Test
    fun pin_collapsedUnknownBasisGroupCountedAndHidden() {
        // ShelfGroupPolicy.kt:245 group.collapsed = groupKey(Ungrouped) in collapsed
        val collapsed = setOf(ShelfGroupPolicy.groupKey(ShelfGroupLabel.Ungrouped))
        val result = asGrouped(
            ShelfGroupPolicy.group(listOf(entry("a")), "nope-未知", collapsed)
        )
        assertEquals(1, result.collapsedCount)
        assertTrue(result.groups.single().collapsed)
        assertTrue(result.visibleSequence.isEmpty())
    }
}
