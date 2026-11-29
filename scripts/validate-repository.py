#!/usr/bin/env python3
"""Validate publishable files without loading operational .env or starting Docker."""
import hashlib
import ipaddress
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

def tracked_files():
    result = subprocess.check_output(['git', 'ls-files', '-z'], cwd=ROOT)
    return [Path(p.decode()) for p in result.split(b'\0') if p]

def validate_path(path):
    name = path.as_posix()
    if any(p in {'data', 'test-data', 'backups', 'secrets', 'staging', '.ssh', '.tailscale', 'integration-private', '.gradle', 'build', 'run'} for p in path.parts):
        raise ValueError(f'Operational/generated file tracked: {name}')
    if path.name.startswith('.env') and name != '.env.example':
        raise ValueError(f'Private environment tracked: {name}')
    if path.suffix.lower() in {'.dat', '.mca', '.pem', '.key', '.log', '.zip'} or path.name == 'crash-latest.txt':
        raise ValueError(f'Private/runtime artifact tracked: {name}')
    if path.suffix == '.jar' and name != 'server-mods/server-rankings/gradle/wrapper/gradle-wrapper.jar':
        raise ValueError(f'Unreviewed binary tracked: {name}')
    full = ROOT / path
    if full.is_symlink():
        raise ValueError(f'Symlink not allowed in release: {name}')
    if full.suffix == '.json':
        json.loads(full.read_text(encoding='utf-8'))
    if full.suffix != '.jar':
        text = full.read_text(encoding='utf-8')
        patterns = [r'-----BEGIN (?:OPENSSH |RSA |EC )?PRIVATE KEY-----', r'\bgh[pousr]_[A-Za-z0-9]{20,}', r'\bgithub_pat_[A-Za-z0-9_]{20,}', r'\btskey-(?:auth|api|client)-[A-Za-z0-9-]{15,}']
        if any(re.search(pattern, text) for pattern in patterns):
            raise ValueError(f'Credential-like value found: {name}')

def validate():
    files = tracked_files()
    for path in files:
        validate_path(path)
    for path in ROOT.glob('scripts/*.sh'):
        shell = 'bash' if 'bash' in path.read_text().splitlines()[0] else 'sh'
        subprocess.run([shell, '-n', str(path)], check=True)
    exclusions = json.loads((ROOT/'modpack/exclude-include.json').read_text())
    assert '485779' in exclusions['globalExcludes'], 'The Hordes exclusion missing'
    monitor = (ROOT/'compose.monitor.yaml').read_text()
    assert '${TAILSCALE_IP:?' in monitor and '0.0.0.0:25575' not in monitor
    properties = json.loads((ROOT/'modpack/server/runtime-settings.json').read_text())['server_properties']
    assert properties['level-name'] == 'imported-world'
    assert properties['online-mode'] == 'true' and properties['white-list'] == 'true'
    inventory = json.loads((ROOT/'modpack/server/runtime-mod-inventory.json').read_text())
    assert not any('the-hordes' in item['name'].lower() for item in inventory)
    print(f'Validated {len(files)} versioned files; no runtime data or server start performed.')

if __name__ == '__main__':
    validate()
