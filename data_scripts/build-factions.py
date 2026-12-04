#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 势力（政权）层构建与校验脚本（纯标准库、幂等、默认只写本包产物）。

为什么:
  3D 沙盘需要一套按政权着色、按年代更迭的势力底表：把 154 场战役的 belligerents
  （sides / armies 所代表的交战方）归并到建制政权；未建国号的义军、割据军阀、
  域外政权与传说时代交战方进未解台账，待世界势力层 / 军阀层补录。

列口径（与战役侧契约对齐，不自造字段名）:
  factions.tsv  id name dynasty start_year end_year capital capital_coord
                 region_note color hex confidence source
    - start_year / end_year: 公元前为负数；政权起讫用公元纪年概数。
    - capital_coord: 古地名 + 现代城址推算的 "lng,lat"；推算不出留空并降档 low。
    - source: 《书·篇》|line=行号|quote=逐字子串；行号 1 起，quote 必须是该行逐字子串。
  faction_battles.tsv  faction_id battle_slug role
    - role: winner（victory.side 命中该 side）/ loser（对阵另一方）。
  faction_battle_unresolved.tsv  沿用战役未解源表七列口径（id/subject/missingFields/
    triedSources/nextSources/retryPolicy/note），三类要素齐全，便于后续接台账适配器。

红线:
  纯标准库；不联网；不碰 Kotlin；不本地编译；不做 git 写；不改战役 JSON 既有字段；
  不跑 data-manifest.py --update。锚点引文核验不过即 FAIL，回源失败数必须为 0。

用法（仓库根）:
  python3 data_scripts/build-factions.py            --update：重写三张 TSV
  python3 data_scripts/build-factions.py --check   只校验，不写文件（门禁口径）
