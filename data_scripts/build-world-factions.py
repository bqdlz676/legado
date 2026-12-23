#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界侧势力（政权）层构建与校验脚本（纯标准库、幂等、默认只写本包产物）。

为什么:
  中国侧 ``build-factions.py`` 只收中国政权谱系；12 场世界战役的交战方在那张表里
  全部落为 FOREIGN 未解。本脚本在 campaigns/ 下另立三张世界表，与中国侧分表存放、
  不混写：世界古政权/城邦/联军按建制着色，供 3D 沙盘世界势力面归类。

列口径（沿用中国侧势力层，不自造字段名）:
  world_factions.tsv  id name dynasty start_year end_year capital capital_coord
                      region_note color hex confidence source
    - start_year / end_year: 公元前为负数；政权起讫用公元纪年概数。
    - capital_coord: "lng,lat"，WGS-84，5 位小数；无定址者留空并降档 low。
    - source: ``geonames:world_places_merged:<地名>``（底表有在盘条目，confidence
      medium）或 ``历史地理常识（无中文古籍锚点）``（底表无条目，confidence low）。
  world_faction_battles.tsv  faction_id battle_slug role
    - role: winner（victory.side 命中）/ loser（对阵另一方）。
  world_faction_battle_unresolved.tsv  七列口径同中国侧未解表；归不进建制政权的
    内战派系/部落残余在此登记原因，三样口径齐全。

红线:
  纯标准库；不联网；不碰 Kotlin；不本地编译；不做 git 写；不改战役 JSON 既有字段；
  不改中国侧 factions.tsv / faction_battles.tsv；不跑 data-manifest.py --update。

用法（仓库根）:
  python3 data_scripts/build-world-factions.py            --update：重写三张 TSV
  python3 data_scripts/build-world-factions.py --check   只校验，不写文件（门禁口径）
