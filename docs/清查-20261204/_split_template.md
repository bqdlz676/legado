# 三账号并行切分单（2026-12-04，依据《代码清查标准表》v1）

数据源：`origin/wip/q549-q553-20261129 @ 5958efb4b` 快照实测（= 标准表 S/R/G/H 四段编号）。
切分原则只有一条：**按包边界切文件所有权，任一文件在任意时刻只归一个账号**。功能分母尚未建立，本单只切代码侧可测缺口。

## 一、总量与三份配额

- 待补测试主代码：18 个零测试包，11175 行，121 个 .kt。
- 切分结果：K1 2600 行 / 24 文件；K2 4150 行 / 57 文件；K3 4425 行 / 40 文件。
- 另立 K4 串行线：19 处待办标记里的 12 处（含 D23 七个 Token 副本），不参与并行。

## 二、任务清单（编号 X-01 起）

| 编号 | 账号 | 分支 | 负责包 | 主码行 | 文件数 | 完成判据 |
|---|---|---|---|---|---|---|
| X-01 | 账号一 | wip/acct1-coretest-20261204 | core/bootstrap | 560 | 5 | 新增测试文件 + CI 编译单测全绿 |
| X-02 | 账号一 | 同上 | core/receiver | 315 | 4 | 同上 |
| X-03 | 账号一 | 同上 | core/exception | 48 | 8 | 同上 |
| X-04 | 账号一 | 同上 | app ui/dict | 1677 | 7 | 同上 |
| X-05 | 账号二 | wip/acct2-libtest-20261204 | lib/aliyun | 9 | 2 | 同上 |
| X-06 | 账号二 | 同上 | lib/dialogs | 598 | 3 | 同上 |
| X-07 | 账号二 | 同上 | lib/mobi | 1633 | 25 | 同上 |
| X-08 | 账号二 | 同上 | lib/prefs | 1343 | 18 | 同上 |
| X-09 | 账号二 | 同上 | lib/webdav | 567 | 9 | 同上；另含 H-007 Cronet TODO |
| X-10 | 账号三 | wip/acct3-helpui-20261204 | help/coroutine | 362 | 2 | 同上 |
| X-11 | 账号三 | 同上 | help/crypto | 159 | 2 | 同上 |
| X-12 | 账号三 | 同上 | help/exoplayer | 251 | 2 | 同上 |
| X-13 | 账号三 | 同上 | help/glide | 712 | 4 | 同上 |
| X-14 | 账号三 | 同上 | help/gsyVideo | 1745 | 11 | 同上；含 H-003~H-006 四处 TODO |
| X-15 | 账号三 | 同上 | help/rhino | 47 | 1 | 同上 |
| X-16 | 账号三 | 同上 | help/sensor | 256 | 2 | 同上 |
| X-17 | 账号三 | 同上 | help/book 的 H-001、help/bubble 的 H-002 | - | 2 | 未实现点补齐 + 测试 |
| X-18 | 账号三 | 同上 | ui/browser | 774 | 6 | 同上 |
| X-19 | 账号三 | 同上 | ui/qrcode | 119 | 2 | 同上 |
| X-20 | 单线（三线合流后） | wip/serial-d23-20261205 | D23 七个 Token 副本 | - | 7 | 收敛到 ComponentPalette 单真值源 |
| X-21 | 单线 | 同上 | H-009 ReaderSheetHost、H-011 RelationActivity、H-017/H-018 Sky 两处 | - | 4 | 逐条收口 |

## 三、文件所有权清单（编号 F-001 起，121 个文件全部指名到账号）

{OWNERSHIP}

## 四、红线（破一条即冲突）

1. `build.gradle`、`settings.gradle`、`app/build.gradle`、`core/build.gradle`：全期只准账号二改，其余账号只读。
2. `.github/workflows/` 下任何文件：全期只准账号一改。
3. `AppDatabase` 与 `app/schemas/`：全期只准账号二改，改前先在群里报。
4. D23 涉及的 7 个 Token/Palette 副本文件：K1/K2/K3 期间一律不准碰，归 X-20。
5. 同一文件两个账号同时在改 = 立即停一方的活，不是调和，是撤回。
6. 本地禁编译：不跑 gradlew/gradle/javac/kotlinc，验证只走云端 CI。

## 五、推送与合流

1. 一账号一分支，禁止互相 merge；合流由主线单提交 cherry-pick，一条提交一件事。
2. 错峰推送：账号二 22:00–22:30、账号一 22:30–23:00、账号三 23:00–23:30，谁 CI 红谁先修，红着不发新单。
3. 每单收口用 `python3 data_scripts/archive-unit.py`，末行必须 `ARCHIVE: OK`。
4. 三线全部绿后再开 X-20/X-21 串行线；串行线做完才算本轮结项。
