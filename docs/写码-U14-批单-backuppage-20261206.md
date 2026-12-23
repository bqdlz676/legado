# U14 备份与恢复页（state / view / skeleton 三包）· 写码回执（20261206）

范围：`app/src/main/java/io/legado/app/ui2/backuppage/` 三包 12 件主代码 + 3 件 JUnit 测试；只新增，未改旧文件，未 git 写，未本地编译，未联网。无 material3，文字全 `BasicText`，颜色取 `LocalSkin.current.palette`；测试只用 org.junit，未用 kotlin.test。

## 12 件清单与行数
- state（纯 Kotlin，可单测）：BackupUiState(49) 四态 sealed + headline/canRetry；BackupScopeUi(50) 六开关 + selectedCount + estimateText；RestorePreviewUi(28) 预览四元组 + mismatchWarning；BackupProgressModel(27) 百分比/秒数夹取。
- view（Compose）：BackupScopeList(112) 六项开关行 + 自绘 Toggle；BackupActionCard(110) 主/次钮 + spring 按压；RestorePreviewCard(95) 信息卡 + 暖金警示条；BackupHistoryList(82) 最近三条历史，带体积与时间。
- skeleton（Compose）：BackupSkeleton(77) 六行占位 + 动作条呼吸；BackupEmpty(72) 三文案 + 重试；BackupError(75) 三措辞 + 重试；BackupMotion(36) 进度流动 + 对勾弹簧。
- 主代码合计 813 行；测试 351 行。

## 四态表现
- Idle：范围选择 + 立即备份/从文件恢复两钮；可重试（重新选择范围）。
- Running(stage, percent)：阶段名 + 百分比；运行中禁重试；越界值由 BackupProgressModel 夹取 0..100、eta ≥0。
- Done(report)：摘要（时间/件数/体积）落历史与预览卡；完成态禁重试；report 可空，由空态兜底。
- Failed(msg)：人读错误说明 + 重试；已选范围保留，重试不丢勾选。

## 空态三文案 / 错误三措辞
- Empty：no-backup「还没有备份…」、file-missing「备份文件缺失或已被移动」、scope-empty「请先勾选要备份的范围」。
- Error：storage「存储空间不足…」、checksum「备份校验失败…」、version「备份版本不兼容…」；未知键回退通用文案，不崩。

## 测试条数（org.junit）
- BackupStateTest 19：四态构造、四态 headline 兜底、canRetry 分派、报告字段、progress 百分比负/超界夹取、eta 负夹取、clamped 副本保留 step。
- BackupScopeTest 17：默认四开两关、计数 0/1/4/6、B/KB/MB 进位边界（0、512、1023、1024、1536、1048575、1048576、2MB）、负体积归 0、估算委托、六键名稳定。
- RestorePreviewTest 12：字段暴露、同版本 null、异版本非空且带出两端版本号、两端任一空 null、补丁号不同报警、含「不兼容」、零值回环。
- 合计 48 条，只写未跑。

## 未验证项
- Compose 渲染、真机观感与帧率待云端 CI（本地禁 gradle/javac/kotlinc）；测试断言未实跑，仅静态走查括号/when 穷尽/后缀。
- 备份落盘、目录扫描、文件选择器、恢复执行与版本跨主版本裁决归后续接线层；本层不读盘、不联网、不读系统时钟。
- 体积格式化按 1024 进位整数档；版本比对为字符串严格相等，语义化分段比较留待接线层补充。

DUP: git ls-files backuppage/* 为 0，包内 12 件全新增；类名/函数名全仓无同名主件，无历史包袱需移除。

RECEIPT: U14 | 新建 12 | 测试 48 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U14-批单-backuppage-20261206.md