"""

from __future__ import annotations

import argparse
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
PLACES_MERGED = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map",
                             "modern", "world_places_merged.tsv")

WORLD_FACTIONS_TSV = os.path.join(CAMPAIGN_DIR, "world_factions.tsv")
WORLD_BATTLES_TSV = os.path.join(CAMPAIGN_DIR, "world_faction_battles.tsv")
WORLD_UNRESOLVED_TSV = os.path.join(CAMPAIGN_DIR, "world_faction_battle_unresolved.tsv")

CONFIDENCE = {"high", "medium", "low"}

# ---------------------------------------------------------------------------
# 世界势力底表。
# seat: 底表匹配地名（命中 world_places_merged 才填，否则留空走常识档）。
# coord: WGS-84，5 位小数；无定址留空。
# 配色口径：世界侧另起地中海色系，与中国侧土色谱系区分，hex 不沿抄中国侧。
# ---------------------------------------------------------------------------
FACTIONS = [
    # —— 古典地中海：希腊 / 波斯 / 马其顿 ——
    dict(id="persia_achaemenid", name="波斯", dynasty="阿契美尼德王朝",
         start_year=-550, end_year=-330, capital="波斯波利斯",
         coord="52.89000,29.93000", seat="波斯波利斯",
         region_note="伊朗高原集权帝国，灭吕底亚巴比伦，两征希腊，亚历山大东侵后瓦解。",
         color="世·波斯菊金", hex="#C2A24A", confidence="medium"),
    dict(id="athens", name="雅典", dynasty="雅典城邦",
         start_year=-900, end_year=-146, capital="雅典",
         coord="23.73000,37.98000", seat="雅典",
         region_note="阿提卡半岛海上城邦，重装步兵与三列桨战舰，希波战争中希腊盟主之一。",
         color="世·雅典灰蓝", hex="#5A7FA8", confidence="medium"),
    dict(id="sparta", name="斯巴达", dynasty="斯巴达城邦",
         start_year=-900, end_year=-192, capital="斯巴达",
         coord="22.43000,37.07000", seat="斯巴达",
         region_note="伯罗奔尼撒军事城邦，双王制与公民兵体系，伯罗奔尼撒战争后称雄希腊。",
         color="世·斯巴达铁灰", hex="#4A4E52", confidence="medium"),
    dict(id="greek_league", name="希腊联军", dynasty="泛希腊城邦联盟",
         start_year=-500, end_year=-322, capital="雅典（盟主城邦，联盟无常设中枢）",
         coord="23.73000,37.98000", seat="",
         region_note="希波战争中雅典、斯巴达及诸城邦临时军事同盟，按战役会盟，非统一政权。",
         color="世·盟白灰", hex="#7E8A96", confidence="low"),
    dict(id="macedon", name="马其顿", dynasty="马其顿王国（阿吉德）",
         start_year=-808, end_year=-168, capital="佩拉（Pella）",
         coord="22.51670,40.75830", seat="",
         region_note="希腊北部王国，腓力二世改组军制，亚历山大灭波斯，继业者战争后并入罗马。",
         color="世·马其顿猩红", hex="#B83A4E", confidence="low"),
    # —— 罗马 / 迦太基 / 希腊化诸王国 ——
    dict(id="rome_republic", name="罗马共和国", dynasty="罗马共和国",
         start_year=-509, end_year=-27, capital="罗马",
         coord="12.50000,41.90000", seat="罗马",
         region_note="拉丁姆城邦发展为共和体制，统一意大利，三战迦太基，内战终为帝制取代。",
         color="世·罗马古铜", hex="#A86A3C", confidence="medium"),
    dict(id="rome_empire", name="罗马帝国", dynasty="罗马帝国（早期帝国）",
         start_year=-27, end_year=476, capital="罗马",
         coord="12.50000,41.90000", seat="罗马",
         region_note="屋大维后元首制帝国，环地中海疆域，三世纪危机后西境退守，条顿堡止步莱茵河。",
         color="世·帝国紫", hex="#7A3B6E", confidence="medium"),
    dict(id="carthage", name="迦太基", dynasty="迦太基城邦",
         start_year=-814, end_year=-146, capital="迦太基",
         coord="10.32000,36.85000", seat="迦太基",
         region_note="腓尼基北非殖民城邦，控西地中海商路，两次布匿战争后败于罗马而毁城。",
         color="世·腓尼基海绿", hex="#2E7A72", confidence="medium"),
    dict(id="egypt_ptolemaic", name="托勒密埃及", dynasty="托勒密王国",
         start_year=-305, end_year=-30, capital="亚历山大里亚",
         coord="29.92000,31.20000", seat="亚历山大",
         region_note="亚历山大部将托勒密所建希腊化王国，都亚历山大里亚，克利奥帕特拉后亡于罗马。",
         color="世·尼罗深绿", hex="#3E6E5A", confidence="medium"),
    dict(id="seleucid", name="塞琉古", dynasty="塞琉古王国",
         start_year=-312, end_year=-63, capital="安条克",
         coord="36.16000,36.20000", seat="安条克",
         region_note="亚历山大继业者王国，据两河至中亚，与罗马、帕提亚交战后渐衰，终为罗马所并。",
         color="世·塞琉古驼", hex="#9A7A4E", confidence="medium"),
    dict(id="persia_sassanid", name="萨珊波斯", dynasty="萨珊王朝",
         start_year=224, end_year=651, capital="泰西封",
         coord="44.58000,33.09000", seat="泰西封",
         region_note="波斯第二帝国，复兴祆教国教，与罗马拜占庭长期拉锯，阿拉伯征服后瓦解。",
         color="世·萨珊黛", hex="#4A5A7A", confidence="medium"),
    # —— 拜占庭 / 阿拉伯诸王朝 ——
    dict(id="byzantine", name="拜占庭", dynasty="东罗马帝国",
         start_year=395, end_year=1453, capital="君士坦丁堡",
         coord="28.98000,41.01000", seat="君士坦丁堡",
         region_note="罗马帝国东半部，都君士坦丁堡，曼齐克特后小亚细亚防务崩解，1453 亡于奥斯曼。",
         color="世·拜占庭绯红", hex="#8B2E4F", confidence="medium"),
    dict(id="arab_rashidun", name="阿拉伯帝国", dynasty="正统哈里发时期",
         start_year=632, end_year=661, capital="麦地那",
         coord="39.61000,24.47000", seat="麦地那",
         region_note="穆罕默德后继者四大哈里发扩张，灭萨珊、占黎凡特埃及，后转入倭马亚世袭王朝。",
         color="世·沙绿", hex="#4E7A5A", confidence="medium"),
    dict(id="umayyad", name="倭马亚", dynasty="倭马亚王朝",
         start_year=661, end_year=750, capital="大马士革",
         coord="36.29000,33.51000", seat="大马士革",
         region_note="叙利亚世袭哈里发国，疆域西抵伊比利亚，东达中亚，阿拔斯革命后倾覆。",
         color="世·倭马亚青", hex="#2E6E6A", confidence="medium"),
    dict(id="abbasid", name="阿拔斯", dynasty="阿拔斯王朝",
         start_year=750, end_year=1258, capital="巴格达",
         coord="44.37000,33.31000", seat="巴格达",
         region_note="都巴格达，阿拉伯黄金时代中心，九世纪后诸侯割据，1258 蒙古陷城而亡。",
         color="世·阿拔斯墨绿", hex="#3E5E4A", confidence="medium"),
    dict(id="seljuk", name="塞尔柱", dynasty="塞尔柱突厥王朝",
         start_year=1037, end_year=1194, capital="伊斯法罕",
         coord="51.67000,32.65000", seat="伊斯法罕",
         region_note="突厥游牧部族所建，据波斯与安纳托利亚，曼齐克特败拜占庭，后分裂为诸苏丹国。",
         color="世·塞尔柱沙黄", hex="#A88A3E", confidence="medium"),
    dict(id="ayyubid", name="阿尤布", dynasty="阿尤布王朝",
         start_year=1171, end_year=1260, capital="开罗",
         coord="31.24000,30.04000", seat="开罗",
         region_note="萨拉丁所建库尔德王朝，据埃及叙利亚，哈丁角灭十字军野战主力，后为马穆鲁克取代。",
         color="世·阿尤布深绿", hex="#2F6B4F", confidence="medium"),
    dict(id="crusader_jerusalem", name="耶路撒冷王国", dynasty="十字军国家",
         start_year=1099, end_year=1291, capital="耶路撒冷",
         coord="35.22000,31.78000", seat="耶路撒冷",
         region_note="第一次十字军东征所建拉丁王国，控黎凡特沿岸，哈丁角后失耶路撒冷，1291 丢阿卡。",
         color="世·十字赭白", hex="#A87A5A", confidence="medium"),
    # —— 草原 / 中亚 / 南亚 / 安纳托利亚 ——
    dict(id="mongol_world", name="蒙古汗国", dynasty="世界侧蒙古汗国（西征阶段）",
         start_year=1206, end_year=1271, capital="哈拉和林",
         coord="102.83700,47.19200", seat="",
         region_note="成吉思汗统一漠北后的扩张阶段，三子分封诸汗国；与中国侧蒙古条目分表不混。",
         color="世·草原玄", hex="#6A5240", confidence="low"),
    dict(id="golden_horde", name="金帐汗国", dynasty="术赤汗国",
         start_year=1242, end_year=1502, capital="萨莱（伏尔加下游，新旧两城址）",
         coord="46.15000,48.52000", seat="",
         region_note="蒙古西征后术赤封地，控钦察草原与罗斯诸邦，十五世纪分裂，为莫斯科与克里米亚所代。",
         color="世·金帐霜金", hex="#C0A25E", confidence="low"),
    dict(id="timurid", name="帖木儿", dynasty="帖木儿帝国",
         start_year=1370, end_year=1507, capital="撒马尔罕",
         coord="66.96000,39.65000", seat="撒马尔罕",
         region_note="帖木儿以中亚撒马尔罕为中心征服波斯、河中与印度北部，后裔南下建莫卧儿。",
         color="世·帖木儿赭", hex="#9A5533", confidence="medium"),
    dict(id="mughal", name="莫卧儿", dynasty="莫卧儿帝国",
         start_year=1526, end_year=1857, capital="德里",
         coord="77.21000,28.61000", seat="德里",
         region_note="巴布尔所建印度次大陆伊斯兰帝国，阿克巴后疆域极盛，十九世纪沦为英国殖民附庸。",
         color="世·孔雀青", hex="#2E8A8A", confidence="medium"),
    dict(id="ottoman", name="奥斯曼", dynasty="奥斯曼帝国",
         start_year=1299, end_year=1923, capital="伊斯坦布尔（君士坦丁堡）",
         coord="28.98000,41.01000", seat="君士坦丁堡",
         region_note="安纳托利亚突厥王朝，1453 取君士坦丁堡，控巴尔干与地中海东岸，一战后解体。",
         color="世·奥斯曼红", hex="#B03A3A", confidence="medium"),
    # —— 东亚边缘 ——
    dict(id="japan", name="日本", dynasty="平安/战国时代",
         start_year=794, end_year=1573, capital="京都",
         coord="135.77000,35.01000", seat="京都",
         region_note="平安京朝廷至战国大名割据阶段；与中国侧战役中的日本海盗/倭寇条目分属不同分层。",
         color="世·樱灰", hex="#9C6E7A", confidence="medium"),
    dict(id="korea", name="朝鲜", dynasty="高丽/朝鲜王朝",
         start_year=918, end_year=1910, capital="汉城（今首尔）",
         coord="126.98000,37.57000", seat="首尔",
         region_note="朝鲜半岛王氏高丽与李氏朝鲜，半岛农耕政权，邻接辽金蒙古与明清。",
         color="世·青瓷", hex="#5E9A8A", confidence="medium"),
    # —— 中世纪西欧 / 部落联军 / 近代 ——
    dict(id="normandy", name="诺曼公国", dynasty="诺曼底公国",
         start_year=911, end_year=1259, capital="鲁昂",
         coord="1.10000,49.44000", seat="鲁昂",
         region_note="维京定居者罗洛受封法兰西西境，1066 公爵威廉征服英格兰，后并入法王领地。",
         color="世·诺曼银蓝", hex="#4C6E9A", confidence="medium"),
    dict(id="anglo_saxon_england", name="英格兰", dynasty="盎格鲁-撒克逊时期",
         start_year=871, end_year=1066, capital="伦敦",
         coord="-0.13000,51.51000", seat="伦敦",
         region_note="威塞克斯统一不列颠七国后的盎格鲁-撒克逊王国，黑斯廷斯败于诺曼后易主。",
         color="世·金棕", hex="#7A6A3E", confidence="medium"),
    dict(id="germanic_tribes", name="日耳曼诸部", dynasty="切鲁西等部落联盟",
         start_year=-100, end_year=9, capital="无定址（莱茵河以东森林徙置）",
         coord="", seat="",
         region_note="条顿堡之战中阿米尼乌斯所部切鲁西等日耳曼部落联盟，未建国号，属部族武装层级。",
         color="世·林绿", hex="#3E6B3E", confidence="low"),
    dict(id="france_napoleonic", name="法国", dynasty="法兰西第一帝国（拿破仑）",
         start_year=1804, end_year=1815, capital="巴黎",
         coord="2.35000,48.86000", seat="巴黎",
         region_note="拿破仑帝制法国，滑铁卢败于第七次反法同盟，百日王朝终结，波旁复辟。",
         color="世·法兰西蓝", hex="#3A5AA8", confidence="medium"),
    dict(id="allied_coalition", name="反法同盟", dynasty="第七次反法同盟（英荷普联军）",
         start_year=1815, end_year=1815, capital="无固定中枢（联军分属英荷普诸国）",
         coord="", seat="",
         region_note="滑铁卢战役中英威灵顿部、荷比军与布吕歇尔普军的临时联盟，非单一政权。",
         color="世·同盟灰", hex="#6E7A8A", confidence="low"),
]

# 战役 side id → 世界势力 id 列表（一个联军 side 归多势力时列出多项）。
# 键：战役 slug；值：{ side_id: [faction_id, ...] }。
SIDE_MAP = {
    "actium": {"octavian": ["rome_republic"], "antony": ["egypt_ptolemaic"]},
    "gaugamela": {"macedon": ["macedon"], "persia": ["persia_achaemenid"]},
    "hastings": {"norman": ["normandy"], "england": ["anglo_saxon_england"]},
    "hattin": {"ayyubid": ["ayyubid"], "jerusalem": ["crusader_jerusalem"]},
    "manzikert": {"seljuk": ["seljuk"], "byzantium": ["byzantine"]},
    "marathon": {"athens": ["athens"], "persia": ["persia_achaemenid"]},
    "plataea": {"greek": ["greek_league"], "persia": ["persia_achaemenid"]},
    "salamis": {"greece": ["greek_league"], "persia": ["persia_achaemenid"]},
    "teutoburg": {"germanic": ["germanic_tribes"], "rome": ["rome_empire"]},
    "thermopylae": {"greece": ["greek_league"], "persia": ["persia_achaemenid"]},
    "waterloo": {"france": ["france_napoleonic"], "allied": ["allied_coalition"]},
    "zama": {"rome": ["rome_republic"], "carthage": ["carthage"]},
}

# 未进建制政权谱系的交战方残余（内战派系 / 个人集团）。
# 七列口径同中国侧未解表。
UNRESOLVED = [
    dict(
        id="world-faction-battle-actium-antony-faction",
        subject="安东尼（后三头）罗马内战派系",
        missingFields="归类：CIVIL-FACTION —— 罗马内战派系：side「安东尼/埃及」中托勒密埃及已归 egypt_ptolemaic；安东尼所率罗马后三头集团属内战派系，非建制政权，待内战/军阀层登记。",
        triedSources="world-faction-table|-|未命中建制政权底表;campaign-sides|-|战役 sides 原档未改",
        nextSources="civil-war-faction-layer|-|pending;warlord-layer|-|pending",
        retryPolicy="weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源",
        note="亚克兴海战：派系武装与埃及联军混编，本表只落建制政权一侧，派系残余在此挂账。",
    ),
]


def _source_cell(f: dict) -> str:
    if f["seat"]:
        return f"geonames:world_places_merged:{f['seat']}"
    return "历史地理常识（无中文古籍锚点）"


def load_world_campaigns() -> list[dict]:
    campaigns: list[dict] = []
    for name in sorted(os.listdir(CAMPAIGN_DIR)):
        if not name.endswith(".json"):
            continue
        with open(os.path.join(CAMPAIGN_DIR, name), encoding="utf-8") as fh:
            doc = json.load(fh)
        if doc.get("dir") == "world":
            campaigns.append(doc)
    return campaigns


def load_places_merged() -> dict[str, tuple[float, float]]:
    """读 world_places_merged.tsv，name_zh → (lon, lat)；缺失返回空表。"""
    places: dict[str, tuple[float, float]] = {}
    if not os.path.exists(PLACES_MERGED):
        return places
    with open(PLACES_MERGED, encoding="utf-8") as fh:
        for line in fh:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            cols = line.split("\t")
            if len(cols) < 4:
                continue
            try:
                places[cols[1]] = (float(cols[2]), float(cols[3]))
            except ValueError:
                continue
    return places


def verify(places: dict[str, tuple[float, float]], campaigns: list[dict]) -> list[str]:
    errs: list[str] = []
    faction_ids = [f["id"] for f in FACTIONS]
    if len(faction_ids) != len(set(faction_ids)):
        errs.append("world_factions: 势力 id 有重复")

    for f in FACTIONS:
        if f["confidence"] not in CONFIDENCE:
            errs.append(f"{f['id']}: confidence 非法 {f['confidence']}")
        if f["coord"] == "" and f["confidence"] != "low":
            errs.append(f"{f['id']}: 坐标留空必须降档 low")
        if not f["hex"].startswith("#") or len(f["hex"]) != 7:
            errs.append(f"{f['id']}: hex 色值非法 {f['hex']}")
        if f["seat"]:
            if f["confidence"] != "medium":
                errs.append(f"{f['id']}: geonames 条目必须记 medium")
            if f["seat"] not in places:
                errs.append(f"{f['id']}: 底表无条目 {f['seat']}，不得记 geonames")
            else:
                lon, lat = places[f["seat"]]
                try:
                    flon, flat = (float(x) for x in f["coord"].split(","))
                    if abs(flon - lon) > 1e-4 or abs(flat - lat) > 1e-4:
                        errs.append(f"{f['id']}: 坐标与底表不符 {f['seat']} "
                                    f"表内 {lon},{lat} / 表内 {f['coord']}")
                except ValueError:
                    errs.append(f"{f['id']}: 坐标格式非法 {f['coord']}")
        else:
            if f["confidence"] != "low":
                errs.append(f"{f['id']}: 无底表条目必须记 low")

    slugs = {c["id"] for c in campaigns}
    for slug, side_map in SIDE_MAP.items():
        if slug not in slugs:
            errs.append(f"{slug}: 战役 JSON 不存在")
            continue
        doc = next(c for c in campaigns if c["id"] == slug)
        winner_side = (doc.get("victory") or {}).get("side")
        sides = {s["id"] for s in doc.get("sides", [])}
        if set(side_map) != sides:
            errs.append(f"{slug}: SIDE_MAP 与战役 sides 不一致 {sorted(sides)}")
        for sid, fids in side_map.items():
            for fid in fids:
                if fid not in set(faction_ids):
                    errs.append(f"{slug}/{sid}: 未知势力 {fid}")
            if sid == winner_side:
                continue
        # role 由 victory.side 推导，下面归类时再核
    return errs


def classify(campaigns: list[dict]):
    battle_rows: list[tuple[str, str, str]] = []
    campaign_classified: set[str] = set()
    for c in campaigns:
        slug = c["id"]
        winner_side = (c.get("victory") or {}).get("side")
        side_map = SIDE_MAP.get(slug, {})
        for side in c.get("sides", []):
            sid = side.get("id", "")
            role = "winner" if sid == winner_side else "loser"
            for fid in side_map.get(sid, []):
                battle_rows.append((fid, slug, role))
                campaign_classified.add(slug)
    stats = {
        "faction_count": len(FACTIONS),
        "battle_rows": len(battle_rows),
        "campaigns_classified": len(campaign_classified),
        "unresolved_rows": len(UNRESOLVED),
        "by_confidence": {k: 0 for k in sorted(CONFIDENCE)},
        "by_source": {"geonames": 0, "common_sense": 0},
    }
    for f in FACTIONS:
        stats["by_confidence"][f["confidence"]] += 1
        stats["by_source"]["geonames" if f["seat"] else "common_sense"] += 1
    return battle_rows, stats


def _write_tsv(path: str, header: list[str], rows: list[list[str]], comment: str) -> None:
    lines = ["# " + comment, "# " + "\t".join(header)]
    for row in rows:
        lines.append("\t".join(row))
    with open(path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")


def write_outputs(battle_rows, stats) -> None:
    os.makedirs(CAMPAIGN_DIR, exist_ok=True)
    faction_rows = []
    for f in FACTIONS:
        faction_rows.append([
            f["id"], f["name"], f["dynasty"], str(f["start_year"]), str(f["end_year"]),
            f["capital"], f["coord"], f["region_note"], f["color"], f["hex"],
            f["confidence"], _source_cell(f),
        ])
    _write_tsv(
        WORLD_FACTIONS_TSV,
        ["id", "name", "dynasty", "start_year", "end_year", "capital", "capital_coord",
         "region_note", "color", "hex", "confidence", "source"],
        faction_rows,
        "世界侧势力底表：与中国侧 factions.tsv 分表存放；source 为 geonames 底表条目或历史地理常识。",
    )
    battle_rows_sorted = sorted(battle_rows, key=lambda r: (r[1], r[0]))
    _write_tsv(
        WORLD_BATTLES_TSV,
        ["faction_id", "battle_slug", "role"],
        [list(r) for r in battle_rows_sorted],
        "世界战役→势力归并表：role=winner/loser；一行一势力一战役。",
    )
    unresolved_sorted = sorted(UNRESOLVED, key=lambda r: r["id"])
    _write_tsv(
        WORLD_UNRESOLVED_TSV,
        ["id", "subject", "missingFields", "triedSources", "nextSources",
         "retryPolicy", "note"],
        [[r["id"], r["subject"], r["missingFields"], r["triedSources"], r["nextSources"],
          r["retryPolicy"], r["note"]] for r in unresolved_sorted],
        "世界势力层未解源表：内战派系/个人集团等非建制武装；三样口径齐全，待内战/军阀层补录。",
    )


def run_check(write: bool) -> int:
    places = load_places_merged()
    campaigns = load_world_campaigns()
    errs = verify(places, campaigns)
    battle_rows, stats = classify(campaigns)

    for fid, slug, role in battle_rows:
        if role not in ("winner", "loser"):
            errs.append(f"world_faction_battles: role 非法 {role}（{slug}/{fid}）")

    if errs:
        for e in errs:
            print("FAIL " + e)
        print(f"WORLD-FACTIONS: FAIL（势力 {stats['faction_count']} / "
              f"归入战役 {stats['campaigns_classified']} / 归并行 {stats['battle_rows']} / "
              f"未解行 {stats['unresolved_rows']}）")
        return 1

    if write:
        write_outputs(battle_rows, stats)

    conf = " / ".join(f"{k} {v}" for k, v in stats["by_confidence"].items())
    print(f"WORLD-FACTIONS: OK（势力 {stats['faction_count']} / "
          f"归入战役 {stats['campaigns_classified']} / 归并行 {stats['battle_rows']} / "
          f"未解行 {stats['unresolved_rows']}）")
    print(f"  confidence 分列：{conf}；geonames {stats['by_source']['geonames']} / "
          f"常识 {stats['by_source']['common_sense']}")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="世界侧势力层构建与校验")
    ap.add_argument("--update", action="store_true", help="按底表重写三张 TSV")
    ap.add_argument("--check", action="store_true", help="只校验，不写文件")
    args = ap.parse_args()

    if not args.update and not args.check:
        args.update = True
    return run_check(write=args.update)


if __name__ == "__main__":
    sys.exit(main())
