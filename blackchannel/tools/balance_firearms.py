#!/usr/bin/env python3
"""Normalize ordinary TaCZ/LRAdd and Superb Warfare firearms without touching recipes or explosives."""

from __future__ import annotations

import json
import hashlib
import zipfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
TACZ = ROOT / "tacz"
SBW_JAR = ROOT.parent / "superbwarfare-0.8.9-mc1.20.1-95d7cfe4e-all.jar"
SBW_OUT = ROOT / "src/main/resources/data/superbwarfare/sbw/guns"


TACZ_DEFAULT = {
    "aa12": (20, .08), "ai_awp": (20, .65), "ak47": (7.5, .30), "aug": (6.5, .25),
    "b93r": (4.25, .08), "cz75": (5, .08), "db_long": (22, .08), "db_short": (18, .08),
    "deagle": (9, .25), "deagle_golden": (9, .25), "fn_evolys": (6, .25), "fn_fal": (10, .40),
    "g36k": (6.5, .25), "glock_17": (5, .08), "hk_g3": (10, .40), "hk_mk23": (6, .12),
    "hk416d": (6.5, .25), "hk_mp5a5": (4.5, .10), "kar98": (18, .55), "lonetrail": (18, .55),
    "m1014": (22, .08), "m107": (30, .85), "m16a1": (6.5, .25), "m16a4": (6.5, .25),
    "m1911": (6, .12), "m249": (6, .25), "m4a1": (6.5, .25), "m700": (18, .55),
    "m870": (22, .08), "m95": (32, .90), "m9a4": (5, .08), "minigun": (5, .25),
    "mk14": (10.5, .42), "p320": (5, .08), "p90": (4.75, .18), "qbz_191": (6.5, .25),
    "qbz_95": (6.5, .25), "rhino357": (9, .25), "rpk": (7.5, .32), "scar_h": (10, .40),
    "scar_l": (6.5, .25), "sks_tactical": (9, .35), "spas_12": (22, .08), "spr15hb": (6.5, .25),
    "springfield1873": (14, .40), "taurus500": (10, .30), "taurus943": (5, .08), "timeless50": (9, .25),
    "type_81": (7.5, .30), "ump45": (5.25, .12), "uzi": (4.5, .10), "vector45": (4.25, .10),
}

LRADD = {
    "acr": (6.5, .25), "ai_awm": (20, .65), "ash12": (8.5, .35), "aug": (6.5, .25), "axmc": (22, .70),
    "bam4": (6.5, .25), "famas": (6.5, .25), "gauss_rifle": (28, .85), "m200": (22, .70),
    "g3_sg2": (10.5, .42), "hk433": (6.5, .25), "mag7": (20, .08), "malorian": (9, .25),
    "mcx": (6.5, .25), "mdr_223": (6.5, .25),
    "mdr_308": (10, .40), "mg42": (7.5, .32), "mk47": (7.5, .30), "nailgun": (4, .05),
    "nitro_505": (20, .65), "p250": (5, .08), "p90": (4.75, .18), "pp19": (4.5, .10),
    "qbz191_em": (7, .30), "rfb": (10, .40), "sa58": (7.5, .30), "sg553": (7, .28),
    "smg45": (5.25, .12), "txc": (9, .35), "ultimax100": (6, .25), "xm8": (6.5, .25),
}

LRL = {
    "ai_awp_asiimov": (20, .65), "ak200_power": (7, .28), "ak200_sky": (7, .28),
    "ak12_blackgold": (6.5, .25), "ak47_asiimov": (7.5, .30), "ak47_supercharged": (7.5, .30),
    "ash12_pity": (8.5, .35), "aug_security": (6.5, .25), "aug_ywzj": (6.5, .25),
    "db_long_super": (22, .08), "deagle_conspiracy": (9, .25), "deagle_pilot": (9, .25),
    "glock_17_highbeam": (5, .08), "glock_17_silverpurple": (5, .08),
    "hk416d_blackice": (6.5, .25), "hk416d_ocean": (6.5, .25), "hk416d_security": (6.5, .25),
    "hk_mp5a5_agent": (4.5, .10), "hk_mp5a5_cyrex": (4.5, .10), "m16a4_ocean": (6.5, .25),
    "m4a1_silverpurple": (6.5, .25), "m4a1_temukau": (6.5, .25), "m4a1_turbine": (6.5, .25),
    "m4a1_zero": (6.5, .25), "m700_ocean": (18, .55), "mdr_223_blackice": (6.5, .25),
    "mdr_223_pity": (6.5, .25), "mdr_308_dawn": (10, .40), "mp7_cirrus": (4.75, .18),
    "ngsw_r_pity": (8.5, .35), "p320_doctor": (5, .08), "p90_asiimov": (4.75, .18),
    "p90_cold_blooded": (4.75, .18), "p90_industries": (4.75, .18), "pp19_shark": (4.5, .10),
    "qbz191_blackice": (6.5, .25), "qbz95_arasaka": (6.5, .25), "qbz95_piano": (6.5, .25),
    "qbz_95_industries": (6.5, .25), "rd704_asiimov": (7.5, .30), "rd704_blackice": (7.5, .30),
    "sa58_medic": (7.5, .30), "scar_l_ocean": (6.5, .25), "spr_15_medic": (6.5, .25),
    "ump45_crimson_foil": (5.25, .12), "ump45_hurrican": (5.25, .12),
    "vector45_silverpurple": (4.25, .10),
}

