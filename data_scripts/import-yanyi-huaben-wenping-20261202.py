#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集藏·演义 / 话本 / 文评 三部类入库（2026-12-02 单）。

职责（对应 docs/数据-演义话本文评入库-20261202.md）：
- 从殆知阁 sparse 克隆的 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
  落盘 ``app/src/main/assets/books/``；落盘后按 git blob 对象口径复算 sha1 与树记录比对
  （blob id = sha1("blob <size>\\0" + content)，与 ``git hash-object -t blob --stdin`` 同算法）。
- 体检：UTF-8 严格解码、非空行数、字节/字/行、sha256；作者按书内题署与传统署名，
  题署不明记「旧题/佚名」，现代辑本在名字后括注整理层。
- 登记：幂等重建 ``_catalog.tsv``（剔除本单上一轮写入的行后重追），续 SOURCES.md 第十四节，
  并把 ``build-books.py`` 的 ``EXPECTED_TOTAL`` 改为磁盘实测总数。

幂等：连跑两次，catalog / SOURCES / 批次 manifest 字节不变（时间戳写死，不取当前时刻）。
只读约束：不跑 ``data-manifest.py --update``；不改既有 324 部、不改 .kt、不碰 lexicon 目录。
"""
import hashlib
import json
import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
SOURCES = os.path.join(BOOKS, "SOURCES.md")
BUILD_PY = os.path.join(REPO_ROOT, "data_scripts", "build-books.py")
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                        "yanyi-huaben-wenping-import-20261202.json")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-03 CST"  # 写死取件时刻，保证两次跑产物字节一致
DIRS = ["集藏/演义", "集藏/话本", "集藏/文评"]
BATCH_MARKERS = [d + "/" for d in DIRS]
# 文件名已在库（既有批次登记），跳过不覆盖。
SKIP_FILENAMES = {"古文关键.txt"}
# 同名不同本：库内已有《罗贯中·三国演义》，本单别本按消歧名双存。
RENAME = {"三国演义.txt": "三国演义（集藏别本）.txt"}
COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 作者按书内题署（文首书名页 / 序跋 / 四库提要“某撰/某编/某辑”句）与传统署名抽定；
# 题署不明者记「旧题佚名」，现代辑本/汇编本在名字后括注整理层。key = 仓内路径。
AUTHOR_MAP = {
    # —— 演义 ——
    "集藏/演义/七十二朝人物演义.txt": ("旧题佚名", "待核"),
    "集藏/演义/三国演义.txt": ("明罗贯中", "已核"),
    "集藏/演义/上古秘史.txt": ("旧题佚名（题陆士谔撰，待核）", "待核"),
    "集藏/演义/东周列国志.txt": ("明冯梦龙改编（清蔡元放评订）", "已核"),
    "集藏/演义/东汉演义.txt": ("明谢诏编集（清珊城清远道人重编）", "已核"),
    "集藏/演义/东汉秘史.txt": ("明谢诏编集", "待核"),
    "集藏/演义/东西晋演义.txt": ("明杨尔增", "已核"),
    "集藏/演义/东西汉演义.txt": ("明甄伟、谢诏（合集）", "已核"),
    "集藏/演义/两晋秘史.txt": ("明杨尔增", "已核"),
    "集藏/演义/两汉开国中兴传志.txt": ("旧题佚名", "待核"),
    "集藏/演义/云南野乘.txt": ("清吴趼人", "已核"),
    "集藏/演义/五代秘史.txt": ("旧题明罗贯中", "待核"),
    "集藏/演义/元朝秘史.txt": ("元佚名（明洪武译）", "待核"),
    "集藏/演义/前后七国志.txt": ("明吴门啸客撰", "已核"),
    "集藏/演义/南北史演义.txt": ("旧题佚名（清杜纲撰，待核）", "待核"),
    "集藏/演义/反唐演义全传.txt": ("清如莲居士", "已核"),
    "集藏/演义/台战演义.txt": ("佚名（不题撰人）", "待核"),
    "集藏/演义/后三国石珠演义.txt": ("清梅溪遇安氏（姓名无考）", "待核"),
    "集藏/演义/吴三桂演义.txt": ("佚名（不题撰人）", "待核"),
    "集藏/演义/周朝秘史.txt": ("明余邵鱼", "已核"),
    "集藏/演义/唐书志传.txt": ("明熊大木（钟谷）编辑", "已核"),
    "集藏/演义/唐书志传通俗演义.txt": ("明熊大木", "已核"),
    "集藏/演义/唐朝开国演义.txt": ("明诸圣邻", "已核"),
    "集藏/演义/唐末藩镇演义.txt": ("佚名（不题撰人）", "待核"),
    "集藏/演义/唐祝文周四杰传.txt": ("近代程瞻庐", "已核"),
    "集藏/演义/大宋中兴通俗演义岳王传.txt": ("明熊大木撰", "已核"),
    "集藏/演义/封神演义.txt": ("明陈仲琳（题署；一说许仲琳撰）", "已核"),
    "集藏/演义/开辟演义.txt": ("明周游", "已核"),
    "集藏/演义/文明小史.txt": ("清李宝嘉（题署待核）", "待核"),
    "集藏/演义/春秋列国志传.txt": ("明余邵鱼", "已核"),
    "集藏/演义/昭君艳史演义.txt": ("佚名", "待核"),
    "集藏/演义/杨家府世代忠勇通俗演义.txt": ("明秦淮墨客（纪振伦）校阅", "已核"),
    "集藏/演义/梁武帝演义.txt": ("清天花藏主人", "已核"),
    "集藏/演义/樵史演义.txt": ("清陆应旸", "已核"),
    "集藏/演义/残唐五代史演义传.txt": ("旧题明罗贯中", "待核"),
    "集藏/演义/洪秀全演义.txt": ("清黄小配（世仲）", "已核"),
    "集藏/演义/海国春秋.txt": ("清汪寄", "已核"),
    "集藏/演义/混唐后传.txt": ("明钟惺编次", "已核"),
    "集藏/演义/清代圣人陆稼书演义.txt": ("佚名（不题撰人）", "待核"),
    "集藏/演义/清宫十三朝演义.txt": ("旧题佚名（题许啸天撰，待核）", "待核"),
    "集藏/演义/清朝三百年艳史演义.txt": ("民国费只园", "已核"),
    "集藏/演义/清朝秘史.txt": ("民国陆士谔", "已核"),
    "集藏/演义/狄青演义.txt": ("清西湖居士（姓名无考）", "待核"),
    "集藏/演义/皇黎一统志.txt": ("越南佚名（汉文小说）", "待核"),
    "集藏/演义/盘古至唐虞传.txt": ("明钟惺编辑（冯梦龙鉴定）", "已核"),
    "集藏/演义/续三国演义.txt": ("明酉阳野史（姓名无考）", "已核"),
    "集藏/演义/续英烈传.txt": ("明徐渭（题署；一说佚名）", "待核"),
    "集藏/演义/英烈传.txt": ("旧题佚名（传郭勋撰）", "待核"),
    "集藏/演义/草木春秋演义.txt": ("清驷溪云间子集撰", "待核"),
    "集藏/演义/蔡东藩两晋演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩五代史演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩元史演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩前汉演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩南北史演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩后汉演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩唐史演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩宋史演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩明史演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩民国演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/蔡东藩清史演义.txt": ("蔡东藩", "已核"),
    "集藏/演义/西施艳史演义.txt": ("佚名", "待核"),
    "集藏/演义/貂蝉艳史演义.txt": ("佚名", "待核"),
    "集藏/演义/贵妃艳史演义.txt": ("佚名", "待核"),
    "集藏/演义/辽海丹忠录.txt": ("明陆人龙", "已核"),
    "集藏/演义/锋剑春秋.txt": ("清黄淦（题署存疑）", "待核"),
    "集藏/演义/隋史遗文.txt": ("明袁于令", "已核"),
    "集藏/演义/隋唐演义.txt": ("清褚人获", "已核"),
    "集藏/演义/隋唐野史.txt": ("旧题明罗贯中", "待核"),
    "集藏/演义/青红帮演义.txt": ("佚名（不题撰人）", "待核"),
    "集藏/演义/鬼谷四友志.txt": ("旧题佚名", "待核"),
    # —— 话本 ——
    "集藏/话本/七剑十三侠.txt": ("清唐芸洲", "已核"),
    "集藏/话本/七国春秋平话.txt": ("元佚名", "待核"),
    "集藏/话本/三侠五义.txt": ("清石玉昆", "已核"),
    "集藏/话本/三侠剑.txt": ("清张杰鑫", "已核"),
    "集藏/话本/三国志平话.txt": ("元佚名", "待核"),
    "集藏/话本/丽史.txt": ("明佚名", "待核"),
    "集藏/话本/二刻拍案惊奇.txt": ("明凌濛初", "已核"),
    "集藏/话本/二荷花史.txt": ("清佚名（木鱼书）", "待核"),
    "集藏/话本/于公案.txt": ("清佚名", "待核"),
    "集藏/话本/五虎平南.txt": ("清不题撰人", "待核"),
    "集藏/话本/五虎征西.txt": ("清不题撰人", "待核"),
    "集藏/话本/五鼠闹东京.txt": ("清佚名", "待核"),
    "集藏/话本/儿女英雄传.txt": ("清文康", "已核"),
    "集藏/话本/儿女英雄传续儿女英雄传.txt": ("清文康著（续书佚名）", "已核"),
    "集藏/话本/全相平话.txt": ("元佚名（虞氏新刊）", "待核"),
    "集藏/话本/全相平话三国志至治新刊.txt": ("元佚名", "待核"),
    "集藏/话本/刘公案.txt": ("清佚名等编撰", "待核"),
    "集藏/话本/刘墉传奇.txt": ("清佚名（车王府鼓词）", "待核"),
    "集藏/话本/初刻拍案惊奇.txt": ("明凌濛初", "已核"),
    "集藏/话本/前汉书平话.txt": ("元佚名", "待核"),
    "集藏/话本/包公案.txt": ("明佚名", "待核"),
    "集藏/话本/包公案之百家公案.txt": ("明佚名", "待核"),
    "集藏/话本/双灯记.txt": ("清佚名", "待核"),
    "集藏/话本/呼家将.txt": ("清佚名", "待核"),
    "集藏/话本/唐传奇选辑.txt": ("现代佚名辑", "待核"),
    "集藏/话本/喻世明言.txt": ("明冯梦龙", "已核"),
    "集藏/话本/大八义.txt": ("清末佚名（评书口传）", "待核"),
    "集藏/话本/大唐秦王词话.txt": ("明诸圣邻", "已核"),
    "集藏/话本/小五义.txt": ("清佚名（石玉昆一派）", "待核"),
    "集藏/话本/小五虎演义.txt": ("佚名（不题撰人）", "待核"),
    "集藏/话本/小八义.txt": ("清末佚名", "待核"),
    "集藏/话本/峥霄馆评定通俗演义型世言.txt": ("明陆人龙著（陆云龙评点）", "已核"),
    "集藏/话本/廉明公案.txt": ("明余象斗辑", "已核"),
    "集藏/话本/廿一史弹词.txt": ("明杨慎编（清张三异增定）", "已核"),
    "集藏/话本/彭公案.txt": ("清佚名（贪梦道人）", "待核"),
    "集藏/话本/敦煌变文选.txt": ("现代佚名辑（五代变文）", "待核"),
    "集藏/话本/新民公案.txt": ("明吴迁", "已核"),
    "集藏/话本/新编五代史平话.txt": ("宋佚名撰", "待核"),
    "集藏/话本/施公案.txt": ("清佚名编撰", "待核"),
    "集藏/话本/明刻话本四种.txt": ("明佚名辑（残册）", "待核"),
    "集藏/话本/李公案.txt": ("清惜红居士编纂", "已核"),
    "集藏/话本/杨家将传.txt": ("明佚名", "待核"),
    "集藏/话本/桃花庵鼓词.txt": ("清佚名", "待核"),
    "集藏/话本/武王伐纣平话 吕望兴周.txt": ("元佚名", "待核"),
    "集藏/话本/毛公案.txt": ("清佚名（储仁逊抄本）", "待核"),
    "集藏/话本/海公大小红袍全传.txt": ("清佚名", "待核"),
    "集藏/话本/海公案.txt": ("清李春芳编次", "已核"),
    "集藏/话本/海刚峰先生居官公案传.txt": ("明佚名", "待核"),
    "集藏/话本/清夜钟.txt": ("明陆云龙", "待核"),
    "集藏/话本/清平山堂话本.txt": ("明洪楩编", "已核"),
    "集藏/话本/清风闸.txt": ("清浦琳", "已核"),
    "集藏/话本/狄公案.txt": ("清佚名", "待核"),
    "集藏/话本/玉蟾记.txt": ("清崔象川", "已核"),
    "集藏/话本/百花弹词.txt": ("清钱塘钱涛怒白", "待核"),
    "集藏/话本/碾玉观音话本.txt": ("宋佚名（残存片段）", "待核"),
    "集藏/话本/秦并六国平话.txt": ("元佚名", "待核"),
    "集藏/话本/续侠义传.txt": ("清佚名", "待核"),
    "集藏/话本/续小五义.txt": ("清佚名", "待核"),
    "集藏/话本/续廉明公案传.txt": ("明余象斗编述", "已核"),
    "集藏/话本/草木传草木春秋药绘图.txt": ("题蒲松龄（待核）", "待核"),
    "集藏/话本/蓝公案.txt": ("清蓝鼎元编著", "已核"),
    "集藏/话本/薛丁山征西.txt": ("清如莲居士", "已核"),
    "集藏/话本/薛仁贵征东.txt": ("清如莲居士", "已核"),
    "集藏/话本/薛仁贵征辽事略.txt": ("元佚名", "待核"),
    "集藏/话本/薛刚反唐.txt": ("清如莲居士", "已核"),
    "集藏/话本/警世通言.txt": ("明冯梦龙", "已核"),
    "集藏/话本/训世评话.txt": ("朝鲜李边", "已核"),
    "集藏/话本/说呼全传.txt": ("清佚名", "待核"),
    "集藏/话本/说唐.txt": ("清佚名", "待核"),
    "集藏/话本/说唐三传.txt": ("清佚名", "待核"),
    "集藏/话本/说唐后传.txt": ("清佚名", "待核"),
    "集藏/话本/说岳全传.txt": ("清钱彩（金丰增订）", "已核"),
    "集藏/话本/郭公案.txt": ("佚名", "待核"),
    "集藏/话本/醒世恒言.txt": ("明冯梦龙编著", "已核"),
    "集藏/话本/韩擒虎话本.txt": ("唐五代佚名（敦煌残卷）", "待核"),
    "集藏/话本/龙图公案.txt": ("明佚名", "待核"),
    # —— 文评 ——
    "集藏/文评/余师录.txt": ("宋王正德撰", "已核"),
    "集藏/文评/作义要诀.txt": ("元倪士毅撰", "已核"),
    "集藏/文评/修辞鉴衡.txt": ("元王构编", "已核"),
    "集藏/文评/古小说钩沉.txt": ("鲁迅辑", "已核"),
    "集藏/文评/古文关键.txt": ("宋吕祖谦编", "已核"),  # 文件名重，本单跳过
    "集藏/文评/古文小品咀华.txt": ("清王符曾评次", "已核"),
    "集藏/文评/墓铭举例.txt": ("明王行编", "已核"),
    "集藏/文评/墨庄漫录.txt": ("宋张邦基", "已核"),
    "集藏/文评/声调谱谈龙录.txt": ("清赵执信撰（二种合编）", "已核"),
    "集藏/文评/对床夜语.txt": ("宋范晞文撰", "已核"),
    "集藏/文评/师友谈记.txt": ("宋李廌", "已核"),
    "集藏/文评/扪虱新话.txt": ("宋陈善", "已核"),
    "集藏/文评/文则.txt": ("宋陈骙撰", "已核"),
    "集藏/文评/文原.txt": ("明宋濂撰", "已核"),
    "集藏/文评/文史通义.txt": ("清章学诚", "已核"),
    "集藏/文评/文学小言.txt": ("王国维", "已核"),
    "集藏/文评/文心雕龙.txt": ("南朝梁刘勰", "已核"),
    "集藏/文评/文心雕龙义证.txt": ("詹鍈", "已核"),
    "集藏/文评/文心雕龙张立斋考异.txt": ("张立斋", "已核"),
    "集藏/文评/文心雕龙辑注.txt": ("清黄叔琳撰", "已核"),
    "集藏/文评/文心雕龙集校.txt": ("梁刘勰撰（集校者待核）", "已核"),
    "集藏/文评/文摘.txt": ("明何心隐", "已核"),
    "集藏/文评/文章精义.txt": ("宋李耆卿（涂）撰", "已核"),
    "集藏/文评/文章缘起.txt": ("梁任昉撰（唐张绩补）", "已核"),
    "集藏/文评/文说.txt": ("元陈绎曾撰", "已核"),
    "集藏/文评/浩然斋雅谈.txt": ("宋周密", "已核"),
    "集藏/文评/渔隐丛话.txt": ("宋胡仔撰", "已核"),
    "集藏/文评/眉庐丛话.txt": ("清况周颐", "已核"),
    "集藏/文评/秇圃撷余.txt": ("明王世懋撰", "已核"),
    "集藏/文评/窦存.txt": ("清胡式钰撰", "已核"),
    "集藏/文评/翠娱阁评选十六名家小品.txt": ("明陆云龙评选（合集）", "已核"),
    "集藏/文评/艺舟双楫.txt": ("清包世臣撰（附广艺舟双楫）", "已核"),
    "集藏/文评/艺苑卮言.txt": ("明王世贞", "已核"),
    "集藏/文评/荆溪林下偶谈.txt": ("宋吴可", "已核"),
    "集藏/文评/金石例.txt": ("元潘昂霄撰", "已核"),
    "集藏/文评/金石要例.txt": ("清黄宗羲撰", "已核"),
    "集藏/文评/韵语阳秋.txt": ("宋葛立方撰", "已核"),
}

# 阙卷/残卷/节本实况（据卷端卷尾题识与书首说明；不假定全文）。
NOTES = {
    "集藏/演义/东汉秘史.txt": "原十卷一百二十六回，今录入成六十三回，节本。",
    "集藏/演义/台战演义.txt": "仅存序二篇与檄文一通，正文残缺。",
    "集藏/演义/唐末藩镇演义.txt": "正文止于黄巢入长安，无回目收束，断为残本（节录未完）。",
    "集藏/演义/洪秀全演义.txt": "五十四回未完稿刊本，非全帙。",
    "集藏/话本/明刻话本四种.txt": "残册一册；原书所收话本至少四种，今存四种片段。",
    "集藏/话本/清夜钟.txt": "明刊本残存十回（郑藏六回、皖博藏八回）。",
    "集藏/话本/百花弹词.txt": "存三十七段，卷末附钱曾《读书敏求记》秘册跋。",
    "集藏/话本/碾玉观音话本.txt": "存词话片段，首尾不完，非完帙。",
    "集藏/话本/草木传草木春秋药绘图.txt": "存三十段，节本。",
    "集藏/话本/韩擒虎话本.txt": "敦煌残卷，仅存九段，首尾不完。",
    "集藏/文评/艺舟双楫.txt": "连卷排印十八段，内含《艺舟双楫》论文与《广艺舟双楫》卷五、卷六，为二种合编本。",
    "集藏/文评/文心雕龙集校.txt": "正文以元至正本为底，校语引范注、铃木、梅本诸家；集校者题署待核。",
}

CHAPTER_RE = re.compile(r"第[0-9０-９一二三四五六七八九十百零〇]+回")
JUAN_RE = re.compile(r"卷[一二三四五六七八九十百千零〇\d]+|巻[一二三四五六七八九十百千零〇\d]+")


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, "-c", "gc.auto=0", *args],
                       input=input_bytes, capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "HEAD:" + prefix.rstrip("/") + "/").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        rows.append((meta.split()[2], prefix + "/" + os.path.basename(path)))
    return rows


def git_blob_sha1(raw: bytes) -> str:
    """复算 git blob 对象 id：sha1("blob <size>\\0" + content)。"""
    h = hashlib.sha1()
    h.update(b"blob %d\0" % len(raw))
    h.update(raw)
    return h.hexdigest()


def sha256_bytes(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def tsv_escape(v) -> str:
    return str(v).replace("\t", " ").replace("\n", " ").strip()


def load_catalog():
    with open(CATALOG, encoding="utf-8") as f:
        raw = [ln.rstrip("\n") for ln in f if ln.strip()]
    header = raw[0].split("\t")
    assert header == COLUMNS, "catalog 表头漂移：%s" % header
    return header, [ln.split("\t") for ln in raw[1:]]


def is_batch_row(cols) -> bool:
    return any(m in cols[9] for m in BATCH_MARKERS)


def main():
    existing_on_disk = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    header, old_rows = load_catalog()
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}

    entries, skipped, pending = [], [], []

    for d in DIRS:
        for tree_sha, path in tree_entries(d):
            name = os.path.basename(path)
            if name in SKIP_FILENAMES:
                skipped.append({"path": path, "file": name,
                                 "reason": "文件名与既有书目重复，保留原文件不覆盖"})
                continue
            raw = git("cat-file", "blob", "HEAD:" + path)
            if git_blob_sha1(raw) != tree_sha:
                pending.append({"path": path, "reason": "sha1 不符 树=%s 实=%s"
                                % (tree_sha, git_blob_sha1(raw))})
                continue
            try:
                text = raw.decode("utf-8")
            except UnicodeDecodeError as e:
                pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
                continue

            if name in existing_on_disk and name not in old_batch_files:
                skipped.append({"path": path, "file": name,
                                 "reason": "既有书目已在库，保留原文件不覆盖"})
                continue

            stem = os.path.splitext(name)[0]
            lines = text.splitlines()
            nonempty = [ln.strip() for ln in lines if ln.strip()]
            if not nonempty:
                pending.append({"path": path, "reason": "空文本"})
                continue
            chars = sum(1 for c in text if not c.isspace())
            author, status = AUTHOR_MAP.get(path, ("旧题佚名", "待核"))

            chapters = [ln.strip() for ln in nonempty if CHAPTER_RE.search(ln)]
            juans = [ln.strip() for ln in nonempty if JUAN_RE.search(ln)]
            out_name = RENAME.get(name, name)
            title = os.path.splitext(out_name)[0]
            full = os.path.join(BOOKS, out_name)
            if not os.path.exists(full) or open(full, "rb").read() != raw:
                with open(full, "wb") as f:
                    f.write(raw)

            source = "殆知阁 sparse 克隆 · %s · %s" % (path, SOURCE_URL)
            entries.append({
                "file": out_name, "bytes": len(raw), "chars": chars,
                "lines": len(nonempty), "sha256": sha256_bytes(raw),
                "title": title, "author": author, "底本(版本)": EDITION,
                "许可": LICENSE, "来源": source, "status": status,
                "git_path": path,
                "head": nonempty[0][:60], "tail": nonempty[-1][:60],
                "chapter_first": chapters[0][:60] if chapters else "",
                "chapter_last": chapters[-1][:60] if chapters else "",
                "juan_first": juans[0][:60] if juans else "",
                "juan_last": juans[-1][:60] if juans else "",
                "note": NOTES.get(path, ""),
            })

    entries.sort(key=lambda e: e["file"])

    # 清理上一轮本单落盘、本轮已不再纳入的孤儿 txt（只删批次标记名下文件）。
    new_files = {e["file"] for e in entries}
    for orphan in old_batch_files - new_files:
        op = os.path.join(BOOKS, orphan)
        if os.path.isfile(op):
            os.remove(op)

    # 幂等重建 catalog：保留非本单旧行，追入本单新行。
    kept = [r for r in old_rows if not is_batch_row(r)]
    new_rows = [[e[c] for c in COLUMNS] for e in entries]
    all_rows = sorted(kept + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 续 SOURCES.md 第十四节：先剥掉上一轮本单写出的同节，再重写（幂等）。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find("## 十四、演义·话本·文评")
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    md += "\n## 十四、演义·话本·文评\n\n"
    md += ("底本均出自殆知阁 sparse 克隆 git 对象树（`git cat-file blob HEAD:<路径>` 直取），"
           "源仓 %s ，公版古籍整理本，整理层无现代版权声明。本单为通俗叙事层与诗文评点层语料，"
           "备人物出场、战役战事、别名绰号与用典抽证。\n\n" % SOURCE_URL)
    for e in entries:
        md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
            e["title"], e["author"], EDITION, e["git_path"], FETCH_TS,
            e["sha256"][:12])
    md += "\n"
    notes = ["《%s》%s" % (e["title"], e["note"].rstrip("。；"))
             for e in entries if e["note"]]
    md += ("残阙实况（不假定全文）：" + "；".join(notes) + "。\n")
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # 更新 EXPECTED_TOTAL 为磁盘实测总数（只改常量与其注释，不动其余逻辑）。
    total_on_disk = len([n for n in os.listdir(BOOKS) if n.endswith(".txt")])
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    bp = re.sub(r"^# 2026-12-03：集藏演义七十.*\n", "", bp, flags=re.M)
    bp = re.sub(
        r"EXPECTED_TOTAL = \d+",
        "# 2026-12-03：集藏演义七十、话本七十六、文评三十七部落库（与既有书目按文件名差集；"
        "古文关键重名跳过，三国演义别本消歧双存），324 → %d。\nEXPECTED_TOTAL = %d"
        % (total_on_disk, total_on_disk),
        bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    manifest = {
        "total_on_disk": total_on_disk,
        "new_count": len(entries),
        "skipped": skipped,
        "pending": pending,
        "sum_bytes": sum(e["bytes"] for e in entries),
        "sum_chars": sum(e["chars"] for e in entries),
        "sum_lines": sum(e["lines"] for e in entries),
        "entries": [{k: e[k] for k in
                     ("file", "title", "author", "status", "git_path",
                      "bytes", "chars", "lines", "sha256", "head", "tail",
                      "chapter_first", "chapter_last", "juan_first",
                      "juan_last", "note")} for e in entries],
    }
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("IMPORT: 新增 %d / 跳过已在库 %d / pending %d / 磁盘总数 %d" % (
        len(entries), len(skipped), len(pending), total_on_disk))
    return 0


if __name__ == "__main__":
    sys.exit(main())
