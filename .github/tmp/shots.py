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
class Logged(http.server.SimpleHTTPRequestHandler):
    def log_message(self, fmt, *a):
        with open('hits.txt', 'a') as f:
            f.write((fmt % a) + '\n')
    def do_GET(self):
        if not self.path.startswith('/c.ts'):
            return super().do_GET()
        # Like a real live channel: no length, no seeking, a short head start then just over real time.
        self.send_response(200)
        self.send_header('Content-Type', 'video/mp2t')
        self.end_headers()
        rate = os.path.getsize('www/c.ts') / 900
        sent, began = 0, time.time()
        try:
            with open('www/c.ts', 'rb') as f:
                while chunk := f.read(16384):
                    self.wfile.write(chunk); sent += len(chunk)
                    ahead = sent - rate * (6 + 1.15 * (time.time() - began))
                    if ahead > 0:
                        time.sleep(ahead / rate)
        except OSError:
            pass
open('hits.txt', 'w').close()
h = functools.partial(Logged, directory='www')
srv = http.server.ThreadingHTTPServer(('0.0.0.0', 8000), h)
threading.Thread(target=srv.serve_forever, daemon=True).start()

for l in sh('shell', 'pm', 'list', 'packages').decode().split():
    if 'opentv' in l: sh('uninstall', l.split(':')[1])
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
key('DPAD_RIGHT', 'DPAD_RIGHT', 'DPAD_DOWN'); shot('cursor-categories')
key('DPAD_RIGHT', wait=2); key('DPAD_DOWN', 'DPAD_DOWN', wait=2); shot('cursor-guide')
key('DPAD_RIGHT', 'DPAD_RIGHT'); shot('cursor-programme')

def stay():
    tap('Stay', wait=2) if any(n.get('text') == 'Stay' for n in nodes()) else None

def settings_tour(tag):
    stay()
    if not tap('Settings'):
        shot(tag + '-no-cog'); return
    shot(tag + '-settings')
    for i, title in enumerate(('Display & playback', 'Recording', 'Parental controls', 'About')):
        if not tap(title):
            key('PAGE_DOWN', 'PAGE_DOWN'); tap(title)
        shot(f'{tag}-s{i}')
        key(*['DPAD_DOWN'] * 3, wait=0.5); shot(f'{tag}-s{i}-cursor')
        key('DPAD_DOWN', 'DPAD_DOWN', wait=0.3); shot(f'{tag}-s{i}-middle')
        key(*['DPAD_DOWN'] * 3, wait=0.3); shot(f'{tag}-s{i}-lower')
        key('BACK', wait=2)
        if any(n.get('text') == title for n in nodes()) and not any(n.get('text') == 'Providers' for n in nodes()):
            key('BACK', wait=2)
    tap('Done', wait=3); stay()

def player(tag):
    stay(); tap('Live TV', wait=4); stay()
    hits = lambda: open('hits.txt').read().count('GET /c.ts')
    time.sleep(8); before = hits()
    if not tap('Watch', wait=10):
        tap('101 \u00b7 BBC One', wait=10)
    shot(tag + '-player')
    open(f'shots/{kind}-{tag}-session.txt', 'wb').write(sh('shell', 'dumpsys', 'media_session'))
    key('DPAD_CENTER', wait=1); shot(tag + '-controls')
    key('DPAD_RIGHT', 'DPAD_RIGHT', wait=0.5); shot(tag + '-controls-cursor')
    key('BACK', wait=2); key('DPAD_LEFT', wait=2); shot(tag + '-channel-list')
    open(f'shots/{kind}-{tag}-connections.txt', 'w').write(f'preview={before} fullscreen={hits()} ')
    for _ in range(5):
        if any(n.get('content-desc') == 'Settings' or n.get('text') in ('Watch', 'Stay') for n in nodes()):
            break
        key('BACK', wait=2)
    stay(); time.sleep(6); shot(tag + '-back-to-guide')
    open(f'shots/{kind}-{tag}-connections.txt', 'a').write(f'back={hits()}')

def search(tag):
    stay()
    if tap('Search', wait=4):
        shot(tag + '-search'); key('BACK', wait=2); key('BACK', wait=2); stay()


