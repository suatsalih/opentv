import subprocess, sys, time, re, os, threading, functools, http.server, datetime as dt
import xml.etree.ElementTree as ET
kind = sys.argv[1]
os.makedirs('shots', exist_ok=True); os.makedirs('www', exist_ok=True)

def sh(*a):
    return subprocess.run(['adb', *a], capture_output=True, timeout=90).stdout

# --- a fake provider: long names, ampersands, a programme guide and a real stream
subprocess.run('ffmpeg -loglevel error -f lavfi -i testsrc=size=1280x720:rate=25 -t 900 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -y www/c.ts', shell=True, check=True)
names = ['BBC One HD', 'ITV1 FHD', 'Channel 4', 'Sky Sports Premier League Ultra HD Extra Long Name',
         'Discovery &amp; Science', 'National Geographic Wild HD', 'News 24', 'Film Four', 'Kids Zone', 'Music TV',
         'History Channel', 'Comedy Central']
now = dt.datetime.utcnow().replace(minute=0, second=0, microsecond=0)
m3u = ['#EXTM3U url-tvg="http://10.0.2.2:8000/epg.xml"']
xml = ['<tv>']
for i, n in enumerate(names, 1):
    group = ['Entertainment', 'Sports &amp; Events', 'Documentaries and Factual Television'][i % 3]
    m3u += [f'#EXTINF:-1 tvg-id="c{i}" tvg-chno="{100+i}" group-title="{group}",{n}', f'http://10.0.2.2:8000/c.ts?{i}']
    xml.append(f'<channel id="c{i}"><display-name>{n}</display-name></channel>')
    for k in range(-2, 20):
        a, b = now + dt.timedelta(minutes=45 * k), now + dt.timedelta(minutes=45 * (k + 1))
        xml.append(f'<programme start="{a:%Y%m%d%H%M%S} +0000" stop="{b:%Y%m%d%H%M%S} +0000" channel="c{i}"><title>The Very Long Programme Title Number {k+3}</title></programme>')
open('www/p.m3u', 'w').write('\n'.join(m3u))
open('www/epg.xml', 'w').write('\n'.join(xml) + '</tv>')
h = functools.partial(http.server.SimpleHTTPRequestHandler, directory='www')
srv = http.server.ThreadingHTTPServer(('0.0.0.0', 8000), h)
threading.Thread(target=srv.serve_forever, daemon=True).start()

sh('install', '-r', '-g', sys.argv[2])
pkg = [l.split(':')[1] for l in sh('shell', 'pm', 'list', 'packages').decode().split() if 'opentv' in l][0]
for s in ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'):
    sh('shell', 'settings', 'put', 'global', s, '0')

def nodes():
    for _ in range(3):
        sh('shell', 'rm', '-f', '/sdcard/u.xml')
        sh('shell', 'uiautomator', 'dump', '/sdcard/u.xml')
        raw = sh('exec-out', 'cat', '/sdcard/u.xml')
        try:
            return list(ET.fromstring(raw).iter('node'))
        except ET.ParseError:
            time.sleep(2)
    return []

def tap(*labels, wait=3):
    ns = nodes()
    for label in labels:
        for n in ns:
            if label in (n.get('text'), n.get('content-desc')):
                x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
                sh('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2)); time.sleep(wait)
                return True
    print('not found', labels, [n.get('text') for n in ns if n.get('text')][:40])
    return False

def key(*codes, wait=1.0):
    for c in codes:
        sh('shell', 'input', 'keyevent', 'KEYCODE_' + c); time.sleep(wait)

count = [0]
def shot(name):
    count[0] += 1
    open(f'shots/{kind}-{count[0]:02d}-{name}.png', 'wb').write(sh('exec-out', 'screencap', '-p'))

def rotate(r):
    sh('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
    sh('shell', 'settings', 'put', 'system', 'user_rotation', str(r)); time.sleep(5)

sh('shell', 'am', 'start', '-n', pkg + '/app.opentv.MainActivity'); time.sleep(15)
shot('first')
if kind == 'tv':
    tap('Type it on the TV instead')
tap('M3U playlist URL'); tap('Playlist URL')
sh('shell', 'input', 'text', 'http://10.0.2.2:8000/p.m3u'); time.sleep(2)
key('BACK'); shot('add-provider')
if not tap('Save and load'):
    key('PAGE_DOWN'); tap('Save and load')
time.sleep(30); shot('home')
tap('Not now', 'Later', 'Cancel'); shot('home2')
key('DPAD_DOWN', 'DPAD_DOWN'); shot('cursor-guide')
key('DPAD_RIGHT'); shot('cursor-right')
key('DPAD_LEFT', 'DPAD_LEFT'); shot('cursor-categories')
key('DPAD_LEFT'); shot('cursor-menu')

def settings_tour(tag):
    if not tap('Settings'):
        shot(tag + '-no-cog'); return
    shot(tag + '-settings'); key('DPAD_DOWN', 'DPAD_DOWN'); shot(tag + '-settings-cursor')
    for title in ('App settings', 'App Settings', 'Appearance'):
        if tap(title):
            break
    shot(tag + '-app-settings'); key('DPAD_DOWN', 'DPAD_DOWN', 'DPAD_DOWN'); shot(tag + '-app-cursor')
    for i in range(3):
        key(*['DPAD_DOWN'] * 4, wait=0.4); shot(f'{tag}-app-cursor{i}')
    key('BACK'); key('BACK', wait=2)

settings_tour('main')
if kind == 'phone':
    rotate(1); shot('land-home'); settings_tour('land'); rotate(0)
    rotate(1)

# player and its button bar
tap('Live TV', wait=4)
tap('BBC One HD'); tap('BBC One HD', wait=12); shot('player')
open('shots/%s-session.txt' % kind, 'wb').write(sh('shell', 'dumpsys', 'media_session'))
key('DPAD_CENTER', wait=2); shot('player-controls')
key('DPAD_RIGHT', 'DPAD_RIGHT'); shot('player-cursor')
open('shots/%s-log.txt' % kind, 'wb').write(sh('logcat', '-d', '-s', 'AndroidRuntime:E'))
