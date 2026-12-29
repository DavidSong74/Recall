#!/usr/bin/env python3
"""Mac preview loop for the Recall_Dev AVD."""
import fcntl, os, subprocess as sp, time
from pathlib import Path
os.chdir(Path(__file__).resolve().parent)
sdk = Path.home() / 'Library/Android/sdk'
os.environ['JAVA_HOME'] = '/Applications/Android Studio.app/Contents/jbr/Contents/Home'
Path(".gradle").mkdir(exist_ok=True)
lock = open('.gradle/preview.lock','w')
try:
    fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
except BlockingIOError:
    raise SystemExit('Recall preview is already running.')
adb = [str(sdk/'platform-tools/adb'),'-s','emulator-5582']
def read(*args):
    return sp.run(adb+list(args),capture_output=True,text=True,timeout=10).stdout.strip()
def correct_device():
    return read('emu','avd','name').splitlines()[:1]==['Recall_Dev']
def files():
    return {p:p.stat().st_mtime_ns for p in Path('src/main').rglob('*') if p.is_file()}
def deploy():
    print('Building Recall…',flush=True)
    sp.run(['./gradlew','--offline','-q','assembleDebug'],check=True)
    if not correct_device():
        raise SystemExit('Recall Dev disconnected.')
    sp.run(adb+['install','-r','build/outputs/apk/debug/Recall-debug.apk'],check=True)
    sp.run(adb+['shell','am','start','-W','-n','io.recall.voice/.Main'],check=True)
    print('Watching src/main. Save to rebuild. Press Ctrl+C to stop.',flush=True)
def preview():
    if not correct_device():
        if 'emulator-5582' in sp.check_output([adb[0],'devices'],text=True):
            raise SystemExit('Emulator port 5582 is busy.')
        sp.Popen([str(sdk/'emulator/emulator'),'-avd','Recall_Dev','-port','5582'],
                 start_new_session=True,stdout=sp.DEVNULL,stderr=sp.DEVNULL)
    for _ in range(120):
        if correct_device() and read('shell','getprop','sys.boot_completed')=='1':
            break
        time.sleep(1)
    else:
        raise SystemExit('Emulator did not finish booting.')
    previous=None
    while True:
        current=files()
        if current!=previous:
            time.sleep(.8)
            if current!=files():
                continue
            previous=current
            try:
                deploy()
            except sp.CalledProcessError:
                print('Preview failed. Fix the error and save again.',flush=True)
        time.sleep(1)
        if not correct_device():
            break
try:
    preview()
except KeyboardInterrupt:
    print('Preview stopped.')
