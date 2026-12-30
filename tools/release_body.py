#!/usr/bin/env python3
"""The text of a GitHub release, from release/: release_body.py 0.3.0 [test]. Fails when notes.json has no such version."""
import json
import pathlib
import sys

R = pathlib.Path(__file__).resolve().parent.parent / 'release'
version = sys.argv[1]
notes = next((r for r in json.loads((R / 'notes.json').read_text())['releases'] if r['v'] == version), None)
if not notes or not notes['zh']: sys.exit(f'release/notes.json 里没有 {version} 的更新内容')
if 'test' in sys.argv[2:]: print((R / 'test-note.md').read_text().rstrip() + '\n')
print('## 更新内容\n' + '\n'.join('- ' + line for line in notes['zh']) + '\n')
print((R / 'install.md').read_text(), end='')
