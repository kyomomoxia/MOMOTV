#!/usr/bin/env python3
"""Puts a film into MOMOTV's online wallpaper library (wallpapers/), or checks the library.

  tools/wallpaper.py add film.mp4 --id aurora-lake --category scenery --zh 极光雪山 --en "Aurora Lake" \\
      --source "MOMOTV 原创" --license "MIT" [--credit "© ..."] [--start 3 --seconds 12] [--loop-fade 1.5] [--at 0.4]
  tools/wallpaper.py check

It is made to play on old TVs too: 1080p H.264 High 4.1, 30 frames a second, no sound, index at the front.
Needs ffmpeg. Read wallpapers/README.md first for what may go in.
"""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import sys

DIR = pathlib.Path(__file__).resolve().parent.parent / 'wallpapers'
INDEX = DIR / 'index.json'
MAX = 40 * 1024 * 1024


def probe(path):
    out = subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'stream=codec_type,codec_name,profile,width,height,pix_fmt,r_frame_rate:format=duration', '-of', 'json', str(path)],
                         capture_output=True, check=True, text=True).stdout
    return json.loads(out)


def digest(path): return hashlib.sha256(path.read_bytes()).hexdigest()


def add(a):
    index = json.loads(INDEX.read_text())
    if a.category not in [c['key'] for c in index['categories']]: sys.exit(f'no category {a.category}')
    if not re.fullmatch(r'[a-z0-9][a-z0-9-]{0,40}', a.id): sys.exit('bad id')
    film, poster = DIR / f'{a.id}.mp4', DIR / f'{a.id}.jpg'
    seconds = a.seconds or float(probe(a.file)['format']['duration']) - a.start
    fit = 'scale=1920:1080:force_original_aspect_ratio=increase:flags=lanczos,crop=1920:1080,fps=30,format=yuv420p'
    if a.loop_fade:
        # The end fades into the frames before the start: a loop out of a shot that is not one.
        f = a.loop_fade
        graph = f'[0:v]{fit},split[x][y];[x]trim={f}:{seconds},setpts=PTS-STARTPTS[a];[y]trim=0:{f},setpts=PTS-STARTPTS[b];[a][b]xfade=transition=fade:duration={f}:offset={seconds - 2 * f},format=yuv420p[v]'
    else: graph = f'[0:v]{fit}[v]'
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-ss', str(a.start), '-t', str(seconds), '-i', a.file, '-filter_complex', graph, '-map', '[v]', '-an',
                    '-c:v', 'libx264', '-preset', 'slow', '-profile:v', 'high', '-level', '4.1', '-crf', str(a.crf), '-maxrate', '10M', '-bufsize', '14M', '-g', '60',
                    '-map_metadata', '-1', '-movflags', '+faststart', str(film)], check=True)
    at = float(probe(film)['format']['duration']) * a.at
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-ss', str(at), '-i', str(film), '-frames:v', '1', '-vf', 'scale=640:-2:flags=lanczos', '-q:v', '4', str(poster)], check=True)
    item = dict(id=a.id, category=a.category, zh=a.zh, en=a.en, film=film.name, poster=poster.name, bytes=film.stat().st_size, sha256=digest(film), posterSha256=digest(poster), source=a.source, license=a.license)
    if a.credit: item['credit'] = a.credit
    old = [i for i, x in enumerate(index['items']) if x['id'] == a.id]
    if old: index['items'][old[0]] = item
    else: index['items'].append(item)
    index['rev'] = index.get('rev', 0) + 1
    INDEX.write_text(json.dumps(index, ensure_ascii=False, indent=2) + '\n')
    print(f"{a.id}: {item['bytes'] / 1e6:.1f} MB")


def check(_=None):
    index = json.loads(INDEX.read_text()); keys = [c['key'] for c in index['categories']]; wrong = []; named = {'index.json', 'README.md'}
    assert len(set(keys)) == len(keys), 'a category twice'
    ids = [i['id'] for i in index['items']]
    if len(set(ids)) != len(ids): wrong.append('an id twice')
    for i in index['items']:
        film, poster = DIR / i['film'], DIR / i['poster']; named |= {i['film'], i['poster']}
        for k in ('zh', 'en', 'source', 'license'):
            if not i.get(k): wrong.append(f"{i['id']}: no {k}")
        if i['category'] not in keys: wrong.append(f"{i['id']}: no category {i['category']}")
        if not film.is_file() or not poster.is_file(): wrong.append(f"{i['id']}: file missing"); continue
        if film.stat().st_size != i['bytes'] or digest(film) != i['sha256']: wrong.append(f"{i['id']}: not the film listed")
        if digest(poster) != i['posterSha256']: wrong.append(f"{i['id']}: not the picture listed")
        if i['bytes'] > MAX: wrong.append(f"{i['id']}: over {MAX >> 20} MB")
    wrong += [f'{f.name}: not in the list' for f in DIR.iterdir() if f.name not in named]
    if wrong: sys.exit('\n'.join(wrong))
    print(f"{len(ids)} wallpapers, {sum(i['bytes'] for i in index['items']) / 1e6:.1f} MB: ok")


p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); s = p.add_subparsers(dest='do', required=True)
q = s.add_parser('add'); q.add_argument('file')
for n in ('id', 'category', 'zh', 'en', 'source', 'license'): q.add_argument('--' + n, required=True)
q.add_argument('--credit'); q.add_argument('--start', type=float, default=0); q.add_argument('--seconds', type=float); q.add_argument('--loop-fade', type=float, default=0); q.add_argument('--at', type=float, default=.35); q.add_argument('--crf', type=int, default=21)
q.set_defaults(run=add); s.add_parser('check').set_defaults(run=check)
if __name__ == '__main__':
    a = p.parse_args(); a.run(a)
