package io.legado.app.ui.menu

/**
 * 阅读换源 / 刷新动作菜单迁移测试（原 5 例已随旧横排通道退役）。
 *
 * 退役背景：旧 ReadBookActivity、ReadMenu.kt 与旧菜单 XML（book_read_source /
 * book_read_change_source / book_read_refresh）随 08fd6668b 整链路删除。新竖排壳 InkMoreMenuSheet /
 * InkReadTopBar 尚未承接换源、刷新三动作（本章 / 之后 / 全部）与对应长按菜单。
 *
 * 已退役用例（原断言 → 旧锁对象 → 新壳无等价物）：
 *  1. `reader source actions use the shared vertical popup menu`
 *     → 旧 ReadMenu 登录 / 付费 / 编辑源 / 禁用源走共享竖排弹窗 item(...)，旧 book_read_source.xml 已移除。
 *  2. `reader long press menus use the shared vertical popup action menu`
 *     → 旧 Activity showChangeSourceMenu/showRefreshMenu 长按弹窗 item(chapter/batchChapter/book、dur/after/all)。
 *  3. `reader source actions preserve dialog inputs and menu dismissal`
 *     → 旧章节/书名换源 runMenuOut → ChangeBookSourceDialog/ChangeChapterSourceDialog(batchMode) 接线。
 *  4. `reader refresh actions preserve review reset and cache behavior`
 *     → 旧 refreshDur/After/All 顺序：resetReviewSummaryState → bookSource 判空 → upContent → 清章 → refreshContent*。
 *  5. `toolbar clicks route through the same reader actions`
 *     → 旧顶栏长按/点击 menu_change_source/menu_refresh 走同一换源/刷新动作，子项菜单不回流。
 *
 * 缺口登记：E-换源 / 刷新 / 菜单路由（刷新三动作编排与评论摘要复位、缓存行为；章节/书名换源接现存
 * ChangeBookSourceDialog/ChangeChapterSourceDialog；动作路由统一到新壳动作桥，旧子项菜单不回流）。
 * 现存换源对话框与共享弹窗件 PopupActionMenu.kt 未删，宿主接线补齐后在新壳动作桥重建 Compose 锚点断言。
 */
class ReadBookPopupActionMigrationTest
