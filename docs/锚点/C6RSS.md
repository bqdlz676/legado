# 锚点卡 · C6 RSS 贴皮迁移（`ui/rss` 全家 + `ui/main/rss`，13 界面）

> 任务来源：`docs/问题清单.md:97` C6 行「RSS，13」；判据口径 `docs/贴皮残留清单.md:34-35,48`（rss/article 3、rss/favorites 3、rss/source/* 4、rss/read 1、rss/subscription 1 + main/rss 1）。
> 旧栈口径：`docs/问题清单.md:234-239`（H1 布局 XML / H2 菜单 / H3 旧 Activity / H4 旧 DialogFragment / H5 RecyclerView·setContentView·findViewById / H6 ViewBinding·appcompat·Material）；禁色口径 `docs/问题清单.md:248-250`。
> 文件域：`app/src/main/java/io/legado/app/ui/rss/**`、`app/src/main/java/io/legado/app/ui/main/rss/**`；本卡与 `docs/修复-C6-RSS.md`。
> 红线：只改 RSS 所属包及其调用点；禁本地编译（gradlew/gradle/kotlinc/javac）；禁删测试、禁改断言恒真；旧栈只减不增；DB/DAO/网络抓取/规则解析/偏好存取/model 与各 VM 逻辑原样保留。

## 一、逐字引文（文件::符号，全路径）

- `app/src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesDialog.kt:44`：`class RssFavoritesDialog() : DialogFragment()`；收藏条目编辑弹窗 Compose 自绘壳，构造口径 `(rssArticle: RssArticle)` / `(rssStar: RssStar)` 不变。
- `app/src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesDialog.kt:92`：`val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)`；宿主回调解析口径保留。
- `app/src/main/java/io/legado/app/ui/rss/favorites/RssFavoritesDialog.kt:94`：`interface Callback { fun updateFavorite(title: String?, group: String?); fun deleteFavorite() }`；回调契约不变，`VideoPlayerActivity` / `ReadRssActivity` 调用点不破。
- `app/src/main/java/io/legado/app/ui/rss/source/manage/GroupManageDialog.kt:55`：`class GroupManageDialog : DialogFragment()`；订阅源分组管理弹窗 Compose 自绘壳，类名与 `activityViewModels` 注入口径保留，`RssSourceActivity` 调用点不破。
- `app/src/main/java/io/legado/app/ui/rss/source/manage/GroupManageDialog.kt:57`：`private val viewModel: RssSourceViewModel by activityViewModels()`；分组增改删落库仍归既有 VM：`addGroup(group)` / `upGroup(oldGroup, newGroup?)` / `delGroup(group)`。

## 二、机械判据（全部可被 grep / 实跑命中）

1. 本单两件改壳内无视图绑定类名：`grep -nE '\w+Binding'` 仅命中注释文字，无 `import …databinding…` 与 `*Binding` 类型引用。
2. 本单两件改壳内无 appcompat / Material 引用：`grep -nE 'appcompat|com.google.android.material'` 零命中。
3. 本单两件改壳内无旧 Adapter / ViewHolder / XML 布局 / 菜单：`grep -nE 'RecyclerAdapter|ItemViewHolder|R\.layout\.|R\.menu\.'` 零命中。
4. 色号 / 梯度：两件新 `.kt` 内 `#000000/#FFFFFF` 系 hex 与 `gradient` 零命中；颜色只取 `ComponentTokens`。
5. 预检：`python3 data_scripts/kotlin-syntax-lint.py` 对两件改壳 PASS（括号配平 / 条件尾逗号）。
6. 改动面：`git -c core.quotepath=false status --porcelain` 生产件仅落在上述两件 RSS 弹窗；未改 `data_scripts/**`，未删/改任何测试。

## 三、口径与取舍

- 复用边界：DAO 流、VM 既有方法、`RssSource` / `RssStar` / `RuleSub` 等实体、阅读记录与抓取解析逻辑原样保留；只换视图编排层。
- 缺口（本单未移植，逐条登记，不静默砍功能）：main/rss 订阅列表、article 文章列表四适配器族、排序分页壳、阅读记录弹窗、favorites 宿主与条目列表、read WebView 阅读壳、source/debug 调试壳、source/edit 规则编辑壳、source/manage 源管理壳、subscription 规则订阅壳——被既有单测源码片段 / XML 视图树 / androidTest Scenario 类型断言锁定，或耦合 CodeView / Glide / WebView / 拖拽选择排序体系；详见 `docs/修复-C6-RSS.md` §六 G1–G11。
- 测试迁移口径：本单未改动任何测试文件；被锁旧件保留原样，断言语义不变。后续批次把测试从旧 View/Adapter 实现指向新 Compose 实现时，须逐条登记「旧测试→新测试→断言语义是否不变」，禁止把断言迁松或改恒真。
- 观感与编译真值不在本环境：未本地编译、未真机看效果；类型咬合 / 组合期行为 / 视觉质感待云端 CI 与真机判定，本单不自评验收通过。
