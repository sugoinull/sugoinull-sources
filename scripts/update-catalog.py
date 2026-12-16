#!/usr/bin/env python3
"""
Atualiza o catálogo SugoiNull (apk/, icon/, index.json, index.min.json) a partir dos APKs assinados
gerados pelo GitHub Actions, preservando extensões legadas/existentes e removendo duplicatas.
"""

import argparse
import glob
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

SOURCE_METADATA = {
    "eu.kanade.tachiyomi.animeextension.pt.animefire": {
        "lang": "pt",
        "source_lang": "pt-BR",
        "source_name": "Anime Fire - SugoiNull",
        "baseUrl": "https://animefire.one",
        "nsfw": 0,
        "id": "6314087804593276797",
    },
    "eu.kanade.tachiyomi.animeextension.pt.aniturept": {
        "lang": "pt",
        "source_lang": "pt-BR",
        "source_name": "Aniture PT - SugoiNull",
        "baseUrl": "https://aniture-pt.com.br",
        "nsfw": 0,
        "id": "5879242703249490738",
    },
    "eu.kanade.tachiyomi.animeextension.pt.animesdrive": {
        "lang": "pt",
        "source_lang": "pt-BR",
        "source_name": "AnimesDrive - SugoiNull",
        "baseUrl": "https://animesdrive.cloud",
        "nsfw": 0,
        "id": "6980185956448669439",
    },
    "eu.kanade.tachiyomi.animeextension.pt.otakulogia": {
        "lang": "pt",
        "source_lang": "pt-BR",
        "source_name": "Otakulogia - SugoiNull",
        "baseUrl": "https://otakulogia.com",
        "nsfw": 0,
        "id": "7849204857201948572",
    },
    "eu.kanade.tachiyomi.animeextension.all.hstream": {
        "lang": "all",
        "source_lang": "all",
        "source_name": "HStream - SugoiNull",
        "baseUrl": "https://hstream.moe",
        "nsfw": 1,
        "id": "8910482019482019482",
    },
    "eu.kanade.tachiyomi.extension.en.fanfox": {
        "lang": "en",
        "source_lang": "en",
        "source_name": "FanFox - SugoiNull",
        "baseUrl": "https://fanfox.net",
        "nsfw": 0,
    },
    "eu.kanade.tachiyomi.extension.en.manganato": {
        "lang": "en",
        "source_lang": "en",
        "source_name": "MangaNato - SugoiNull",
        "baseUrl": "https://www.manganato.gg",
        "nsfw": 0,
    },
    "eu.kanade.tachiyomi.extension.en.mangatown": {
        "lang": "en",
        "source_lang": "en",
        "source_name": "MangaTown - SugoiNull",
        "baseUrl": "https://www.mangatown.com",
        "nsfw": 0,
    },
}


def compute_source_id(name: str, lang: str, version_id: int = 1) -> str:
    key = f"{name.lower()}/{lang}/{version_id}".encode("utf-8")
    digest = hashlib.md5(key).digest()
    val = int.from_bytes(digest[:8], "big") & 0x7FFFFFFFFFFFFFFF
    return str(val)


def find_aapt2() -> str:
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or ""
    if android_home:
        candidates = sorted(glob.glob(f"{android_home}/build-tools/*/aapt2"), reverse=True)
        if candidates:
            return candidates[0]
    found = shutil.which("aapt2")
    if found:
        return found
    raise RuntimeError("aapt2 not found in ANDROID_HOME or PATH")


def read_apk_badging(aapt2: str, apk_path: Path) -> dict:
    out = subprocess.check_output([aapt2, "dump", "badging", str(apk_path)], text=True, errors="replace")
    pkg_m = re.search(r"package:\s+name='([^']+)'\s+versionCode='(\d+)'\s+versionName='([^']+)'", out)
    if not pkg_m:
        raise RuntimeError(f"Could not parse package info from {apk_path}")
    lbl_m = re.search(r"application-label:'([^']+)'", out)
    pkg, code, version = pkg_m.group(1), int(pkg_m.group(2)), pkg_m.group(3)
    label = lbl_m.group(1) if lbl_m else pkg
    return {"pkg": pkg, "code": code, "version": version, "label": label}


def canonical_apk_name(pkg: str, version: str) -> str:
    if ".animeextension." in pkg:
        suffix = pkg.split(".animeextension.", 1)[1]
        return f"aniyomi-{suffix}-v{version}.apk"
    if ".extension." in pkg:
        suffix = pkg.split(".extension.", 1)[1]
        return f"tachiyomi-{suffix}-v{version}.apk"
    return f"{pkg}-v{version}.apk"


