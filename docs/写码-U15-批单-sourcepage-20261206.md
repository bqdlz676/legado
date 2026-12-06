# U15 书源管理页功能层 · 写码回执（20261206）

范围：`ui2/sourcepage/` state / view / skeleton 三包 12 件 + 3 测试；只新增，未改既有文件，未 git 写，未本地编译，未联网，未引 material3。

## 12 件清单与行数
- state（纯 Kotlin 契约）：SourceUiState(53) 四态 sealed + headline/canRetry；SourceItemUi(44) 条目 + statusText 相对时间；SourceFilterUi(46) 三档枚举 + apply/groupBy；SourceHealthUi(30) 三计数 + text/healthPercent。
- view（Compose）：SourceList(109) LazyColumn 分组头 + 行 + 启用项暖金竖条；SourceRow(128) 状态点 / 名称 / 域名 / 自绘开关；SourceToolbar(158) 搜索框 + 三态胶囊 + 导入书源；SourceDetailSheet(162) 底部抽屉：规则清单 / 检查时间 / 开关 / 测试键。
- skeleton：SourceSkeleton(75) 五行占位呼吸；SourceEmpty(111) 三空因文案 + 重试；SourceError(116) 三失败措辞 + 重试；SourceMotion(53) 抽屉升降 + 状态点闪动 + 回弹弹簧。
- 主代码合计 1085 行；测试 3 件 301 行。

## 四态契约
Loading 载入中（不可重试）；Ready(sources) 就绪，允许空表；Empty(reason) 空态，可重试；Failed(msg) 失败态，可重试。每态实现 headline() 与 canRetry()；失败文案空串兜底「书源载入失败」。

## 过滤与分组规则
- 筛选：Enabled 留 enabled=true；Disabled 留 enabled=false；All 原样返回同一实例；空列表各档皆空，不改原列表。
- 分组：分组名去空白，空白归「未分组」；组名字典序升序落表，组内保原序（稳定排序）；空列表返空 Map。
- 健康度：占比 = 正常 / 总数夹 0..1；全零或全负总数归 0 返回 0f，不出 NaN / 除零；负计数文案按 0 显示。

## 测试条数（org.junit，禁 kotlin.test）
- SourceStateTest 16 条；SourceFilterTest 14 条；SourceHealthTest 12 条；合计 42 条。

## 未验证项
- Compose 渲染、抽屉手感、胶囊 / 开关交互待云端 CI 与真机验证（本地禁跑 gradle/javac/kotlinc）；联网探活、规则落库、导入流程由后续接线层接入，本件只留契约与纯数值口径。

DUP: 无（sourcepage 为新建包，git ls-files 无同名件；旧 `ui/book/source/manage/` 为废弃界面，未触碰）

RECEIPT: U15 | 新建 12 | 测试 42 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U15-批单-sourcepage-20261206.md
