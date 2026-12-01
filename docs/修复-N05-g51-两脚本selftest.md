锚点卡：docs/锚点/N05-g51-两脚本selftest.md

# 修复-N05 g51 两脚本 selftest 双向夹具

## 守则回执

- 指纹：docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3
- 逐字引用 1：「**不复用写码代理**：如果发现写码方与验收方是同一上下文/同一代理，直接判定本次验收无效。」（docs/机制-验收代理必读.md:12）
- 逐字引用 2：「自己算行数、字节、`sha256`、`mtime`；自己写脚本比对（例：逐块逐字节比对原文与重排产物）。」（docs/机制-验收代理必读.md:26）
- 逐字引用 3：「**改完先 grep 回证**再跑，再报完成（未生效不许报）。」（docs/机制-文档子代理必读.md:22）
- 适用条款：写者≠验者，本单为写码侧交付、不自评验收通过，待独立验收代理复核；每条改动标 `文件:行` 可回源；改完先 grep 回证再跑再报；禁 git add/commit/push；禁本地编译（gradle/gradlew/javac/kotlinc），仅 `python3` 与 `py_compile`；新逻辑先接好再删旧死常量，不留兼容层；g51 基线只许缩小，不碰 drift/push-window 两条存量欠账。
- 监察复核：请监察复核本单 N05-g51 两脚本 selftest｜产物 docs/修复-N05-g51-两脚本selftest.md、docs/锚点/N05-g51-两脚本selftest.md｜遗留 g51 存量欠账 check-drift.py / check-push-window.py 两条另单处理、未上云端 CI、本单待独立验收代理复核

- HEAD：`c1eb4a91`；日期：2026-12-01（CST）。
- 归属门禁：g51 自测覆盖闸 `data_scripts/check-selftest-coverage.py`（判据：每个 `check-*.py` 须出现 `--selftest` 或 `def selftest`；缺项须登记基线且基线只许缩小）。
- 改动对象：`data_scripts/check-current-truth.py`、`data_scripts/check-feature-inventory.py`。
- 范围边界：只给这两个脚本补 `--selftest` 双向夹具；不改生产判据、不改阈值、不放宽任何判据；不动 `app/src`、不动台账队列、不动 g51 基线 debt。

## 一、修前现状（动工前实录）

1. g51 改前实跑末行：`SELFTEST-COVERAGE: FAIL（2 个门禁既无 --selftest 也不在基线内）`，点名 `check-current-truth.py`、`check-feature-inventory.py`，rc=1。
2. 通读两脚本原文后确认的判定函数与输入形态：
   - `check-current-truth.py`：六条判据 C1~C6。C1 读 `docs/现状/00-现在.md` 的「更新日期：YYYY-MM-DD」，距今 ≤7 天；C2 `docs/现状/模块状态.md` 恰好 36 个数据行；C3 状态词限六词枚举 `已验收/有条件通过/已交付待验/部分落地/未开工/已归档`；C4 证据列非「—」时路径必须真实存在；C5 状态表编号集合 == `docs/落文-模块契约索引.md` 第 3 节模块表编号集合；C6 第 6 节「下一步三步」恰好三步。解析纯函数 `read()` / `module_rows()` / `table_ids()`。
   - `check-feature-inventory.py`：`module_ids()` 从模块表第一列取编号；清单正文缺任一编号 → FAIL exit 1；清单出现表外编号 → 仅警告 exit 0；模块表解析 0 行 → 短路 FAIL。
3. 基线登记表 `data_scripts/selftest-baseline.json:3-7` 的 debt 仅 `check-drift.py`、`check-push-window.py` 两条；本单两个目标原本就不在 debt，属 g51 实测的「新增缺项」，不是存量棘轮欠账。drift / push-window 两条与实测的漂移不归本单，未顺手改基线凑绿。

## 二、改动逐条

### 2.1 `data_scripts/check-current-truth.py`

