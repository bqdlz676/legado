package io.legado.app.ui.main.bookshelf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.isNotShelf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 落文 · 书架分组管理态（X69）。
 *
 * 〔为什么独立成态持有件〕分组 CRUD / 排序 / 移书入组此前散在旧 `ui/book/group` 对话框链；
 * 本件把订阅与写操作收口到书架域 Compose，纯展示屏只认 [BookGroupManageState] 暴露的列表与动作。
 * 数据全部走既有 DAO（`bookGroupDao` / `bookDao`），不新表、不新源。
 *
 * 数据流口径：
 * - 分组：`bookGroupDao.flowAll()` 全量（含系统分组，groupId ≤ 0），按 `order` 升序；
 * - 书卷池：`bookDao.flowAll()` 剔除未入架（`isNotShelf`）条目；组内书数由池内按位与现算，
 *   池刷新即重算，不另发计数查询；
 * - 写操作一律落 `Dispatchers.IO`，Room 既有阻塞 DAO 直调，与旧 `GroupViewModel.execute` 同口径。
 */

/** 分组名校验：[Ok] 通过；[Fail] 携带确定提示文案（空名 / 重名 / 超长）。 */
sealed interface GroupNameCheck {
    data object Ok : GroupNameCheck
    data class Fail(val message: String) : GroupNameCheck
}

/** 分组名规则（与旧 GroupEditDialog 空名口径一致，补齐重名与超长确定行为）。 */
object BookGroupNameRules {

    /** 名称硬上限：超长在输入层即截断，落库名不超过此值。 */
    const val MAX_LEN: Int = 20

