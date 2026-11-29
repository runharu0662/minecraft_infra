#!/usr/bin/env python3
"""Package an allowlist of versioned configuration; never include live data/secrets."""
import argparse
import hashlib
import importlib.util
import io
import json
import re
import subprocess
import tarfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location('repository_validation', ROOT/'scripts/validate-repository.py')
checks = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checks)

def selected(path):
    return path.as_posix() in {'.env.example', '.gitignore', '.gitattributes', 'compose.yaml', 'compose.prod.yaml', 'compose.monitor.yaml', 'README.md', 'PUBLISHING.md'} or path.parts[0] in {'scripts', 'modpack', 'docs'}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--revision', required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--rankings-jar', type=Path)
    args = parser.parse_args()
    if not re.fullmatch('[0-9a-f]{40}', args.revision):
        parser.error('revision must be the full Git commit SHA')
    actual = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    if actual != args.revision or subprocess.run(['git', 'diff', '--quiet', 'HEAD', '--'], cwd=ROOT).returncode:
        parser.error('revision must match a clean checked-out commit')
    checks.validate()
    contents = {}
    for relative in checks.tracked_files():
        if selected(relative):
            contents[relative.as_posix()] = (ROOT/relative).read_bytes()
    if args.rankings_jar:
        if args.rankings_jar.is_symlink() or args.rankings_jar.name != 'server-rankings-1.2.0.jar':
            parser.error('unexpected rankings JAR')
        contents['artifacts/server-rankings-1.2.0.jar'] = args.rankings_jar.read_bytes()
    manifest = {'revision': args.revision, 'activation': 'manual-only', 'files': {name: hashlib.sha256(data).hexdigest() for name,data in sorted(contents.items())}}
    contents['RELEASE-MANIFEST.json'] = (json.dumps(manifest,indent=2)+'\n').encode()
    args.output.parent.mkdir(parents=True,exist_ok=True)
    with tarfile.open(args.output,'w:gz') as archive:
        for name,data in sorted(contents.items()):
            info=tarfile.TarInfo(name)
            info.size=len(data)
            info.mode=0o755 if name.endswith('.sh') else 0o644
            archive.addfile(info,io.BytesIO(data))
    print(f'Created {args.output} with {len(contents)} files; activation and restart are not performed.')

if __name__ == '__main__':
    main()
