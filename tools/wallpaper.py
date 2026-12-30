#!/usr/bin/env python3
"""Puts a film into MOMOTV's online wallpaper library (wallpapers/), or checks the library.

  tools/wallpaper.py add film.mp4 --id aurora-lake --category scenery --zh 极光雪山 --en "Aurora Lake" \\
      --source "MOMOTV 原创" --license "MIT" [--credit "© ..."] [--start 3 --seconds 12] [--loop-fade 1.5 | --there-and-back] [--crop-x 0.5] [--at 0.4]
  tools/wallpaper.py check

It is made to play on old TVs too: 1080p H.264 High 4.1, 30 frames a second, no sound, index at the front.
A 4K original gets a 4K file beside it, for the TVs that play it.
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
ONE = 20 * 1000 * 1000  # jsDelivr serves no larger file,
ALL = 46 * 1000 * 1000  # and nothing of a branch over 50 MB.


def probe(path):
    out = subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'stream=codec_type,codec_name,profile,width,height,pix_fmt,r_frame_rate:format=duration', '-of', 'json', str(path)],
                         capture_output=True, check=True, text=True).stdout
    return json.loads(out)


def fps(path):
    # A film at 24 stays at 24: made into 30, every fourth picture stood still.
    n, d = next(s for s in probe(path)['streams'] if s['codec_type'] == 'video')['r_frame_rate'].split('/')
    return f'{n}/{d}' if int(n) / int(d) <= 30.5 else '30'


def digest(path): return hashlib.sha256(path.read_bytes()).hexdigest()


AVC = ['-c:v', 'libx264', '-preset', 'slow', '-profile:v', 'high', '-level', '4.1']
# What the app asks a TV about before it takes a 4K film (AerialFormats) is HEVC.
HEVC = ['-c:v', 'libx265', '-preset', 'medium', '-profile:v', 'main', '-tag:v', 'hvc1', '-x265-params', 'log-level=error:level-idc=5.1']


def encode(a, film, seconds, w, h, codec, rate, crf):
    fit = f'scale={w}:{h}:force_original_aspect_ratio=increase:flags=lanczos,crop={w}:{h}:(iw-ow)*{a.crop_x},fps={fps(a.file)},format=yuv420p'
    if a.loop_fade:
        # The end fades into the frames before the start: a loop out of a shot that is not one.
        f = a.loop_fade
        graph = f'[0:v]{fit},split[x][y];[x]trim={f}:{seconds},setpts=PTS-STARTPTS[a];[y]trim=0:{f},setpts=PTS-STARTPTS[b];[a][b]xfade=transition=fade:duration={f}:offset={seconds - 2 * f},format=yuv420p[v]'
    elif a.there_and_back: graph = f'[0:v]{fit},split[x][y];[y]reverse,trim=start_frame=1,setpts=PTS-STARTPTS[r];[x][r]concat[v]'
    else: graph = f'[0:v]{fit}[v]'
    # As much as fits in a file jsDelivr serves.
    rate = min(rate, round(ONE * 8 / 1e6 * .93 / (seconds * 2 if a.there_and_back else seconds - a.loop_fade), 1))
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-ss', str(a.start), '-t', str(seconds), '-i', a.file, '-filter_complex', graph, '-map', '[v]', '-an',
                    *codec, '-crf', str(crf), '-maxrate', f'{rate}M', '-bufsize', f'{rate * 1.2:.1f}M', '-g', '60',
                    '-map_metadata', '-1', '-movflags', '+faststart', str(film)], check=True)
    if film.stat().st_size > ONE: sys.exit(f'{film.name}: {film.stat().st_size / 1e6:.1f} MB, over what jsDelivr serves; shorter, or a higher --crf')


def add(a):
    index = json.loads(INDEX.read_text())
    if a.category not in [c['key'] for c in index['categories']]: sys.exit(f'no category {a.category}')
    if not re.fullmatch(r'[a-z0-9][a-z0-9-]{0,40}', a.id): sys.exit('bad id')
    film, poster = DIR / f'{a.id}.mp4', DIR / f'{a.id}.jpg'
    seconds = a.seconds or float(probe(a.file)['format']['duration']) - a.start
    encode(a, film, seconds, 1920, 1080, AVC, 10, a.crf)
    at = float(probe(film)['format']['duration']) * a.at
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-ss', str(at), '-i', str(film), '-frames:v', '1', '-vf', 'scale=640:-2:flags=lanczos', '-q:v', '4', str(poster)], check=True)
    item = dict(id=a.id, category=a.category, zh=a.zh, en=a.en, film=film.name, poster=poster.name, bytes=film.stat().st_size, sha256=digest(film), posterSha256=digest(poster), source=a.source, license=a.license)
    if a.credit: item['credit'] = a.credit
    if a.ref: item['ref'] = a.ref
    video = next(s for s in probe(a.file)['streams'] if s['codec_type'] == 'video')
    if video['width'] >= 3000:
        big = DIR / f'{a.id}-4k.mp4'; encode(a, big, seconds, 3840, 2160, HEVC, 24, a.crf + 2)
        item['uhd'] = dict(film=big.name, bytes=big.stat().st_size, sha256=digest(big))
    old = [i for i, x in enumerate(index['items']) if x['id'] == a.id]
    if old: index['items'][old[0]] = item
    else: index['items'].append(item)
    index['rev'] = index.get('rev', 0) + 1
    INDEX.write_text(json.dumps(index, ensure_ascii=False, indent=2) + '\n')
    print(f"{a.id}: {item['bytes'] / 1e6:.1f} MB" + (f", 4K {item['uhd']['bytes'] / 1e6:.1f} MB" if 'uhd' in item else '') + (f'; push its files to the branch {a.ref}' if a.ref else ''))


def check(_=None):
    index = json.loads(INDEX.read_text()); keys = [c['key'] for c in index['categories']]; wrong = []; named = {'index.json', 'README.md', 'PROMPTS.md'}
    assert len(set(keys)) == len(keys), 'a category twice'
    ids = [i['id'] for i in index['items']]
    if len(set(ids)) != len(ids): wrong.append('an id twice')
    for i in index['items']:
        film, poster = DIR / i['film'], DIR / i['poster']; named |= {i['film'], i['poster']}
        if i.get('ref') and not film.is_file(): continue  # on a branch of its own
        if 'uhd' in i: named.add(i['uhd']['film'])
        for k in ('zh', 'en', 'source', 'license'):
            if not i.get(k): wrong.append(f"{i['id']}: no {k}")
        if i['category'] not in keys: wrong.append(f"{i['id']}: no category {i['category']}")
        if not film.is_file() or not poster.is_file(): wrong.append(f"{i['id']}: file missing"); continue
        if film.stat().st_size != i['bytes'] or digest(film) != i['sha256']: wrong.append(f"{i['id']}: not the film listed")
        if digest(poster) != i['posterSha256']: wrong.append(f"{i['id']}: not the picture listed")
        if i['bytes'] > ONE: wrong.append(f"{i['id']}: over {ONE // 1000000} MB")
    wrong += [f'{f.name}: not in the list' for f in DIR.iterdir() if f.name not in named]
    total = sum(f.stat().st_size for f in DIR.iterdir())
    if total > ALL: wrong.append(f'{total / 1e6:.0f} MB here: put new ones on a branch (--ref wall-N)')
    if wrong: sys.exit('\n'.join(wrong))
    print(f"{len(ids)} wallpapers, {sum(i['bytes'] for i in index['items']) / 1e6:.1f} MB: ok")


p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); s = p.add_subparsers(dest='do', required=True)
q = s.add_parser('add'); q.add_argument('file')
for n in ('id', 'category', 'zh', 'en', 'source', 'license'): q.add_argument('--' + n, required=True)
q.add_argument('--credit'); q.add_argument('--ref'); q.add_argument('--there-and-back', action='store_true'); q.add_argument('--crop-x', type=float, default=.5); q.add_argument('--start', type=float, default=0); q.add_argument('--seconds', type=float); q.add_argument('--loop-fade', type=float, default=0); q.add_argument('--at', type=float, default=.35); q.add_argument('--crf', type=int, default=21)
q.set_defaults(run=add); s.add_parser('check').set_defaults(run=check)
if __name__ == '__main__':
    a = p.parse_args(); a.run(a)