1. 导入补 `argparse` / `shutil` / `tempfile`（第 17–23 行）；`sys` 仍由 `sys.exit(main())` 使用，未删。
2. 删除原模块级死常量 `NOW/MOD/SPEC/TABLE`（改前第 26–29 行）：路径拼接收进判定函数入参；grep 全仓确认无其他脚本 import 这四个常量。
3. 新增 `check(root)`（第 73–130 行）：C1~C6 判定与原 `main()` 逐行同口径，唯一差别是硬编码 `ROOT` 换成 `root` 入参；生产调用传 `ROOT`，路径拼接结果与改前相同。纯解析函数 `read()` / `module_rows()` / `table_ids()` 一字未动。
4. 新增 `selftest()`（第 134–205 行），夹具全部建在 `tempfile.mkdtemp(prefix='current-truth-selftest-')` 临时目录，`finally` 中 `shutil.rmtree` 自删：
   - 合规样本：36 个夹具编号 A1..A36，状态词六词轮转，证据列一律「—」，日期取当天，第 6 节恰好三步 → 断言 `fails` 为空、无缺失文件。
   - 反向样本六条，逐条断言命中对应判据前缀，失败时打印实际 `fails`：C1 日期距今 30 天；C2 数据行 37；C3 状态词 `进行中` 不在枚举；C4 证据路径 `docs/现状/不存在-夹具证据.md` 不存在；C5 模块表少 A36；C6 第 6 节四步。
   - 夹具编号用 A1..A37（命中 `table_ids` 正则 `[A-Z]\d{1,2}`），不借用真实模块编号，避免与 `docs/现状` 真身串号。
5. `main()`（第 208–226 行）：argparse 注册 `--selftest`（第 210 行）；带开关走 `selftest()`，不带开关走 `check(ROOT)`，缺文件短路文案、FAIL 计数文案、PASS 文案与退出码与改前一致。

### 2.2 `data_scripts/check-feature-inventory.py`

1. 导入补 `argparse` / `shutil` / `tempfile` / `os`（第 14–19 行）。
2. 新增 `check(table_lines, inv_lines)`（第 56–81 行）：穷举判定与原 `main()` 逐行同口径，拆成「读文件」与「判判定」两层；`module_ids()` 解析函数一字未动。返回 `(missing, extra, ids, parse_fail)`。
3. 新增 `selftest()`（第 85–133 行），夹具落临时目录 `docs/table.md`、`docs/inventory.md`，走生产 `load()` 读取（不绕过文件解析通路），结束 `rmtree` 自删：
   - 合规样本：模块表 C1/C2，清单两条 `**1.x 编号 名称**` 条目 → 断言 `missing` 空、`extra` 空、非解析失败。
   - 反向样本一（核心穷举判据）：清单只写 C1 → 断言 `missing == ['C2']`。
   - 反向样本二：空模块表 → 断言 `parse_fail` 短路 FAIL。
   - 口径边界样本：清单多出表外编号 B99 → 断言 B99 只进 `extra` 警告、不进 `missing`、不判 FAIL（锁死既有「表外仅警告」口径，未升级判据）。
4. `main()`（第 137–158 行）：argparse 注册 `--selftest`（第 139 行）；无开关时读真身 `MODULE_TABLE` / `INVENTORY`，打印顺序（编号行 → missing FAIL → extra 警告 → PASS 行）与退出码与改前一致。

## 三、DoD 核验（四条命令真实末行与 rc）

### ① 生产行为零改动对照（改前 vs 改后，同一真身输入）

改前（动工前首次实跑实录）：

- `python3 data_scripts/check-current-truth.py` 末行：`CURRENT-TRUTH: PASS（当前值层 3 份、36 模块、六词状态、证据路径全在）`，rc=0。
- `python3 data_scripts/check-feature-inventory.py` 末行：`INVENTORY: PASS（36 个模块全部进清单）`，rc=0（其上一行存量警告：`警告：清单多出模块表外编号：D14（若非模块功能面请复核）`）。

改后复跑实录：