SBW = {
    "aa_12": (1.75, .08), "ak_12": (6.5, .25), "ak_47": (7.5, .30), "awm": (20, .65),
    "devotion": (6, .25), "glock_17": (5, .08), "glock_18": (4.25, .08), "hk_416": (6.25, .25),
    "homemade_shotgun": (1.75, .05), "hunting_rifle": (20, .65), "insidious": (6.5, .25),
    "k_98": (18, .55), "m_1911": (6, .12), "m_2_hb": (24, .70), "m_4": (6.25, .25),
    "m_60": (7.5, .32), "m_870": (1.75, .08), "m_98b": (22, .70), "marlin": (12, .40),
    "minigun": (5, .25), "mk_14": (10.5, .42), "mosin_nagant": (18, .55), "mp_443": (5, .08),
    "mp_5": (4.5, .10), "ntw_20": (32, .90), "qbz_191": (6.5, .25), "qbz_95": (6.5, .25),
    "ql_1031": (6, .30), "rpk": (7.5, .30), "sentinel": (18, .65), "sks": (9, .35),
    "svd": (12, .45), "trachelium": (10, .40), "vector": (4.25, .10),
}

SHOTGUNS = {"aa12", "db_long", "db_short", "m1014", "m870", "spas_12", "mag7", "db_long_super"}
SNIPERS = {"ai_awp", "kar98", "lonetrail", "m107", "m700", "m95", "springfield1873",
           "ai_awm", "axmc", "gauss_rifle", "m200", "nitro_505", "ai_awp_asiimov", "m700_ocean"}
SMALL_ARMS = {"b93r", "cz75", "deagle", "deagle_golden", "glock_17", "hk_mk23", "hk_mp5a5",
              "m1911", "m9a4", "p320", "p90", "rhino357", "taurus500", "taurus943", "timeless50",
              "ump45", "uzi", "vector45", "malorian", "nailgun", "p250", "pp19", "smg45"}

MODE_TARGETS = {
    "fn_fal": {"auto": (-.5, -.02)}, "hk_g3": {"auto": (-1, -.05)},
    "mk14": {"auto": (-1.5, -.07)}, "spr15hb": {"semi": (2, .07)},
    "type_81": {"semi": (1, .05)}, "p90": {"burst": (0, 0)}, "spas_12": {"burst": (0, 0)},
}

SBW_HEAD = {
    "aa_12": 1.25, "homemade_shotgun": 1.25, "m_870": 1.25,
    "awm": 2.0, "hunting_rifle": 2.0, "k_98": 2.0, "m_98b": 2.0,
    "mosin_nagant": 2.0, "ntw_20": 2.0, "sentinel": 2.0,
}


def strip_json_comments(text: str) -> str:
    out: list[str] = []
    i = 0
    quote = False
    escaped = False
    while i < len(text):
        ch = text[i]
        if quote:
            out.append(ch)
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                quote = False
            i += 1
            continue
        if ch == '"':
            quote = True
            out.append(ch)
            i += 1
            continue
        if ch == "/" and i + 1 < len(text) and text[i + 1] == "/":
            while i < len(text) and text[i] not in "\r\n":
                i += 1
            continue
        if ch == "/" and i + 1 < len(text) and text[i + 1] == "*":
            i += 2
            while i + 1 < len(text) and text[i:i + 2] != "*/":
                i += 1
            i += 2
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def load_jsonc(path: Path) -> dict:
    return json.loads(strip_json_comments(path.read_text(encoding="utf-8-sig")))


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def round_value(value: float) -> int | float:
    value = round(value, 3)
    return int(value) if value.is_integer() else value


def headshot_for(gun_id: str) -> float:
    if gun_id in SHOTGUNS:
        return 1.25
    if gun_id in SNIPERS:
        return 2.0
    if gun_id in SMALL_ARMS or any(token in gun_id for token in ("glock", "p90", "pp19", "ump45", "vector45", "mp5")):
        return 1.5
    return 1.75


def balance_tacz_file(path: Path, gun_id: str, damage: float, armor_ignore: float) -> None:
    data = load_jsonc(path)
    bullet = data["bullet"]
    extra = bullet.setdefault("extra_damage", {})
    adjusts = extra.get("damage_adjust", [])
    close = next((entry.get("damage") for entry in adjusts if isinstance(entry.get("damage"), (int, float))), bullet["damage"])
    ratio = damage / close if close else 1.0
    bullet["damage"] = round_value(damage)
    for entry in adjusts:
        if isinstance(entry.get("damage"), (int, float)):
            entry["damage"] = round_value(entry["damage"] * ratio)
    extra["armor_ignore"] = armor_ignore
    extra["head_shot_multiplier"] = headshot_for(gun_id)
    for values in data.get("fire_mode_adjust", {}).values():
        if isinstance(values.get("damage"), (int, float)):
            values["damage"] = round_value(values["damage"] * ratio)
    for mode, (damage_add, armor_add) in MODE_TARGETS.get(gun_id, {}).items():
        values = data.setdefault("fire_mode_adjust", {}).setdefault(mode, {})
        values["damage"] = damage_add
        values["armor_ignore"] = armor_add
        values["head_shot_multiplier"] = 0
    write_json(path, data)


