#!/usr/bin/env python3
"""Compile, test and statically remap MentalityGM without Gradle IPC.

Requires Python 3.9+ and a JDK 17 (JAVA_HOME or PATH). Build-only game libraries
are downloaded from the original publishers and never bundled in the mod.
"""
import argparse
import concurrent.futures
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess as sp
import tempfile
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.8.4'


def digest(p):
    h = hashlib.sha256()
    with p.open('rb') as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b''):
            h.update(chunk)
    return h.hexdigest()


def executable(name):
    home = os.environ.get('JAVA_HOME')
    tool = shutil.which(name, path=str(Path(home) / 'bin') if home else None)
    if not tool:
        raise SystemExit('Install a JDK 17 and set JAVA_HOME (' + name + ' missing)')
    return tool


def checked_input(item, directory, offline):
    dst = directory / item['name']
    if dst.is_file() and dst.stat().st_size == item['bytes'] and digest(dst) == item['sha256']:
        return dst
    if offline:
        raise RuntimeError(f'Missing/invalid cached input: {dst.name}')
    tmp = None
    try:
        with tempfile.NamedTemporaryFile(dir=directory, delete=False) as out:
            tmp = Path(out.name)
            request = urllib.request.Request(item['url'], headers={'User-Agent': 'MentalityGM-build/' + VERSION})
            with urllib.request.urlopen(request, timeout=90) as src:
                count = 0
                for chunk in iter(lambda: src.read(1024 * 1024), b''):
                    count += len(chunk)
                    if count > item['bytes']:
                        raise ValueError(f'Unexpected file size: {dst.name}')
                    out.write(chunk)
        if count != item['bytes'] or digest(tmp) != item['sha256']:
            raise ValueError(f'Invalid checksum/size: {dst.name}')
        os.replace(tmp, dst)
        print('Verified', dst.name, flush=True)
    finally:
        if tmp is not None and tmp.exists():
            tmp.unlink()
    return dst


def compile_sources(javac, src, dest, cp):
    dest.mkdir()
    files = sorted(src.rglob('*.java'))
    sp.run([javac, '-proc:none', '--release', '17', '-encoding', 'UTF-8', '-cp',
            os.pathsep.join(map(str, cp)), '-d', str(dest), *map(str, files)], check=True)


def run():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--cache', type=Path, default=ROOT / '.tools' / 'portable')
    parser.add_argument('--offline', action='store_true', help='Require all pinned inputs in the cache')
    args = parser.parse_args()
    java, javac, jar = map(executable, ('java', 'javac', 'jar'))
    version = sp.check_output([javac, '-version'], text=True).strip()
    if not version.startswith('javac 17.'):
        raise SystemExit('This reproducible build uses a JDK 17; found ' + version)
    specs = json.loads((ROOT / 'tools' / 'build-inputs.json').read_text(encoding='utf-8'))
    inputs = args.cache.resolve() / 'input'
    inputs.mkdir(parents=True, exist_ok=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        jars = list(pool.map(lambda spec: checked_input(spec, inputs, args.offline), specs))
    role = {s['role']: p for s, p in zip(specs, jars) if s['role'] != 'library'}
    libs = [p for s, p in zip(specs, jars) if s['role'] in ('loader', 'library', 'intermediary')]
    print(f'{len(jars)} pinned inputs verified; compiling with {version}', flush=True)
    out = ROOT / 'build' / 'libs'
    out.mkdir(parents=True, exist_ok=True)
    # Fresh directory ensures interrupted or stale generated code never enters an artifact.
    with tempfile.TemporaryDirectory(dir=args.cache.resolve(), prefix='build-') as name:
        w = Path(name)
        def extract(archive, member, dest):
            with zipfile.ZipFile(archive) as z, z.open(member) as inp, dest.open('wb') as f:
                shutil.copyfileobj(inp, f)
        extract(role['intermediary'], 'mappings/mappings.tiny', w / 'official.tiny')
        extract(role['yarn'], 'mappings/mappings.tiny', w / 'yarn.tiny')
        extract(role['loader'], 'META-INF/jars/mixinextras-fabric-0.4.1.jar', w / 'mixinextras.jar')
        def remap(source, dest, mappings, frm, to, cp, *options):
            sp.run([java, '-Xmx1700m', '-XX:ActiveProcessorCount=4', '-jar', str(role['remapper']),
                    str(source), str(dest), str(mappings), frm, to, *map(str, cp), *options], check=True)
        remap(role['client'], w / 'inter.jar', w / 'official.tiny', 'official', 'intermediary', libs, '--ignoreConflicts')
        named = w / 'named.jar'
        remap(w / 'inter.jar', named, w / 'yarn.tiny', 'intermediary', 'named', libs, '--ignoreConflicts')
        classes = w / 'classes'
        compiled_cp = [named, *libs, w / 'mixinextras.jar']
        compile_sources(javac, ROOT / 'src/main/java', classes, compiled_cp)
        tests = w / 'tests'
        compile_sources(javac, ROOT / 'src/test/java', tests, [classes, role['junit'], *compiled_cp])
        # The shipped test classes exercise pure config and selection policy, not mock clients.
        sp.run([java, '-jar', str(role['junit']), 'execute', '--disable-ansi-colors', '--fail-if-no-tests',
                '--class-path', os.pathsep.join(map(str, [classes, tests, *compiled_cp])), '--select-package',
                'com.mentality.glowingmobs'], check=True)
        shutil.copytree(ROOT / 'src/main/resources', classes, dirs_exist_ok=True)
        shutil.copyfile(ROOT / 'LICENSE', classes / 'LICENSE')
        meta = classes / 'fabric.mod.json'
        metadata = json.loads(meta.read_text(encoding='utf-8'))
        metadata['version'] = VERSION
        nested = 'META-INF/jars/' + role['resources'].name
        metadata['jars'] = [{'file': nested}]
        meta.write_text(json.dumps(metadata, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
        (classes / nested).parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(role['resources'], classes / nested)
        sp.run([jar, '--create', '--file', str(w / 'dev.jar'), '--date=2026-01-01T00:00:00Z', '-C', str(classes), '.'], check=True)
        remap(w / 'dev.jar', w / 'release.jar', w / 'yarn.tiny', 'named', 'intermediary', [named, *libs], '--mixin')
        artifact = out / ('MentalityGM-' + VERSION + '.jar')
        # Atomically publish only our classes, our resources and the generated manifest.
        with tempfile.NamedTemporaryFile(dir=out, delete=False) as tmp:
            temp_jar = Path(tmp.name)
        try:
            with zipfile.ZipFile(w / 'release.jar') as src, zipfile.ZipFile(temp_jar, 'w') as dst:
                for n in sorted(src.namelist()):
                    if n.endswith('/'):
                        continue
                    if n.endswith('.class') and not n.startswith('com/mentality/glowingmobs/'):
                        raise ValueError('Refusing to package foreign class ' + n)
                    info = zipfile.ZipInfo(n, (2026, 1, 1, 0, 0, 0))
                    info.compress_type = zipfile.ZIP_DEFLATED
                    info.external_attr = 0o100644 << 16
                    dst.writestr(info, src.read(n), compresslevel=9)
            os.replace(temp_jar, artifact)
        finally:
            if temp_jar.exists():
                temp_jar.unlink()
        print(f'{digest(artifact)}  {artifact}', flush=True)


if __name__ == '__main__':
    run()