- `python3 data_scripts/check-current-truth.py` 末行：`CURRENT-TRUTH: PASS（当前值层 3 份、36 模块、六词状态、证据路径全在）`，rc=0。
- `python3 data_scripts/check-feature-inventory.py` 输出首行编号序列、`D14` 警告行、末行 `INVENTORY: PASS（36 个模块全部进清单）`，rc=0。

两脚本无开关时输出与改前逐行一致，rc 一致。

### ② 两脚本 `--selftest` 末行与 rc

命令：`python3 data_scripts/check-current-truth.py --selftest`

输出（逐行实录）：

```
[selftest] 合规夹具 PASS 通路 OK：36 模块 / 六词状态 / 证据全在 / 日期 7 天内 / 恰好三步
[selftest] C1 FAIL 通路 OK，命中：C1 00-现在.md 更新日期已过 7 天（2026-11-01）
[selftest] C2 FAIL 通路 OK，命中：C2 模块状态.md 有 37 个数据行（应为 36）
[selftest] C3 FAIL 通路 OK，命中：C3 A1 状态词非法：进行中
[selftest] C4 FAIL 通路 OK，命中：C4 A1 证据路径不存在：docs/现状/不存在-夹具证据.md
[selftest] C5 FAIL 通路 OK，命中：C5 模块集合不一致：模块表独有 []，状态表独有 ['A36']
[selftest] C6 FAIL 通路 OK，命中：C6 第 6 节有 4 步（应为 3）
[selftest] 夹具已自删，双向自测通过。
```

末行：`[selftest] 夹具已自删，双向自测通过。`，rc=0。

命令：`python3 data_scripts/check-feature-inventory.py --selftest`

输出（逐行实录）：

```
[selftest] 合规夹具 PASS 通路 OK：C1 C2 全部进清单
[selftest] 缺模块编号 FAIL 通路 OK，命中：C2
[selftest] 模块表解析 0 行 FAIL 通路 OK
[selftest] 表外编号仅警告通路 OK：B99
[selftest] 夹具已自删，双向自测通过。
```

末行：`[selftest] 夹具已自删，双向自测通过。`，rc=0。

### ③ g51 自测覆盖闸复跑

命令：`python3 data_scripts/check-selftest-coverage.py`

末行：`SELFTEST-COVERAGE: PASS（90 个门禁中 88 已自带 selftest，2 条历史欠账待销）`，rc=0。

两个目标脚本不再被点名。登记表位置：`data_scripts/selftest-baseline.json:3-7`（`debt` 数组）。两个目标原本就不在 debt 内，本次无需从基线删除；debt 现存 `check-drift.py`、`check-push-window.py` 两条存量欠账原样保留，未改基线凑绿。

### ④ 语法编译与缓存清理

- `python3 -m py_compile data_scripts/check-current-truth.py data_scripts/check-feature-inventory.py` 通过（`PYCOMPILE_OK`）。
- 编译产生的两枚 `__pycache__/*.pyc` 已删除；`find /tmp` 复核本单两个前缀（`current-truth-selftest-*`、`feature-inventory-selftest-*`）无残留临时目录；仓内无夹具文件落地。
- 未跑 gradlew / gradle / javac / kotlinc；未做 git add / commit / push。

## 四、生产逻辑零改动依据

1. 纯解析函数未动：`read()`、`module_rows()`、`table_ids()`（current-truth）与 `module_ids()`（inventory）在 `git diff` 中零行变更；判据正则、六词枚举、36 行阈值、7 天期限、三步计数、表外仅警告口径全部沿用原值。
2. 改动性质仅为「抽函数 + 加开关 + 加夹具」：原 `main()` 内判定语句逐条搬进 `check(root)` / `check(table_lines, inv_lines)`，变量与文案顺序保留；生产路径由 `ROOT` 传入，等价于原硬编码。
3. 同输入同输出对照：第 ③① 节改前改后两次实跑，真身文件输入不变，末行文案与 rc 逐行一致；inventory 存量 `D14` 警告行改前改后都在，未被夹具改动影响。
4. 二阶影响排查：`--selftest` 为 argparse 独立开关，无开关分支不触碰；g51 只扫脚本内 `--selftest` 字符串或 `def selftest`，不调用夹具；夹具编号 A1/A37/B99 只存在于临时目录，不写回仓内任何台账或清单。