"""

from __future__ import annotations

import argparse
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")

FACTIONS_TSV = os.path.join(CAMPAIGN_DIR, "factions.tsv")
BATTLES_TSV = os.path.join(CAMPAIGN_DIR, "faction_battles.tsv")
UNRESOLVED_TSV = os.path.join(CAMPAIGN_DIR, "faction_battle_unresolved.tsv")

# 史书书名 → 语料文件（与 build-campaigns.BOOK_FILE 同口径，本层补南北朝/五代诸史）。
BOOK_FILE = {
    "史记": "史记.txt", "汉书": "汉书.txt", "后汉书": "后汉书.txt",
    "三国志": "三国志.txt", "晋书": "晋书.txt", "宋书": "宋书.txt",
    "南齐书": "南齐书.txt", "梁书": "梁书.txt", "陈书": "陈书.txt",
    "北齐书": "北齐书.txt", "周书": "周书.txt", "魏书": "魏书.txt",
    "南史": "南史.txt", "北史": "北史.txt", "隋书": "隋书.txt",
    "旧唐书": "旧唐书.txt", "新唐书": "新唐书.txt",
    "旧五代史": "旧五代史.txt", "新五代史": "新五代史.txt",
    "宋史": "宋史.txt", "辽史": "辽史.txt", "金史": "金史.txt",
    "元史": "元史.txt", "明史": "明史.txt", "清史稿": "清史稿.txt",
}

CONFIDENCE = {"high", "medium", "low"}

# ---------------------------------------------------------------------------
# 势力底表。anchor=(book, chapter, line, quote)；quote 必须为语料该行逐字子串。
# 坐标口径：都城故址对应现代城址（省府/县治概位）；牙帐/庭帐无定址者留空降档。
# ---------------------------------------------------------------------------
FACTIONS = [
    # —— 上古三代 ——
    dict(id="xia", name="夏", dynasty="夏", start_year=-2070, end_year=-1600,
         capital="阳城（今河南登封/禹州一带）", capital_coord="",
         region_note="相传居河洛伊洛流域，建都阳城、安邑，至桀而亡。",
         color="玄陶", hex="#8C6D4F", confidence="low",
         anchor=("史记", "夏本纪", 179, "夏禹")),
    dict(id="shang", name="商", dynasty="商", start_year=-1600, end_year=-1046,
         capital="亳→殷（今河南安阳）", capital_coord="114.39,36.10",
         region_note="起于东夷，迁殷后据黄河中下游，方国联盟，至纣亡于周。",
         color="玄墨", hex="#4A4A48", confidence="medium",
         anchor=("史记", "殷本纪", 228, "殷契")),
    dict(id="zhou", name="周", dynasty="西周·东周", start_year=-1046, end_year=-256,
         capital="镐京→洛邑", capital_coord="108.94,34.26",
         region_note="灭商后据关中与河洛，东迁洛邑后王畿日蹙，为诸侯盟主名义共主。",
         color="金棕", hex="#A8894F", confidence="medium",
         anchor=("史记", "周本纪", 270, "周后稷")),
    # —— 春秋战国列国 ——
    dict(id="qin_state", name="秦", dynasty="春秋战国·秦", start_year=-770, end_year=-221,
         capital="雍城→咸阳", capital_coord="108.71,34.36",
         region_note="据关中陇西，东周初列诸侯，商鞅变法后东向并吞列国。",
         color="朱赤", hex="#B33A2B", confidence="high",
         anchor=("史记", "秦本纪", 371, "秦之先")),
    dict(id="chu", name="楚", dynasty="春秋战国·楚", start_year=-1042, end_year=-223,
         capital="郢都（今湖北荆州）", capital_coord="112.24,30.33",
         region_note="据江汉流域，控南中国，问鼎中原，战国七雄之一。",
         color="苍绿", hex="#2E7D6B", confidence="high",
         anchor=("史记", "楚世家", 2369, "楚之先")),
    dict(id="qi", name="齐", dynasty="春秋战国·齐", start_year=-1046, end_year=-221,
         capital="临淄（今山东淄博）", capital_coord="118.30,36.81",
         region_note="据山东半岛滨海之利，尊王攘夷称霸，田氏代齐后仍为七雄。",
         color="黛蓝", hex="#3C6E9E", confidence="high",
         anchor=("史记", "齐太公世家", 1742, "太公望")),
    dict(id="jin_state", name="晋", dynasty="春秋·晋", start_year=-1033, end_year=-376,
         capital="绛（今山西侯马）", capital_coord="111.37,35.62",
         region_note="据河东汾水流域，春秋霸主，后为韩赵魏三家所分。",
         color="晋茶", hex="#7A6A4F", confidence="medium",
         anchor=("史记", "晋世家", 2185, "唐叔虞")),
    dict(id="yan", name="燕", dynasty="春秋战国·燕", start_year=-1044, end_year=-222,
         capital="蓟（今北京）", capital_coord="116.40,39.90",
         region_note="据河北北部与辽西，北接东胡，战国七雄之一。",
         color="紫", hex="#7A5FA6", confidence="high",
         anchor=("史记", "燕召公世家", 1933, "召公奭")),
    dict(id="zhao", name="赵", dynasty="战国·赵", start_year=-403, end_year=-222,
         capital="邯郸", capital_coord="114.54,36.61",
         region_note="分晋后据河北南部与晋北，胡服骑射，抗秦北边重镇。",
         color="橙金", hex="#C08A2E", confidence="medium",
         anchor=("史记", "赵世家", 5916, "赵世家")),
    dict(id="wei_state", name="魏", dynasty="战国·魏", start_year=-403, end_year=-225,
         capital="大梁（今河南开封）", capital_coord="114.31,34.79",
         region_note="分晋后据河东及中原，大梁居鸿沟水陆要冲，战国七雄之一。",
         color="棕", hex="#8A5A3C", confidence="medium",
         anchor=("史记", "魏世家", 5917, "魏世家")),
    dict(id="han", name="韩", dynasty="战国·韩", start_year=-403, end_year=-230,
         capital="新郑", capital_coord="113.73,34.39",
         region_note="分晋后据豫西豫中，扼崤函通道，战国七雄中最弱。",
         color="橄榄", hex="#6B8E3C", confidence="medium",
         anchor=("史记", "韩世家", 2618, "韩之先")),
    dict(id="song_state", name="宋", dynasty="春秋战国·宋", start_year=-1040, end_year=-286,
         capital="商丘", capital_coord="115.65,34.44",
         region_note="商裔封于豫东，据睢水流域，春秋曾图霸，后为齐楚所并。",
         color="宋米", hex="#B5A678", confidence="medium",
         anchor=("史记", "宋微子世家", 2120, "微子开")),
    dict(id="zheng", name="郑", dynasty="春秋·郑", start_year=-806, end_year=-375,
         capital="新郑", capital_coord="113.73,34.39",
         region_note="据新郑河洛要冲，春秋初小霸，后夹于晋楚之间。",
         color="郑赭", hex="#9C6B5A", confidence="medium",
         anchor=("史记", "郑世家", 2541, "郑桓公")),
    dict(id="lu", name="鲁", dynasty="春秋战国·鲁", start_year=-1043, end_year=-249,
         capital="曲阜", capital_coord="116.99,35.58",
         region_note="周公封于鲁，据曲阜汶泗流域，周礼保存最完，后并于楚。",
         color="鲁青", hex="#5E8FA8", confidence="medium",
         anchor=("史记", "鲁周公世家", 1840, "周公旦")),
    dict(id="wu_state", name="吴", dynasty="春秋·吴", start_year=-1200, end_year=-473,
         capital="姑苏（今江苏苏州）", capital_coord="120.62,31.30",
         region_note="据太湖流域，江淮之间，尝破楚入郢，后为越所灭。",
         color="吴松", hex="#4E7E6E", confidence="medium",
         anchor=("史记", "吴太伯世家", 1689, "太伯")),
    dict(id="yue", name="越", dynasty="春秋战国·越", start_year=-2000, end_year=-306,
         capital="会稽（今浙江绍兴）", capital_coord="120.58,30.05",
         region_note="据浙东会稽山地，灭吴后北上争霸，战国中晚期为楚所并。",
         color="越紫", hex="#7B6BA8", confidence="low",
         anchor=("史记", "越王句践世家", 2504, "越王句践")),
    # —— 秦汉 ——
    dict(id="qin_empire", name="秦", dynasty="秦朝", start_year=-221, end_year=-206,
         capital="咸阳", capital_coord="108.71,34.36",
         region_note="并六国一统天下，北筑长城南征百越，郡县制帝国，二世而亡。",
         color="帝赤", hex="#8E2418", confidence="high",
         anchor=("史记", "秦始皇本纪", 490, "秦始皇帝")),
    dict(id="han_west", name="汉", dynasty="西汉", start_year=-202, end_year=8,
         capital="长安", capital_coord="108.94,34.26",
         region_note="据关中，东削诸侯北击匈奴，通西域，武帝时疆域极盛。",
         color="汉黑", hex="#2F3A44", confidence="high",
         anchor=("汉书", "高帝纪", 654, "沛丰邑")),
    dict(id="xin", name="新", dynasty="新莽", start_year=8, end_year=23,
         capital="常安（即长安）", capital_coord="108.94,34.26",
         region_note="王莽代汉建新，托古改制，末年天下大乱，败于更始军。",
         color="新灰", hex="#6E6E6A", confidence="medium",
         anchor=("汉书", "王莽传", 1163, "王莽")),
    dict(id="chu_xi", name="西楚", dynasty="楚汉相争·西楚", start_year=-206, end_year=-202,
         capital="彭城（今江苏徐州）", capital_coord="117.18,34.27",
         region_note="项羽分封诸侯自称西楚霸王，据梁楚九郡，垓下败于刘邦。",
         color="西楚绛", hex="#A63A4A", confidence="medium",
         anchor=("史记", "项羽本纪", 667, "西楚霸王")),
    dict(id="han_east", name="汉", dynasty="东汉", start_year=25, end_year=220,
         capital="洛阳", capital_coord="112.45,34.62",
         region_note="刘秀中兴汉室，都洛阳，豪强与边羌问题交叠，末年群雄并起。",
         color="洛朱", hex="#7A3B2E", confidence="high",
         anchor=("后汉书", "光武帝纪", 137, "世祖光武")),
    # —— 三国 ——
    dict(id="wei", name="魏", dynasty="曹魏", start_year=220, end_year=265,
         capital="洛阳", capital_coord="112.45,34.62",
         region_note="曹丕代汉，据中原北方，握禁军与屯田，三国中最强。",
         color="曹魏蓝", hex="#2E4A6E", confidence="high",
         anchor=("三国志", "魏书·武帝纪", 301, "太祖武皇帝")),
    dict(id="shu", name="蜀", dynasty="蜀汉", start_year=221, end_year=263,
         capital="成都", capital_coord="104.07,30.57",
         region_note="刘备以汉室宗亲据益州汉中，蜀道险固，北伐中原，后降于魏。",
         color="蜀绿", hex="#3F7A4A", confidence="high",
         anchor=("三国志", "蜀书·先主传", 1784, "先主姓刘")),
    dict(id="wu", name="吴", dynasty="孙吴", start_year=229, end_year=280,
         capital="建业（今江苏南京）", capital_coord="118.78,32.06",
         region_note="孙权据江东荆扬，恃长江水军，南海贸易通达，后为晋所并。",
         color="孙吴红", hex="#C23B2E", confidence="high",
         anchor=("三国志", "吴书·吴主传", 2494, "孙权字仲谋")),
    # —— 两晋南北朝 ——
    dict(id="jin_west", name="晋", dynasty="西晋", start_year=265, end_year=316,
         capital="洛阳", capital_coord="112.45,34.62",
         region_note="司马炎代魏灭吴一统，旋即八王之乱，永嘉后关中洛阳失守。",
         color="晋灰蓝", hex="#5A6E8C", confidence="high",
         anchor=("晋书", "武帝纪", 197, "武皇帝讳炎")),
    dict(id="jin_east", name="晋", dynasty="东晋", start_year=317, end_year=420,
         capital="建康（今江苏南京）", capital_coord="118.78,32.06",
         region_note="晋室南渡据江左，倚荆扬水军与北府兵，淝水拒前秦，后禅于宋。",
         color="东晋江", hex="#4E7E8C", confidence="high",
         anchor=("晋书", "元帝纪", 275, "元皇帝讳睿")),
    dict(id="qianqin", name="前秦", dynasty="十六国·前秦", start_year=351, end_year=394,
         capital="长安", capital_coord="108.94,34.26",
         region_note="氐族苻氏据关中，一度统一北方，淝水败后北方再裂。",
         color="前秦赭", hex="#8A4A3A", confidence="medium",
         anchor=("晋书", "苻坚载记", 349, "苻坚")),
    dict(id="qianyan", name="前燕", dynasty="十六国·前燕", start_year=337, end_year=370,
         capital="邺（今河北临漳）", capital_coord="114.62,36.34",
         region_note="鲜卑慕容氏据辽西冀东，入中原都邺，后为前秦所灭。",
         color="前燕堇", hex="#6A5A8C", confidence="medium",
         anchor=("晋书", "慕容儁载记", 861, "慕容俊")),
    dict(id="houyan", name="后燕", dynasty="十六国·后燕", start_year=384, end_year=407,
         capital="中山（今河北定州）", capital_coord="114.99,38.52",
         region_note="慕容垂复国据幽冀，参合陂败于北魏，后分裂北燕南燕。",
         color="后燕黛", hex="#5A4A7A", confidence="medium",
         anchor=("晋书", "慕容垂载记", 381, "慕容垂")),
    dict(id="beiyuan", name="北魏", dynasty="北朝·北魏", start_year=386, end_year=534,
         capital="平城→洛阳", capital_coord="113.30,40.08",
         region_note="鲜卑拓跋氏起代北，统一北方，孝文南迁洛阳汉化，末分裂东西魏。",
         color="北魏黄褐", hex="#9C8A5A", confidence="medium",
         anchor=("魏书", "太祖纪", 254, "太祖道武皇帝")),
    dict(id="dongwei", name="东魏", dynasty="北朝·东魏", start_year=534, end_year=550,
         capital="邺", capital_coord="114.62,36.34",
         region_note="北魏分裂后据关东河北，高氏执政，后禅于北齐。",
         color="东魏驼", hex="#A67A5A", confidence="medium",
         anchor=("魏书", "孝静纪", 913, "孝静")),
    dict(id="xiwei", name="西魏", dynasty="北朝·西魏", start_year=535, end_year=556,
         capital="长安", capital_coord="108.94,34.26",
         region_note="北魏分裂后据关中，宇文泰执政，府兵制成形，后禅于北周。",
         color="西魏青灰", hex="#5E7A72", confidence="medium",
         anchor=("周书", "文帝纪", 59, "太祖文皇帝")),
    dict(id="liang", name="梁", dynasty="南朝·梁", start_year=502, end_year=557,
         capital="建康", capital_coord="118.78,32.06",
         region_note="萧衍代齐据江左，文化极盛，侯景之乱后一蹶不振。",
         color="梁紫灰", hex="#7E6E9C", confidence="medium",
         anchor=("梁书", "武帝纪", 63, "高祖武皇帝")),
    dict(id="chen", name="陈", dynasty="南朝·陈", start_year=557, end_year=589,
         capital="建康", capital_coord="118.78,32.06",
         region_note="陈霸先据江南偏安，长江上游多失，后为隋所灭。",
         color="陈苍", hex="#5E6E5A", confidence="medium",
         anchor=("陈书", "高祖纪", 44, "高祖武皇帝")),
    # —— 隋唐五代 ——
    dict(id="sui", name="隋", dynasty="隋朝", start_year=581, end_year=618,
         capital="大兴（今陕西西安）", capital_coord="108.94,34.26",
         region_note="杨坚代周灭陈一统，开运河营建东都，末年民变蜂起，亡于江都。",
         color="隋金", hex="#B8933A", confidence="high",
         anchor=("隋书", "高祖纪", 93, "高祖文皇帝")),
    dict(id="tang", name="唐", dynasty="唐朝", start_year=618, end_year=907,
         capital="长安", capital_coord="108.94,34.26",
         region_note="李渊据关中定天下，贞观开元极盛，安史后藩镇割据，末年亡于朱温。",
         color="唐朱", hex="#C84A2E", confidence="high",
         anchor=("旧唐书", "高祖纪", 221, "高祖神尧")),
    dict(id="houliang", name="后梁", dynasty="五代·后梁", start_year=907, end_year=923,
         capital="开封", capital_coord="114.31,34.79",
         region_note="朱温代唐据中原，与河东李克用父子连年争河朔，后为后唐所灭。",
         color="后梁褐", hex="#6E4A3A", confidence="medium",
         anchor=("旧五代史", "梁书·太祖纪", 157, "太祖神武")),
    dict(id="jin_hedong", name="晋", dynasty="唐末河东·前晋", start_year=896, end_year=923,
         capital="太原", capital_coord="112.55,37.87",
         region_note="李克用、李存勖父子据河东太原，与后梁争河北，后唐前身。",
         color="晋沙陀", hex="#A65A3A", confidence="medium",
         anchor=("旧五代史", "唐书·武皇纪", 616, "太祖武皇帝")),
    dict(id="houzhou", name="后周", dynasty="五代·后周", start_year=951, end_year=960,
         capital="开封", capital_coord="114.31,34.79",
         region_note="郭威代后汉据中原，世宗南征北伐，禅于赵匡胤，为北宋前身。",
         color="后周铁灰", hex="#4E5A66", confidence="medium",
         anchor=("旧五代史", "周书·太祖纪", 113, "周书")),
    dict(id="beihan", name="北汉", dynasty="五代·北汉", start_year=951, end_year=979,
         capital="太原", capital_coord="112.55,37.87",
         region_note="刘旻据河东太原，附辽抗周宋，十国中最后归宋者。",
         color="北汉青", hex="#4A6A6E", confidence="medium",
         anchor=("新五代史", "东汉世家", 2364, "刘旻")),
    # —— 宋辽金夏 ——
    dict(id="song_north", name="宋", dynasty="北宋", start_year=960, end_year=1127,
         capital="开封", capital_coord="114.31,34.79",
         region_note="赵匡胤代后周，结束五代，据中原江南，北抗辽西抗夏，靖康陷于金。",
         color="北宋青白", hex="#6E8CA8", confidence="high",
         anchor=("宋史", "太祖纪", 6, "匡胤")),
    dict(id="song_south", name="宋", dynasty="南宋", start_year=1127, end_year=1279,
         capital="临安（今浙江杭州）", capital_coord="120.16,30.26",
         region_note="赵构南渡据江左，守江淮防线，抗金抗蒙，崖山海战后亡。",
         color="南宋天青", hex="#5A9AA8", confidence="high",
         anchor=("宋史", "高宗纪", 3801, "讳构")),
    dict(id="liao", name="辽", dynasty="契丹·辽", start_year=916, end_year=1125,
         capital="上京临潢府（今内蒙古巴林左旗）", capital_coord="119.38,43.97",
         region_note="耶律阿保机建契丹，据燕云十六州以北，游牧行国，后为金所灭。",
         color="辽苍", hex="#4E5E4A", confidence="medium",
         anchor=("辽史", "太祖纪", 128, "阿保机")),
    dict(id="jin", name="金", dynasty="金", start_year=1115, end_year=1234,
         capital="中都（今北京）", capital_coord="116.40,39.90",
         region_note="女真完颜部起白山黑水，灭辽破北宋，据淮北中原，后亡于蒙宋。",
         color="金白赭", hex="#8C7A3A", confidence="high",
         anchor=("金史", "太祖纪", 158, "阿骨打")),
    dict(id="xixia", name="西夏", dynasty="西夏", start_year=1038, end_year=1227,
         capital="兴庆府（今宁夏银川）", capital_coord="106.23,38.49",
         region_note="党项李氏据河西走廊与宁夏平原，三角于宋辽金之间，后亡于蒙古。",
         color="西夏碧", hex="#3E8A7A", confidence="medium",
         anchor=("宋史", "外国传·夏国", 1823, "元昊")),
    # —— 元明清 ——
    dict(id="mongol", name="蒙古", dynasty="蒙古汗国", start_year=1206, end_year=1271,
         capital="斡难河上游→哈拉和林", capital_coord="",
         region_note="铁木真统一漠北诸部，骑征服西域北中国，忽必烈建国号元前的汗国阶段。",
         color="蒙古玄棕", hex="#5C4A3A", confidence="low",
         anchor=("元史", "太祖纪", 14, "铁木真")),
    dict(id="yuan", name="元", dynasty="元朝", start_year=1271, end_year=1368,
         capital="大都（今北京）", capital_coord="116.40,39.90",
         region_note="忽必烈定国号元，灭宋一统，行省制遍设，末年红巾军起，廷北迁为北元。",
         color="元金灰", hex="#8C7A5E", confidence="high",
         anchor=("元史", "世祖纪", 212, "忽必烈")),
    dict(id="ming", name="明", dynasty="明朝", start_year=1368, end_year=1644,
         capital="南京→北京", capital_coord="116.40,39.90",
         region_note="朱元璋逐元恢复汉族政权，永乐后都北京，九边御蒙古，末年亡于李自成。",
         color="明朱", hex="#B83A2E", confidence="high",
         anchor=("明史", "太祖纪", 3, "元璋")),
    dict(id="qing", name="清", dynasty="后金·清", start_year=1616, end_year=1912,
         capital="盛京→北京", capital_coord="116.40,39.90",
         region_note="努尔哈赤建后金，皇太极改国号清，入关后据全国，末叶逊位。",
         color="清深蓝", hex="#2E3E5E", confidence="high",
         anchor=("清史稿", "太祖本纪", 4, "努尔哈齐")),
    # —— 立国边疆政权（战役侧出现的对立方） ——
    dict(id="xiongnu", name="匈奴", dynasty="匈奴汗国", start_year=-300, end_year=91,
         capital="单于庭（漠南/漠北徙置）", capital_coord="",
         region_note="漠北草原游牧政权，控弦之士数十万，汉初和亲，武帝后分裂西迁。",
         color="匈奴草原", hex="#6A7A4A", confidence="low",
         anchor=("史记", "匈奴列传", 4980, "匈奴")),
    dict(id="turk", name="突厥", dynasty="东突厥汗国", start_year=552, end_year=630,
         capital="牙帐（漠北郁督军山）", capital_coord="",
         region_note="阿尔金山一带游牧立国，控草原丝路，隋初分裂，贞观初为唐所破。",
         color="突厥漠黄", hex="#9C8A4A", confidence="low",
         anchor=("旧唐书", "太宗纪", 224, "突厥")),
    dict(id="tubo", name="吐蕃", dynasty="吐蕃王朝", start_year=618, end_year=842,
         capital="逻些（今西藏拉萨）", capital_coord="91.14,29.65",
         region_note="赞普据青藏高原，兼并羊同苏毗，盛唐时与唐争河西西域，后期分裂。",
         color="吐蕃雪", hex="#7A8CA8", confidence="medium",
         anchor=("旧唐书", "太宗纪", 314, "吐蕃")),
    dict(id="gaogouli", name="高句丽", dynasty="高句丽", start_year=-37, end_year=668,
         capital="平壤", capital_coord="125.76,39.03",
         region_note="据辽东与朝鲜半岛北部，城守立国，隋唐屡征，唐与新罗联军灭之。",
         color="高句丽松", hex="#4A7A6A", confidence="medium",
         anchor=("旧唐书", "太宗纪", 254, "高丽")),
    dict(id="wala", name="瓦剌", dynasty="瓦剌", start_year=1380, end_year=1690,
         capital="漠北游牧徙置", capital_coord="",
         region_note="漠北西蒙古部族联盟，也先时统一蒙古，土木堡俘明英宗，后分裂卫拉特诸部。",
         color="瓦剌驼黄", hex="#A68A5A", confidence="low",
         anchor=("明史", "成祖纪", 231, "瓦剌")),
]

# 未解分类（未进势力表的 belligerents）。
# reason: 归类说明；category 供台账域后续细分。
UNRESOLVED_CATEGORIES = {
    "REBEL": "义军/叛军：未建国号或自立伪号的民变武装，待军阀层登记",
    "WARLORD": "割据军阀：州牧/郡守/宗室擅兵一方，未列入建制政权谱系",
    "FOREIGN": "域外政权：本层为中国史谱系，域外交战方待世界势力层补录",
    "PIRATE": "海上武装：海盗/倭寇团伙，非政权，待海寇层登记",
    "LEGEND": "传说时代：神话部族首领，无信史政权可考",
}

# side 名称 → 势力 id 的关键词规则（有序，先专后泛）。
# 返回 faction_id；复合 side 名见 OVERRIDE_SIDES。
def match_faction(side_name: str, era: str) -> str | None:
    name = side_name.strip()
    year = _era_year(era)
    # —— 专名优先（多字国号先于单字泛称，避免被泛规则截走） ——
    if "匈奴" in name:
        return "xiongnu"
    if "突厥" in name:
        return "turk"
    if "吐蕃" in name:
        return "tubo"
    if "高句丽" in name or name == "高丽":
        return "gaogouli"
    if "瓦剌" in name:
        return "wala"
    if "前秦" in name:
        return "qianqin"
    if "前燕" in name:
        return "qianyan"
    if "后燕" in name:
        return "houyan"
    if "北魏" in name:
        return "beiyuan"
    if "东魏" in name:
        return "dongwei"
    if "西魏" in name:
        return "xiwei"
    if "后梁" in name:
        return "houliang"
    if "后周" in name:
        return "houzhou"
    if "北汉" in name:
        return "beihan"
    if "李存勖" in name or "河东" in name:
        return "jin_hedong"
    if "蒙古" in name:
        return "mongol"
    if "元军" in name or name == "元" or "北元" in name:
        return "yuan"
    if "后金" in name or "清军" in name or name == "清":
        return "qing"
    if "明军" in name or name == "明" or "朱元璋" in name:
        return "ming"
    if "新莽" in name:
        return "xin"
    if "曹操" in name or "曹军" in name:
        return "wei"
    if "孙刘" in name:
        return "__COALITION_WU_SHU__"
    if "辽" in name:
        return "liao"
    if "西夏" in name:
        return "xixia"
    if name == "金" or "金军" in name:
        return "jin"
    if name == "陈":
        return "chen"
    if name == "梁":
        return "liang"
    if "隋" in name:
        return "sui"
    if "唐" in name:
        return "tang"
    # —— 单字泛称（按年代分界） ——
    # 汉：西汉（含更始汉军）与东汉
    if name == "汉" or "汉军" in name:
        return "han_west" if year is not None and year <= 25 else "han_east"
    # 楚：先秦楚人 / 楚汉西楚
    if "楚" in name:
        return "chu" if year is not None and year < -221 else "chu_xi"
    # 秦：诸侯国 / 帝国
    if "秦" in name:
        return "qin_state" if year is not None and year < -221 else "qin_empire"
    if "齐" in name:
        return "qi"
    if name == "燕":
        return "yan"
    if "赵" in name:
        return "zhao"
    if "魏" in name:
        return "wei_state" if year is not None and year < -221 else "wei"
    if "韩" in name:
        return "han"
    if name == "吴" or "吴军" in name:
        return "wu_state" if year is not None and year <= -473 else "wu"
    if "蜀" in name:
        return "shu"
    # 晋：春秋晋 / 西晋 / 东晋
    if "晋" in name:
        if year is not None and year < -403:
            return "jin_state"
        return "jin_west" if year is not None and year < 317 else "jin_east"
    # 宋：诸侯宋 / 北宋 / 南宋
    if name == "宋" or "宋军" in name:
        if year is not None and year < 960:
            return "song_state"
        return "song_north" if year < 1127 else "song_south"
    if "鲁" in name:
        return "lu"
    if "郑" in name:
        return "zheng"
    if "周室" in name or name == "周":
        return "zhou"
    if "商" in name:
        return "shang"
    if name.startswith("夏桀") or name == "夏":
        return "xia"
    if "越" in name:
        return "yue"
    return None


# 复合 side 名 → 多个势力 id（一个联军 side 归多势力）。
OVERRIDE_SIDES = {
    "孙刘联军": ["wu", "shu"],
    "魏赵": ["wei_state", "zhao"],
    "韩魏": ["han", "wei_state"],
    "三晋": ["wei_state", "zhao", "han"],
    "楚·郑": ["chu", "zheng"],
    "齐楚": ["qi", "chu_xi"],
    "蒙宋联军": ["mongol", "song_south"],
    "赵军及诸侯": ["zhao"],
}

# side 名称 → 未解分类（未归势力的交战方）。
UNRESOLVED_RULES = [
    ("黄巾", "REBEL"), ("黄巢", "REBEL"), ("燕（", "REBEL"),
    ("朱泚", "REBEL"), ("顺（", "REBEL"),
    ("袁绍", "WARLORD"), ("公孙瓒", "WARLORD"), ("董卓", "WARLORD"),
    ("孙坚", "WARLORD"), ("张绣", "WARLORD"), ("孟达", "WARLORD"),
    ("诸葛诞", "WARLORD"), ("苏峻", "WARLORD"), ("隗嚣", "WARLORD"),
    ("刘武周", "WARLORD"), ("窦建德", "WARLORD"), ("王世充", "WARLORD"),
    ("刘黑闼", "WARLORD"), ("薛仁果", "WARLORD"), ("陈友谅", "WARLORD"),
    ("张士诚", "WARLORD"), ("智", "WARLORD"), ("高昌", "WARLORD"),
    ("日本", "FOREIGN"), ("大食", "FOREIGN"),
    ("倭寇", "PIRATE"),
    ("黄帝", "LEGEND"), ("蚩尤", "LEGEND"),
]


def _era_year(era: str) -> int | None:
    """战役 era 字段 → 整数年；公元前转负数；不可解析返回 None。"""
    if era is None:
        return None
    s = str(era).strip()
    if not s:
        return None
    neg = s.startswith("前")
    digits = "".join(ch for ch in s if ch.isdigit())
    if not digits:
        return None
    v = int(digits)
    return -v if neg else v


def _book_lines(book: str) -> list[str] | None:
    fn = BOOK_FILE.get(book)
    if not fn:
        return None
    path = os.path.join(BOOKS_DIR, fn)
    if not os.path.exists(path):
        return None
    with open(path, encoding="utf-8") as fh:
        return fh.read().splitlines()


def verify_anchors() -> list[str]:
    """逐势力核验锚点：行号越界 / 引文非逐字子串即报错。回源失败必须为 0。"""
    errs: list[str] = []
    for f in FACTIONS:
        book, chapter, line, quote = f["anchor"]
        lines = _book_lines(book)
        if lines is None:
            errs.append(f"{f['id']}: 语料文件缺失或未登记：{book}")
            continue
        if not (1 <= line <= len(lines)):
            errs.append(f"{f['id']}: 回源行号越界 {line}（《{book}》共 {len(lines)} 行）")
            continue
        if quote not in lines[line - 1]:
            errs.append(f"{f['id']}: 引文非《{book}·{chapter}》第 {line} 行逐字子串：{quote!r}")
    return errs


def _source_cell(f: dict) -> str:
    book, chapter, line, quote = f["anchor"]
    return f"《{book}·{chapter}》|line={line}|quote={quote}"


def load_campaigns() -> list[dict]:
    campaigns: list[dict] = []
    for name in sorted(os.listdir(CAMPAIGN_DIR)):
        if not name.endswith(".json"):
            continue
        with open(os.path.join(CAMPAIGN_DIR, name), encoding="utf-8") as fh:
            campaigns.append(json.load(fh))
    return campaigns


def classify(campaigns: list[dict]):
    """返回 (battle_rows, unresolved_rows, stats)。

    battle_rows: (faction_id, slug, role)
    unresolved_rows: dict 七列口径
    stats: 归入战役数 / 未解战役数 / 未解分类计数
    """
    battle_rows: list[tuple[str, str, str]] = []
    unresolved: dict[str, dict] = {}
    battle_factions: dict[str, set[str]] = {}
    unresolved_battles: dict[str, set[str]] = {}

    for c in campaigns:
        slug = c["id"]
        era = c.get("era", "")
        winner_side = (c.get("victory") or {}).get("side")
        sides = c.get("sides", [])
        for side in sides:
            sname = side.get("name", "")
            sid = side.get("id", "")
            role = "winner" if sid == winner_side else "loser"

            # 未解规则优先：割据号（如「郑（王世充）」）不得被春秋郑等泛称截走。
            category = None
            for kw, cat in UNRESOLVED_RULES:
                if kw in sname:
                    category = cat
                    break

            factions = None
            if category is None:
                factions = OVERRIDE_SIDES.get(sname)
                if factions is None:
                    fid = match_faction(sname, era)
                    if fid == "__COALITION_WU_SHU__":
                        factions = ["wu", "shu"]
                    elif fid is not None:
                        factions = [fid]

            if factions:
                for fid in factions:
                    battle_rows.append((fid, slug, role))
                    battle_factions.setdefault(slug, set()).add(fid)
                continue

            if category is None:
                category = "FOREIGN"  # 兜底：未匹配任何政权规则的交战方按域外待录
            reason = UNRESOLVED_CATEGORIES[category]
            unresolved.setdefault(
                f"faction-battle-{slug}-{sid}",
                {
                    "id": f"faction-battle-{slug}-{sid}",
                    "subject": sname,
                    "missingFields": f"归类：{category} —— {reason}；战役 belligerents：{sname}",
                    "triedSources": "faction-table|-|未命中势力底表;campaign-sides|-|战役 sides 原档未改",
                    "nextSources": "world-faction-layer|-|pending;warlord-layer|-|pending",
                    "retryPolicy": "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源",
                    "note": f"{c.get('title', slug)} 交战方未入中国政权谱系，待对应分层补录",
                },
            )
            unresolved_battles.setdefault(slug, set()).add(category)

    stats = {
        "faction_count": len(FACTIONS),
        "battle_rows": len(battle_rows),
        "campaigns_classified": len(battle_factions),
        "campaigns_unresolved": len(unresolved_battles),
        "unresolved_rows": len(unresolved),
        "by_category": {cat: 0 for cat in UNRESOLVED_CATEGORIES},
    }
    for slug, cats in unresolved_battles.items():
        for cat in cats:
            stats["by_category"][cat] += 1
    return battle_rows, list(unresolved.values()), stats


def _write_tsv(path: str, header: list[str], rows: list[list[str]], comment: str) -> None:
    lines = ["# " + comment, "# " + "\t".join(header)]
    for row in rows:
        lines.append("\t".join(row))
    with open(path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")


def write_outputs(battle_rows, unresolved_rows, stats) -> None:
    os.makedirs(CAMPAIGN_DIR, exist_ok=True)
    faction_rows = []
    for f in FACTIONS:
        faction_rows.append([
            f["id"], f["name"], f["dynasty"], str(f["start_year"]), str(f["end_year"]),
            f["capital"], f["capital_coord"], f["region_note"], f["color"], f["hex"],
            f["confidence"], _source_cell(f),
        ])
    _write_tsv(
        FACTIONS_TSV,
        ["id", "name", "dynasty", "start_year", "end_year", "capital", "capital_coord",
         "region_note", "color", "hex", "confidence", "source"],
        faction_rows,
        "势力（政权）底表：供 3D 沙盘着色与战役归类；source 锚点 book+line+quote 逐字可回源。",
    )
    battle_rows_sorted = sorted(battle_rows, key=lambda r: (r[1], r[0]))
    _write_tsv(
        BATTLES_TSV,
        ["faction_id", "battle_slug", "role"],
        [list(r) for r in battle_rows_sorted],
        "战役→势力归并表：role=winner/loser；一行一势力一战役。",
    )
    unresolved_sorted = sorted(unresolved_rows, key=lambda r: r["id"])
    _write_tsv(
        UNRESOLVED_TSV,
        ["id", "subject", "missingFields", "triedSources", "nextSources", "retryPolicy", "note"],
        [[r["id"], r["subject"], r["missingFields"], r["triedSources"], r["nextSources"],
          r["retryPolicy"], r["note"]] for r in unresolved_sorted],
        "势力层未解源表：未入中国政权谱系的交战方；三样口径齐全，待世界势力层/军阀层补录。",
    )


def run_check(write: bool) -> int:
    errs = verify_anchors()
    campaigns = load_campaigns()
    battle_rows, unresolved_rows, stats = classify(campaigns)

    # 表内一致性校验
    faction_ids = {f["id"] for f in FACTIONS}
    for fid, slug, role in battle_rows:
        if fid not in faction_ids:
            errs.append(f"faction_battles: 未知势力 {fid}（{slug}）")
        if role not in ("winner", "loser"):
            errs.append(f"faction_battles: role 非法 {role}（{slug}/{fid}）")
    for f in FACTIONS:
        if f["confidence"] not in CONFIDENCE:
            errs.append(f"{f['id']}: confidence 非法 {f['confidence']}")
        if f["capital_coord"] == "" and f["confidence"] != "low":
            errs.append(f"{f['id']}: 坐标留空必须降档 low")
        if not f["hex"].startswith("#") or len(f["hex"]) != 7:
            errs.append(f"{f['id']}: hex 色值非法 {f['hex']}")

    if errs:
        for e in errs:
            print("FAIL " + e)
        print(f"FACTIONS: FAIL（势力 {stats['faction_count']} / 归入战役 {stats['campaigns_classified']}"
              f" / 未解战役 {stats['campaigns_unresolved']} / 回源失败 {len([e for e in errs if '回源' in e or '语料' in e])}）")
        return 1

    if write:
        write_outputs(battle_rows, unresolved_rows, stats)

    print(f"FACTIONS: OK（势力 {stats['faction_count']} / 归入战役 {stats['campaigns_classified']}"
          f" / 战役归并行 {stats['battle_rows']} / 未解战役 {stats['campaigns_unresolved']}"
          f" / 未解行 {stats['unresolved_rows']} / 回源失败 0）")
    cats = " / ".join(f"{k} {v}" for k, v in stats["by_category"].items())
    print(f"  未解分类：{cats}")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="势力（政权）层构建与校验")
    ap.add_argument("--update", action="store_true", help="按底表重写三张 TSV")
    ap.add_argument("--check", action="store_true", help="只校验，不写文件")
    args = ap.parse_args()

    if not args.update and not args.check:
        args.update = True
    return run_check(write=args.update)


if __name__ == "__main__":
    sys.exit(main())