def apk_prefix(pkg: str) -> str:
    if ".animeextension." in pkg:
        return f"aniyomi-{pkg.split('.animeextension.', 1)[1]}-v"
    if ".extension." in pkg:
        return f"tachiyomi-{pkg.split('.extension.', 1)[1]}-v"
    return f"{pkg}-v"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo-dir", required=True, help="Target static repo directory")
    parser.add_argument("--apks-dir", required=True, help="Directory containing newly built signed APKs")
    args = parser.parse_args()

    repo_dir = Path(args.repo_dir)
    apks_dir = Path(args.apks_dir)
    apk_out_dir = repo_dir / "apk"
    icon_dir = repo_dir / "icon"
    index_path = repo_dir / "index.json"
    index_min_path = repo_dir / "index.min.json"

    apk_out_dir.mkdir(parents=True, exist_ok=True)
    icon_dir.mkdir(parents=True, exist_ok=True)

    existing_entries = []
    if index_path.exists():
        existing_entries = json.loads(index_path.read_text(encoding="utf-8"))

    # Deduplicate existing entries by pkg (preserving first occurrence order)
    by_pkg = {}
    order = []
    for entry in existing_entries:
        pkg = entry.get("pkg")
        if pkg and pkg not in by_pkg:
            by_pkg[pkg] = entry
            order.append(pkg)

    aapt2 = find_aapt2()
    apk_files = sorted(apks_dir.rglob("*.apk"))
    if not apk_files:
        print(f"WARNING: No APKs found in {apks_dir}")

    for apk_file in apk_files:
        info = read_apk_badging(aapt2, apk_file)
        pkg = info["pkg"]
        code = info["code"]
        version = info["version"]
        label = info["label"]

        target_name = canonical_apk_name(pkg, version)
        prefix = apk_prefix(pkg)

        # Remove older versions of the same package
        for old_apk in apk_out_dir.glob(f"{prefix}*.apk"):
            if old_apk.name != target_name:
                old_apk.unlink()

        shutil.copy2(apk_file, apk_out_dir / target_name)

        # Ensure icon PNG exists
        icon_file = icon_dir / f"{pkg}.png"
        default_icon = icon_dir / "default.png"
        if not icon_file.exists() and default_icon.exists():
            shutil.copy2(default_icon, icon_file)

        meta = SOURCE_METADATA.get(pkg, {})
        lang = meta.get("lang") or pkg.split(".")[-2]
        src_lang = meta.get("source_lang") or lang
        src_name = meta.get("source_name") or label.split(": ", 1)[-1]
        base_url = meta.get("baseUrl") or ""
        nsfw = meta.get("nsfw", 0)
        src_id = meta.get("id") or compute_source_id(src_name, src_lang, 1)

        if pkg in by_pkg:
            entry = by_pkg[pkg]
            entry["name"] = label
            entry["apk"] = target_name
            entry["lang"] = lang
            entry["code"] = code
            entry["version"] = version
            entry["nsfw"] = nsfw
            if base_url and entry.get("sources"):
                entry["sources"][0]["baseUrl"] = base_url
                entry["sources"][0]["name"] = src_name
                entry["sources"][0]["lang"] = src_lang
                entry["sources"][0]["id"] = src_id
        else:
            entry = {
                "name": label,
                "pkg": pkg,
                "apk": target_name,
                "lang": lang,
                "code": code,
                "version": version,
                "nsfw": nsfw,
                "hasReadme": 0,
                "hasChangelog": 0,
                "sources": [
                    {
                        "name": src_name,
                        "lang": src_lang,
                        "id": src_id,
                        "baseUrl": base_url,
                        "versionId": 1,
                    }
                ],
            }
            by_pkg[pkg] = entry
            order.append(pkg)

        print(f"UPDATED: {pkg} -> {target_name} (v{version}, code={code})")

    final_entries = [by_pkg[p] for p in order]

    # Validate every entry points to an existing APK and icon
    for entry in final_entries:
        apk_path = apk_out_dir / entry["apk"]
        if not apk_path.exists():
            raise RuntimeError(f"Missing APK referenced by index.json: {apk_path}")
        icon_path = icon_dir / f"{entry['pkg']}.png"
        if not icon_path.exists() and (icon_dir / "default.png").exists():
            shutil.copy2(icon_dir / "default.png", icon_path)

    index_path.write_text(json.dumps(final_entries, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    index_min_path.write_text(json.dumps(final_entries, separators=(",", ":"), ensure_ascii=False), encoding="utf-8")
    print(f"SUCCESS: {len(final_entries)} extensions indexed in {index_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