## 五、遗留（单列）

1. g51 存量欠账 2 条：`check-drift.py`、`check-push-window.py`，属另单处理，本单未补、未动其基线登记。
2. `check-feature-inventory.py` 实跑仍有存量警告「清单多出模块表外编号：D14」，为既有口径现象，非本单引入，归清单维护单复核。
3. 本单未上云端 CI；按铁律编译只走云端，本地未跑任何编译器。
4. 本单为写码侧交付，未自评验收通过；质量结论以独立验收代理复核为准。

## 六、自查反例与改坏推演（素材均出自上文实录，未新增事实）

- 若不给这两个脚本补 `--selftest`：g51 自测覆盖闸持续点名 `check-current-truth.py`、`check-feature-inventory.py`（§一 修前实录：`SELFTEST-COVERAGE: FAIL（2 个门禁既无 --selftest 也不在基线内）`）。
- 若夹具编号借用真实模块编号：夹具会与 `docs/现状` 真身串号；故反向夹具编号用 A1..A37 / B99 假编号，不借真实模块编号（§2.1 第 5 条实录）。
- 若只加正向合规样本、不加反向样本：双向夹具退化成空转自测；本单六条反向样本 C1 超期 30 天 / C2 37 行 / C3 非法状态词 / C4 证据路径不存在 / C5 少 A36 / C6 四步，逐条断言命中对应判据前缀（§2.1 第 4 条实录）；inventory 另补缺编号、空表、表外编号三例（§2.2 第 3 条实录）。
- 若把「表外编号仅警告」口径升级为 FAIL：会误伤既有合法清单（存量 D14 表外编号只进 extra 警告）；本单锁死仅警告口径，未升级判据（§2.2 口径边界样本实录）。
- 若改动纯解析函数或六词枚举 / 36 行阈值 / 7 天期限 / 三步计数：生产同输入同输出对照会破；本单 `read()` / `module_rows()` / `table_ids()` / `module_ids()` 在 `git diff` 中零行变更（§四 第 1、3 条实录）。
- 边界：本单纯 Python 脚本夹具，空数据 / 断网不适用；未上云端 CI（§五 遗留 3）。

## 七、证据锚点清单（回源实测，行号对当前磁盘核对）

- `data_scripts/check-current-truth.py:17`：导入段起点 `import argparse`。
- `data_scripts/check-current-truth.py:73`：`def check(root):` 核心判定函数。
- `data_scripts/check-current-truth.py:134`：`def selftest() -> int:` 双向夹具。
- `data_scripts/check-current-truth.py:210`：`ap.add_argument('--selftest', ...)` 开关注册行。
- `data_scripts/check-feature-inventory.py:56`：`def check(table_lines, inv_lines):` 核心判定函数。
- `data_scripts/check-feature-inventory.py:85`：`def selftest() -> int:` 双向夹具。
- `data_scripts/check-feature-inventory.py:139`：`ap.add_argument('--selftest', ...)` 开关注册行。
- `data_scripts/selftest-baseline.json:4`：debt 数组首条 `check-drift.py`（存量欠账登记位）。

可回源锚点共 8 条（≥5）；报告正文 §2.1/§2.2 所述行段区间（如 73–130、134–205）为改动时实录范围，本清单只列当前磁盘可回源的单点行号。

## 1. 新发现问题

- **遗留条目**：现象＝g51 存量欠账 2 条：`check-drift.py`、`check-push-window.py`，属另单处理，本单未补、未动其基线登记。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「遗留（单列）」小节。处置：已入队（已登记交对应模块/owner 处置）。
- **遗留条目**：现象＝`check-feature-inventory.py` 实跑仍有存量警告「清单多出模块表外编号：D14」，为既有口径现象，非本单引入，归清单维护单复核。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「遗留（单列）」小节。处置：待裁（本报告未记录处置）。
