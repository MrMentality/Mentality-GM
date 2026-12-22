#!/usr/bin/env python3
"""Check version sources, then optionally stage only the verified Fabric binary and SHA-256."""
import argparse
import ast
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import zipfile

ROOT = Path(__file__).resolve().parents[1]
SEMVER = re.compile(r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)")

def check(value, msg):
    if not value:
        raise SystemExit(msg)

def check_sources(tag):
    gradle = re.findall(r"^version\s*=\s*'([^']+)'\s*$",
                        (ROOT / "build.gradle").read_text(encoding="utf-8"), re.MULTILINE)
    assigns = [x.value.value for x in ast.parse((ROOT / "tools/build_portable.py").read_text(encoding="utf-8")).body
               if isinstance(x, ast.Assign) and isinstance(x.value, ast.Constant)
               and any(isinstance(t, ast.Name) and t.id == "VERSION" for t in x.targets)]
    check(len(gradle) == len(assigns) == 1 and gradle == assigns, "Gradle and portable builder versions must agree")
    version = gradle[0]
    check(SEMVER.fullmatch(version), "Expected a stable version MAJOR.MINOR.PATCH")
    if tag is not None:
        check(tag == "v" + version, "Tag must match source version v" + version)
    src = json.loads((ROOT / "src/main/resources/fabric.mod.json").read_text(encoding="utf-8"))
    validate_meta(src, "${version}")
    return version

def validate_meta(meta, version):
    check(meta.get("id") == "mentalitygm" and meta.get("name") == "MentalityGM" and
          meta.get("entrypoints", {}).get("client") == ["com.mentality.glowingmobs.MentalityGM"] and
          meta.get("icon") == "assets/mentalitygm/icon.png" and
          meta.get("breaks") and all(rule == "*" for rule in meta["breaks"].values()) and
          meta.get("mixins") == [{"config": "mentalitygm.client.mixins.json", "environment": "client"}] and
          meta.get("version") == version and meta.get("license") == "GPL-3.0-only" and
          meta.get("environment") == "client" and meta.get("depends", {}).get("minecraft") == "1.20.1",
          "Unexpected Minecraft, identity, version, side or license metadata")

def stage(version, directory):
    name = "MentalityGM-" + version + ".jar"
    source = ROOT / "build/libs" / name
    check(source.is_file(), f"Missing production binary {source}")
    inputs = json.loads((ROOT / "tools/build-inputs.json").read_text(encoding="utf-8"))
    nested, = [i for i in inputs if i["role"] == "resources"]
    nested_path = "META-INF/jars/" + nested["name"]
    with zipfile.ZipFile(source) as jar:
        check(jar.testzip() is None, "Damaged production JAR")
        names = jar.namelist()
        check(len(names) == len(set(names)) and "com/mentality/glowingmobs/MentalityGM.class" in names
              and not any(x.endswith(".java") for x in names), "Not the compiled binary")
        meta = json.loads(jar.read("fabric.mod.json"))
        validate_meta(meta, version)
        mixin = json.loads(jar.read(meta["mixins"][0]["config"]))
        check(mixin.get("package") == "com.mentality.glowingmobs.mixin" and mixin.get("client") and
              all("com/mentality/glowingmobs/mixin/" + x + ".class" in names for x in mixin["client"]),
              "Missing packaged client mixins")
        languages = [json.loads(jar.read("assets/mentalitygm/lang/" + lang + ".json")) for lang in ("en_us", "ru_ru")]
        check(meta["icon"] in names and set(languages[0]) == set(languages[1]) and languages[0] and
              all(key.startswith(("mentalitygm.", "key.mentalitygm.")) or
                  key in {"category.mentalitygm", "key.categories.mentalitygm"} for key in languages[0]),
              "Missing or inconsistent client resources")
        # No retired mod IDs in any published entry path, including stray old classes/resources.
        check(not any(retired.casefold() in entry.casefold() for retired in meta.get("breaks", {})
                      for entry in names), "A retired mod ID survived in a JAR entry name")
        check(jar.read("LICENSE") == (ROOT / "LICENSE").read_bytes(), "Missing or differing package license")
        check(meta.get("jars") == [{"file": nested_path}]
              and [x for x in names if x.endswith(".jar")] == [nested_path]
              and hashlib.sha256(jar.read(nested_path)).hexdigest() == nested["sha256"],
              "Unexpected nested artifact")
    directory.mkdir(parents=True, exist_ok=True)
    check(not any(directory.iterdir()), "Staging directory must be empty")
    out = directory / name
    shutil.copyfile(source, out)
    digest = hashlib.sha256(out.read_bytes()).hexdigest()
    (directory / "SHA256SUMS").write_text(f"{digest}  {name}\n", encoding="ascii")
    print(f"{digest}  {name}")

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--tag", help="Checked automatically on Actions tag pushes")
    p.add_argument("--stage", type=Path, help="Verify compiled JAR and write it and SHA256SUMS here")
    args = p.parse_args()
    tag = args.tag
    if tag is None and os.environ.get("GITHUB_REF_TYPE") == "tag":
        tag = os.environ.get("GITHUB_REF_NAME", "")
    v = check_sources(tag)
    print("Verified source version:", v)
    if args.stage:
        stage(v, args.stage)