# Film leaving full screen, with animations on as on a real phone.
for s in ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'):
    sh('shell', 'settings', 'put', 'global', s, '1')
def film(name, act):
    rec = subprocess.Popen(['adb', 'shell', 'screenrecord', '--time-limit', '13', '/sdcard/f.mp4'])
    time.sleep(3.5); act(); rec.wait(); time.sleep(1)
    sh('pull', '/sdcard/f.mp4', f'shots/{name}.mp4')
    subprocess.run(f'ffmpeg -loglevel error -y -ss 2 -t 5 -i shots/{name}.mp4 -vf "fps=12,scale=-2:150,tile=10x6" -frames:v 1 shots/{name}.png', shell=True)
rotate(1); stay(); tap('Watch', wait=10); shot('full')
film('rotate', lambda: sh('shell', 'settings', 'put', 'system', 'user_rotation', '0'))
shot('after-rotate')
rotate(1); stay(); tap('Watch', wait=10)
film('back', lambda: (key('BACK', wait=0.5), key('BACK', wait=0.1)))
shot('after-back')
sys.exit()

rotate(0)
out = open('shots/closing.txt', 'w')
def launch():
    sh('shell', 'am', 'start', '-n', pkg + '/app.opentv.MainActivity'); time.sleep(8); tap('Not now') if any(n.get('text') == 'Not now' for n in nodes()) else None
def report(name):
    for wait in (4, 25):
        time.sleep(wait)
        pid = sh('shell', 'pidof', pkg).decode().strip()
        proc = [l.strip() for l in sh('shell', 'dumpsys', 'activity', 'processes', pkg).decode().splitlines() if 'curProcState' in l or 'Proc #' in l or ' oom' in l][:3]
        sess = sh('shell', 'dumpsys', 'media_session').decode().count('package=' + pkg)
        out.write(f'{name} +{wait}s pid={pid or "none"} sessions={sess} {proc}\n')
    shot('close-' + name)
def watch():
    tap('101 \u00b7 BBC One', wait=8)
def swipe_away():
    sh('shell', 'input', 'keyevent', 'KEYCODE_APP_SWITCH'); time.sleep(3); shot('recents')
    sh('shell', 'input', 'swipe', '540', '1100', '540', '100', '200'); time.sleep(1)
sh('logcat', '-b', 'events', '-c')
for name in ('leave', 'swipe-guide', 'swipe-full', 'pip-dismiss'):
    launch()
    if name == 'leave':
        stay(); key('BACK', wait=2); tap('Leave', wait=0)
    elif name == 'swipe-guide':
        swipe_away()
    elif name == 'swipe-full':
        watch(); shot('full-before-swipe'); swipe_away()
    else:
        watch(); key('HOME', wait=4); shot('pip')
        txt = sh('shell', 'cmd', 'activity', 'stack', 'list').decode()
        m = [re.findall(r'-?\d+', l.split('bounds=')[1].split(' ')[0]) for l in txt.splitlines() if 'pinned' in l and 'bounds=' in l] or \
            [re.findall(r'-?\d+', l.split('bounds=')[1].split(' ')[0]) for l in txt.splitlines() if l.startswith('Stack') and 'bounds=[0,0]' not in l and 'bounds=' in l]
        out.write(f'pip bounds {m}\n')
        if m:
            x = (int(m[0][0]) + int(m[0][2])) // 2; y = (int(m[0][1]) + int(m[0][3])) // 2
            sh('shell', 'input', 'draganddrop', str(x), str(y), '540', '2250', '1500')
    report(name)
out.write(sh('logcat', '-d', '-b', 'events', '-s', 'am_proc_start', 'am_proc_died', 'am_kill', 'am_finish_activity', 'am_destroy_activity').decode())
out.close()
open('shots/%s-log.txt' % kind, 'wb').write(sh('logcat', '-d', '-s', 'AndroidRuntime:E'))
sys.exit()
player('port' if kind == 'phone' else 'tv')
settings_tour('main')
search('main')
if kind == 'phone':
    rotate(1); stay(); shot('land-home')
    player('land'); settings_tour('land'); search('land')
open('shots/%s-log.txt' % kind, 'wb').write(sh('logcat', '-d', '-s', 'AndroidRuntime:E'))
