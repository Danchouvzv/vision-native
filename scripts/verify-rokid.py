#!/usr/bin/env python3
"""Run in normal macOS Terminal. Real-device evidence only; no secret/photo/audio extraction or paid requests."""
import argparse, datetime, json, os, pathlib, re, shutil, subprocess, sys

ROOT=pathlib.Path(__file__).resolve().parents[1]
PACKAGE='com.visionnative.glasses'
PASS='PASS — REAL DEVICE'

def package_version(text):
    code=re.search(r'\bversionCode=(\d+)',text)
    name=re.search(r'\bversionName=([^\s]+)',text)
    return (int(code.group(1)),name.group(1)) if code and name else None

def needs_install(installed,expected):
    return installed is None or installed[0]<expected[0]

def failure_status(output):
    return 'BLOCKED' if re.search(r'not allow|permission|denied|not permitted|unauthorized|error:\s*closed|device offline|timed out',output,re.I) else 'FAIL'

def launched(text):
    return bool(re.search(r'^Status:\s*ok\s*$',text,re.M)) and not re.search(r'Error:|Exception',text)

class Check:
    def __init__(self,args):
        self.args=args
        sdk=pathlib.Path(os.environ.get('ANDROID_HOME',str(pathlib.Path.home()/'Library/Android/sdk')))
        self.adb=str(sdk/'platform-tools/adb') if (sdk/'platform-tools/adb').is_file() else shutil.which('adb')
        self.output=ROOT/'evidence/private'/('rokid-'+datetime.datetime.now().strftime('%Y%m%d-%H%M%S-%f'))
        self.output.mkdir(parents=True,mode=0o700)
        self.results={}
    def run(self,argv,device=True,binary=False):
        command=[self.adb]+(['-s',self.args.serial] if device else [])+argv
        try:
            return subprocess.run(command,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=not binary,timeout=35)
        except subprocess.TimeoutExpired as e:
            # An observed timeout is not a successful command. Retain partial diagnostics and continue independent checks.
            def raw(value):return value if isinstance(value,bytes) else (value or '').encode('utf-8')
            stdout=raw(e.stdout);stderr=raw(e.stderr)+b'\nCommand timed out after 35 seconds; no automatic retry.\n'
            return subprocess.CompletedProcess(command,124,stdout if binary else stdout.decode('utf-8',errors='replace'),stderr if binary else stderr.decode('utf-8',errors='replace'))
    def record(self,name,status,detail=''):
        self.results[name]={'status':status,'detail':detail}
        print(status+': '+name+(' — '+detail if detail else ''))
    def execute(self):
        if not self.adb:
            self.record('ADB','BLOCKED','Android SDK platform-tools not found');return
        r=self.run(['devices','-l'],device=False)
        if r.returncode:
            (self.output/'adb-error.txt').write_text(r.stderr)
            self.record('ADB','BLOCKED','ADB server unavailable; see adb-error.txt');return
        match=re.search(r'^'+re.escape(self.args.serial)+r'\s+(\S+)',r.stdout,re.M)
        if not match or match.group(1)!='device':
            self.record('USB connection','BLOCKED','Target missing, offline or USB debugging not authorized');return
        self.record('USB connection',PASS,self.args.serial)
        for name,prop in [('Model','ro.product.model'),('API level','ro.build.version.sdk'),('ABI','ro.product.cpu.abilist')]:
            r=self.run(['shell','getprop',prop]);self.record(name,PASS if r.returncode==0 and r.stdout.strip() else 'FAIL',r.stdout.strip()[:150])
        for command in ['size','density']:
            r=self.run(['shell','wm',command])
            detail=(r.stdout+r.stderr).strip()
            (self.output/('display-'+command+'.txt')).write_text(detail)
            self.record('Display '+command,PASS if r.returncode==0 and detail else failure_status(detail),detail[:180])
        config=(ROOT/'app/build.gradle.kts').read_text()
        expected=(int(re.search(r'versionCode\s*=\s*(\d+)',config).group(1)),re.search(r'versionName\s*=\s*"([^"]+)"',config).group(1))
        r=self.run(['shell','dumpsys','package',PACKAGE]);installed=package_version(r.stdout)
        package_query_ok=r.returncode==0 and not re.search(r'not allow|permission denied',r.stdout+r.stderr,re.I)
        (self.output/'package-query.txt').write_text(r.stdout+r.stderr)
        if not package_query_ok:self.record('Package inspection','BLOCKED','ADB package query unavailable; installed version unknown. '+(r.stdout+r.stderr).strip()[:160]+'; see package-query.txt')
        if self.args.install and not self.args.collect_only and package_query_ok and needs_install(installed,expected):
            apk=ROOT/'dist/vision-native-debug.apk'
            if not apk.is_file():self.record('Install','BLOCKED','APK missing');return
            r=self.run(['install','-r',str(apk)])
            (self.output/'install.txt').write_text(r.stdout+r.stderr)
            if r.returncode or not re.search(r'^Success\s*$',r.stdout,re.M):
                self.record('Install',failure_status(r.stdout+r.stderr),'See install.txt; collecting existing app without reinstall retry')
            else:
                self.record('Install',PASS,'update -r')
                r=self.run(['shell','dumpsys','package',PACKAGE]);installed=package_version(r.stdout)
        if installed is None:
            self.record('Installed app','BLOCKED','Version unavailable; package may be absent or inspection restricted. Existing app not removed.')
        else:
            self.record('Installed app',PASS,f'{installed[1]} / code {installed[0]}')
            self.record('Expected build',PASS if installed==expected else 'BLOCKED',f'Expected {expected[1]} / code {expected[0]}; installed {installed[1]} / code {installed[0]}')
            if installed[0]>expected[0]:print('Newer installed version preserved; no downgrade.')
        if not self.args.collect_only and installed is not None:
            r=self.run(['shell','am','start','-W','-n',PACKAGE+'/.ui.MainActivity'])
            (self.output/'launch.txt').write_text(r.stdout+r.stderr)
            self.record('Activity launch',PASS if r.returncode==0 and launched(r.stdout) else 'FAIL','See launch.txt; rendering/input still require review')
        r=self.run(['shell','pidof',PACKAGE]);pid=r.stdout.strip().split()[0] if r.stdout.strip() else None
        self.record('App process',PASS if pid and pid.isdigit() else 'BLOCKED','PID '+pid if pid and pid.isdigit() else 'App not running or process inspection restricted')
        if pid and pid.isdigit():
            r=self.run(['logcat','-d','-t','300','-v','threadtime','--pid='+pid,'VisionNative:I','AndroidRuntime:E','*:S'])
            (self.output/'app-logcat.txt').write_text(r.stdout+r.stderr)
            self.record('App logs',PASS if r.returncode==0 else failure_status(r.stdout+r.stderr),'Current app process only' if r.returncode==0 else (r.stdout+r.stderr).strip()[-180:])
        if self.args.screenshot:
            r=self.run(['exec-out','screencap','-p'],binary=True)
            valid=r.returncode==0 and r.stdout.startswith(b'\x89PNG\r\n\x1a\n')
            if valid:(self.output/'screen.png').write_bytes(r.stdout)
            self.record('Screenshot captured',PASS if valid else failure_status(r.stderr.decode('utf-8',errors='replace')),'Private device screenshot; optical visibility still needs review' if valid else r.stderr.decode('utf-8',errors='replace').strip()[:180])
        for name in ['Physical swipes/taps','Optical UI and Canvas appearance','Camera JPEG captures 1–3','Retake/delete/session persistence','Native app network/authenticated API','Photo → diagram → steps → answer','Voice/Listening regression']:
            self.record(name,'BLOCKED','Not exercised by this inspection; follow docs/DIAGRAM_FIRST.md')
    def finish(self):
        (self.output/'report.json').write_text(json.dumps(self.results,ensure_ascii=False,indent=2)+'\n')
        print('\nReport: '+str(self.output/'report.json'))

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--serial',default=os.environ.get('ANDROID_SERIAL','1906092626100848'))
    p.add_argument('--install',action='store_true',help='Update absent/older app using adb install -r; never uninstall/downgrade')
    p.add_argument('--collect-only',action='store_true',help='Keep the current app screen; collect evidence without install or launch')
    p.add_argument('--screenshot',action='store_true',help='Save the actual current screen privately')
    args=p.parse_args();check=Check(args)
    try:check.execute()
    except subprocess.TimeoutExpired:check.record('Command timeout','BLOCKED','35-second bound reached; no automatic retry')
    except OSError as e:check.record('Host command','BLOCKED',type(e).__name__)
    finally:check.finish()
    return 0 if check.results.get('USB connection',{}).get('status')==PASS and all(r['status']!='FAIL' for r in check.results.values()) else 1
if __name__=='__main__':sys.exit(main())