def balance_tacz() -> None:
    packs = [
        (TACZ / "tacz_default_gun/data/tacz/data/guns", TACZ_DEFAULT),
        (TACZ / "lradd_default_gun/data/lradd/data/guns", LRADD),
        (TACZ / "lradd_default_gun/data/lrl/data/guns", LRL),
    ]
    for directory, mapping in packs:
        for gun_id, (damage, armor_ignore) in mapping.items():
            path = directory / f"{gun_id}_data.json"
            if not path.is_file():
                raise FileNotFoundError(path)
            balance_tacz_file(path, gun_id, damage, armor_ignore)

    lr_attachments = TACZ / "lradd_default_gun/data/lradd/data/attachments"
    attachment_values = {
        "grip_bipod": (.03, None, None), "grip_cqr_g2": (.03, None, None),
        "grip_minivert": (.03, None, None), "nsic_sight": (.03, .01, .06),
        "scope_re": (.03, .01, .06), "scope_holosun": (.05, .01, .04),
        "scope_strikefire2": (.05, .01, .04), "sight_holosun_reddot": (.05, .01, .04),
        "sight_romeo1": (.05, .01, .04),
    }
    for name, (damage, armor, head) in attachment_values.items():
        path = lr_attachments / f"{name}_data.json"
        data = load_jsonc(path)
        data.setdefault("damage", {})["percent"] = damage
        if armor is not None:
            data.setdefault("armor_ignore", {})["addend"] = armor
        if head is not None:
            data.setdefault("head_shot", {})["percent"] = head
        write_json(path, data)

    stock = TACZ / "gucci_vuitton_attachment/data/gucci_attachments/data/attachments/stock_precise_data.json"
    data = load_jsonc(stock)
    data.setdefault("damage", {})["percent"] = .05
    data.setdefault("armor_ignore", {})["percent"] = .10
    write_json(stock, data)


def balance_sbw() -> None:
    if not SBW_JAR.is_file():
        raise FileNotFoundError(SBW_JAR)
    with zipfile.ZipFile(SBW_JAR) as archive:
        for gun_id, (damage, armor_ignore) in SBW.items():
            resource = f"data/superbwarfare/sbw/guns/{gun_id}.json"
            data = json.loads(archive.read(resource))
            data["Damage"] = damage
            data["BypassesArmor"] = armor_ignore
            data["Headshot"] = SBW_HEAD.get(gun_id, 1.5 if damage <= 6 else 1.75)
            if gun_id == "ql_1031":
                modes = [entry for entry in data["AvailableFireModes"] if isinstance(entry, dict)]
                modes[0]["Override"].update({"Damage": 10.5, "BypassesArmor": .45, "Headshot": 1.75})
                modes[1]["Override"].update({"Damage": 28, "BypassesArmor": .85, "Headshot": 2.0})
            if gun_id == "trachelium":
                shotgun = next(entry for entry in data["AmmoType"] if isinstance(entry, dict))["Override"]
                shotgun.update({"Damage": 4.5, "BypassesArmor": .08, "Headshot": 1.25})
            write_json(SBW_OUT / f"{gun_id}.json", data)


def main() -> None:
    balance_tacz()
    balance_sbw()
    modified: list[Path] = []
    for directory, mapping in [
        (TACZ / "tacz_default_gun/data/tacz/data/guns", TACZ_DEFAULT),
        (TACZ / "lradd_default_gun/data/lradd/data/guns", LRADD),
        (TACZ / "lradd_default_gun/data/lrl/data/guns", LRL),
    ]:
        modified.extend(directory / f"{gun_id}_data.json" for gun_id in mapping)
    modified.extend((TACZ / "lradd_default_gun/data/lradd/data/attachments").glob("*_data.json"))
    modified.append(TACZ / "gucci_vuitton_attachment/data/gucci_attachments/data/attachments/stock_precise_data.json")
    manifest = {
        "version": 1,
        "scope": "ordinary firearm damage and penetration only",
        "excluded": ["tacz:m320", "tacz:rpg7", "lradd:m202", "lradd:tactical_axe"],
        "files": {
            str(path.relative_to(TACZ)).replace("\\", "/"): hashlib.sha256(path.read_bytes()).hexdigest()
            for path in sorted(set(modified)) if path.is_file()
        },
    }
    write_json(TACZ / ".blackchannel-balance.json", manifest)
    print(f"Balanced {len(TACZ_DEFAULT) + len(LRADD) + len(LRL)} TaCZ guns and {len(SBW)} Superb Warfare guns")


if __name__ == "__main__":
    main()
