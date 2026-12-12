import re
import statistics
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

app = 'com.aistudio.nexoraspace.kxrmzp'
activity = f'{app}/com.example.MainActivity'

def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, timeout=45)

def tree():
    adb('shell', 'uiautomator', 'dump', '/sdcard/nexora-screen.xml')
    return list(ET.fromstring(adb('shell', 'cat', '/sdcard/nexora-screen.xml')).iter('node'))

def tap(node):
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', node.attrib['bounds']))
    adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))

def find(label, scroll=False):
    for _ in range(6):
        matching = [n for n in tree() if n.get('text') == label]
        if matching:
            return matching[0]
        if scroll:
            adb('shell', 'input', 'swipe', '540', '1910', '540', '920', '410')
    raise AssertionError(f'{label!r} ausente')

def open_app():
    adb('shell', 'am', 'force-stop', app)
    out = adb('shell', 'am', 'start', '-W', '-n', activity)
    assert 'Status: ok' in out, out
    return int(re.search(r'TotalTime: (\d+)', out)[1])

def picker():
    tap(find('Adicionar', scroll=True))
    find('Adicionar ao Nexora')

def seed():
    open_app()
    find('Painel de jogo')
    picker()
    rows = [n for n in tree() if re.fullmatch(r'(?:[A-Za-z]\w*\.){2,}[A-Za-z]\w*', n.get('text',''))]
    assert rows, 'Seletor não mostrou apps instalados'
    for row in rows[:4]:
        tap(find(row.get('text')))
    adb('shell', 'input', 'keyevent', '4')
    find('JOGADO POR ÚLTIMO', scroll=True)

def measure(label):
    print(f'Home e biblioteca ({label})', flush=True)
    find('Painel de jogo')
    find('JOGADO POR ÚLTIMO', scroll=True)
    picker()
    adb('shell', 'input', 'keyevent', '4')
    samples = [open_app() for _ in range(5)]
    adb('shell', 'dumpsys', 'gfxinfo', app, 'reset')
    for i in range(8):
        start, end = ('1970', '700') if i % 2 == 0 else ('700', '1970')
        adb('shell', 'input', 'swipe', '530', start, '530', end, '380')
    time.sleep(1)
    metrics = adb('shell', 'dumpsys', 'gfxinfo', app)
    details = [line.strip() for line in metrics.splitlines() if line.strip().startswith(('Total frames rendered:', 'Janky frames:', '50th percentile:', '90th percentile:', '95th percentile:', '99th percentile:'))]
    assert details, 'gfxinfo sem dados de frames'
    summary = f'{label}: TotalTime {samples} ms, mediana {statistics.median(samples)} ms\n' + '\n'.join(details)
    print(summary, flush=True)
    with Path('nexora-benchmark.txt').open('a') as file:
        file.write(summary + '\n\n')

adb('shell', 'wm', 'size', '1080x2400')
adb('shell', 'wm', 'density', '440')
adb('install', '-r', sys.argv[1])
seed()
open_app()
measure('main db08c3c')
adb('install', '-r', sys.argv[2])
open_app()
measure('Home e floating atualizados')
