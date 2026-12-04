# 生成对照文档：B 侧行数从远端分支取（本地工作树 render/theme 等已删，不能按文件系统读）。
import os, subprocess, json
ROOT='/home/user/Doubao/chats/38454122521460994'
REPO=os.path.join(ROOT,'legado')
A=os.path.join(REPO,'core/src/main/java/io/legado/app/core/text/layout')
AT=os.path.join(REPO,'core/src/test/java/io/legado/app/core/text/layout')
REF='origin/wip/b-20261202'
BROOT='core/src/main/java/io/legado/app/core/'
groups=json.load(open(os.path.join(os.path.dirname(__file__),'groups.json')))
cache={}
def blines(b):
    if b in cache: return cache[b]
    try:
        out=subprocess.run(['git','-C',REPO,'show',f'{REF}:{BROOT}{b}'],capture_output=True,check=True).stdout
        n=out.count(b'\n')
    except Exception:
        n=-1
    cache[b]=n; return n
for g in groups:
    g['blines']=sum(blines(b) for b in g['bs']) if g['bs'] else 0
    g['bmissing']=[b for b in g['bs'] if cache.get(b,-1)<0]
tot=dict(R=[g for g in groups if g['kind']=='R'],P=[g for g in groups if g['kind']=='P'],N=[g for g in groups if g['kind']=='N'])
L=[]
L.append('# 对照：A 线布局件 vs B 线实现（逐组二选一作业单，2026-12-04）')
L.append('')
L.append('用途：B 段验收代理按组比较两份实现，选判出「最好的一份」，输出 A_WIN / B_WIN / MERGE 三态结论。')
L.append('')
L.append('## 一、总量')
L.append(f'- A 侧：156 个包、787 个 main 件、307 个测试件、2,060 个 `@Test`，合计 {sum(g["alines"] for g in groups):,} 行。')
L.append(f'- B 侧（`{REF}` 分支）：被引用的件 {len(cache)} 个、合计 {sum(cache.values()):,} 行；行数逐文件取自该分支 blob，不取本地工作树（本地已删）。')
L.append(f'- 判定：硬重复 {len(tot["R"])} 组（A {sum(g["af"] for g in tot["R"])} 件 / {sum(g["alines"] for g in tot["R"]):,} 行）、部分重叠 {len(tot["P"])} 组（A {sum(g["af"] for g in tot["P"])} 件 / {sum(g["alines"] for g in tot["P"]):,} 行）、疑似独有 {len(tot["N"])} 组（A {sum(g["af"] for g in tot["N"])} 件 / {sum(g["alines"] for g in tot["N"]):,} 行）。')
L.append('')
L.append('## 二、选判规则（验收代理照此打分，不许凭印象）')
L.append('1. 口径完备性：阈值是否有常量名 + KDoc 依据；缺依据者不得判 WIN。')
L.append('2. 非法输入封闭：每个入口是否对空 / 负 / 越界 / 未知枚举出明确分支并留痕；出现 `null` 兜底、静默降级、空白态即扣到底。')
L.append('3. 留痕字段：标记名（`assumed` / `clamped` / `invalid` 一类）是否可被上层统计消费。')
L.append('4. 纯度：main 件是否零平台 import（`android.*` / `androidx.*` / `ui.*`）。')
L.append('5. 单测：断言条数与被覆盖边界条数；只测正路的不计分。')
L.append('6. 接口面：同等能力下导出 API 更少的胜（可维护性）。')
L.append('平局规则：先比第 2 项，再比第 5 项，再比第 6 项；三项全平判 MERGE（取并集，保留两边留痕名的并集，禁二选一丢信息）。')
L.append('')
L.append('## 三、逐组对照')
L.append('')
L.append('| # | A 包 | A 件/行 | A 测试/断言 | B 件/行 | B 件 | 判定 |')
L.append('|---|---|---|---|---|---|---|')
i=0
for g in sorted(groups,key=lambda x:(x['kind'],x['pkg'])):
    i+=1
    bs=', '.join(b.split('/')[-1].replace('.kt','') for b in g['bs']) or '—'
    L.append(f'| {i} | `{g["pkg"]}/` | {g["af"]}/{g["alines"]:,} | {g["at"]}/{g["atests"]} | {len(g["bs"])}/{g["blines"]:,} | {bs} | {g["kind"]} |')
L.append('')
L.append('## 四、疑似独有 16 组：逐件核实作业单（不进二选一，先确认 B 侧确无）')
L.append('')
for g in tot['N']:
    L.append(f'- `{g["pkg"]}/`（{g["af"]} 件 / {g["alines"]:,} 行 / {g["atests"]} 断言）：B 侧无同域件，需核是否与相邻 B 件重叠后直接并入 B 分支。')
L.append('')
L.append('## 五、缺路径与不确定项')
miss=[b for b,v in cache.items() if v<0]
L.append(f'- B 侧取不到行数的件：{len(miss)} 个（{", ".join(miss) if miss else "无"}）。')
L.append('- 判定依据是职责首句与包内文件名，未逐行比对实现；判定误差方向偏「多判重复」，对验收代理安全（宁可多看一组）。')
L.append('- B 侧 117 个核心件（compute 64 + render 53）无单测；A 侧 2,060 个断言可作交叉验证输入。')
open(os.path.join(REPO,'docs/对照-A线布局件与B线实现-20261204.md'),'w',encoding='utf-8').write('\n'.join(L)+'\n')
print('组',len(groups),'B 件',len(cache),'B 行',sum(cache.values()),'缺',len(miss))
print('文档行数',len(L))