    /** 规整：去首尾空白，连续空白压成单空格。 */
    fun normalize(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    /**
     * 校验分组名。
     * @param excludeId 改名时排除自身分组，避免与自己判重；新增传 null。
     */
    fun validate(raw: String, existing: List<BookGroup>, excludeId: Long?): GroupNameCheck {
        val name = normalize(raw)
        if (name.isEmpty()) return GroupNameCheck.Fail("分组名称不能为空")
        if (name.length > MAX_LEN) return GroupNameCheck.Fail("名称最长 $MAX_LEN 字")
        val duplicated = existing.any {
            it.groupId != excludeId && normalize(it.groupName) == name
        }
        if (duplicated) return GroupNameCheck.Fail("已存在同名分组")
        return GroupNameCheck.Ok
    }
}

/** 分组管理屏动作与派生数据持有件；重组时由 [rememberBookGroupManageState] 按真源重建。 */
class BookGroupManageState(
    val groups: List<BookGroup>,
    val pool: List<Book>,
    private val scope: CoroutineScope,
) {

    /** 各组书数：用户分组按位与现算；系统分组（groupId ≤ 0）不参与用户编序，计数记 0。 */
    val counts: Map<Long, Int> = groups.associate { group ->
        group.groupId to if (group.groupId > 0) {
            pool.count { book -> book.group and group.groupId > 0 }
        } else {
            0
        }
    }

    /** 本组书卷（按位与命中）。 */
    fun booksInGroup(groupId: Long): List<Book> =
        pool.filter { it.group and groupId > 0 }

    /** 不在本组的书架书卷（可能在别的用户组）。 */
    fun booksOutside(groupId: Long): List<Book> =
        pool.filter { it.group and groupId == 0L }

    /**
     * 新增分组。
     * @return 校验 / 限额失败的提示文案；null 即已落库待流刷新。
     */
    fun addGroup(raw: String): String? {
        val check = BookGroupNameRules.validate(raw, groups, null)
        if (check is GroupNameCheck.Fail) return check.message
        if (!appDb.bookGroupDao.canAddGroup) return "分组已达上限(63个)"
        val name = BookGroupNameRules.normalize(raw)
        scope.launch(Dispatchers.IO) {
            // 口径沿用旧 GroupViewModel.addGroup：先取未用位，清掉该位上残留书卷，再插入。
            val groupId = appDb.bookGroupDao.getUnusedId()
            val group = BookGroup(
                groupId = groupId,
                groupName = name,
                order = appDb.bookGroupDao.maxOrder + 1,
            )
            appDb.bookGroupDao.getByID(groupId) ?: appDb.bookDao.removeGroup(groupId)
            appDb.bookGroupDao.insert(group)
        }
        return null
    }

    /**
     * 改名。系统分组（groupId ≤ 0）不可改名。
     * @return 失败提示文案；null 即已落库。
     */
    fun renameGroup(groupId: Long, raw: String): String? {
        val target = groups.firstOrNull { it.groupId == groupId } ?: return "分组不存在"
        if (target.groupId <= 0) return "系统分组不可改名"
        val check = BookGroupNameRules.validate(raw, groups, groupId)
        if (check is GroupNameCheck.Fail) return check.message
        val name = BookGroupNameRules.normalize(raw)
        scope.launch(Dispatchers.IO) {
            target.groupName = name
            appDb.bookGroupDao.update(target)
        }
        return null
    }

    /**
     * 删除分组：先删分组行，再把该位从组内书卷身上摘掉（[BookDao.removeGroup] 清位，不删书）。
     * 组内书卷回到未分组，书籍本体、进度、目录一律保留。
     */
    fun deleteGroup(groupId: Long) {
        val target = groups.firstOrNull { it.groupId == groupId } ?: return
        scope.launch(Dispatchers.IO) {
            appDb.bookGroupDao.delete(target)
            appDb.bookDao.removeGroup(groupId)
        }
    }

    /** 上移一位；已在首行或目标为系统分组时不动作。 */
    fun moveUp(groupId: Long) = move(groupId, -1)

    /** 下移一位；已在末行时不动作。 */
    fun moveDown(groupId: Long) = move(groupId, 1)

    private fun move(groupId: Long, delta: Int) {
        val index = groups.indexOfFirst { it.groupId == groupId }
        if (index < 0) return
        val target = index + delta
        if (target < 0 || target >= groups.size) return
        val reordered = groups.toMutableList()
        val item = reordered.removeAt(index)
        reordered.add(target, item)
        scope.launch(Dispatchers.IO) {
            // 口径沿用旧 GroupAdapter.onClearView：全量重排后 order = 序号 + 1，整批 update。
            reordered.forEachIndexed { order, group -> group.order = order + 1 }
            appDb.bookGroupDao.update(*reordered.toTypedArray())
        }
    }

    /** 把所选书卷移入本组（既有位或 DAO：`group | groupId`）。 */
    fun assignBooks(groupId: Long, bookUrls: List<String>) {
        if (bookUrls.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            appDb.bookDao.addGroup(bookUrls, groupId)
        }
    }

    /** 把所选书卷移出本组（清该位；书卷若在其他用户组仍保留其他位）。 */
    fun unassignBooks(groupId: Long, bookUrls: List<String>) {
        if (bookUrls.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val affected = pool
                .filter { it.bookUrl in bookUrls && it.group and groupId > 0 }
                .map { it.copy(group = it.group and groupId.inv()) }
            if (affected.isNotEmpty()) {
                appDb.bookDao.update(*affected.toTypedArray())
            }
        }
    }
}

/**
 * 订阅分组 / 书卷池流，产出 [BookGroupManageState]。
 * 订阅失败落空列表兜底：屏内给空态文案，不崩、不留白。
 */
@Composable
fun rememberBookGroupManageState(): BookGroupManageState {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<BookGroup>>(emptyList()) }
    var pool by remember { mutableStateOf<List<Book>>(emptyList()) }

    LaunchedEffect(Unit) {
        combine(
            appDb.bookGroupDao.flowAll(),
            appDb.bookDao.flowAll(),
        ) { groupList, bookList -> groupList to bookList }
            .flowOn(Dispatchers.Default)
            .catch {
                // 订阅失败落空列表兜底；先留痕再回退，不吞分组/书卷池流异常堆栈。
                AppLog.put("落文分组/书卷池订阅失败，落空列表\n${it.localizedMessage}", it)
                groups = emptyList()
                pool = emptyList()
            }
            .collect { (groupList, bookList) ->
                groups = groupList
                pool = bookList.filterNot { it.isNotShelf }
            }
    }

    return remember(groups, pool, scope) {
        BookGroupManageState(groups, pool, scope)
    }
}
