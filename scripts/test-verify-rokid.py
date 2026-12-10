#!/usr/bin/env python3
"""Mocked helper tests only; no ADB calls and no real-device PASS claim."""
import importlib.util,pathlib,unittest,tempfile,types,subprocess,io,contextlib
from unittest import mock
spec=importlib.util.spec_from_file_location('verify',pathlib.Path(__file__).with_name('verify-rokid.py'))
v=importlib.util.module_from_spec(spec);spec.loader.exec_module(v)
class Checks(unittest.TestCase):
    def test_parse_actual_dumpsys_shape(self):self.assertEqual(v.package_version('versionCode=16 minSdk=26 targetSdk=34\nversionName=0.7.0\n'),(16,'0.7.0'))
    def test_absent_package(self):self.assertIsNone(v.package_version('Unable to find package'))
    def test_current_build_not_reinstalled(self):self.assertFalse(v.needs_install((16,'0.7.0'),(16,'0.7.0')))
    def test_older_or_absent_updated(self):self.assertTrue(v.needs_install(None,(16,'0.7.0')));self.assertTrue(v.needs_install((10,'0.5.2'),(16,'0.7.0')))
    def test_newer_never_downgraded(self):self.assertFalse(v.needs_install((17,'0.7.1'),(16,'0.7.0')))
    def test_install_policy_is_blocker_not_compilation_failure(self):self.assertEqual(v.failure_status('error: not allow package install!'),'BLOCKED')
    def test_shell_permission_is_blocker(self):self.assertEqual(v.failure_status('Permission denied'),'BLOCKED')
    def test_real_install_failure_remains_failure(self):self.assertEqual(v.failure_status('INSTALL_FAILED_INVALID_APK'),'FAIL')
    def test_launch_requires_am_status(self):self.assertTrue(v.launched('Status: ok\nActivity: com.visionnative.glasses/.ui.MainActivity\n'));self.assertFalse(v.launched('Error: Activity class does not exist'))
class FlowChecks(unittest.TestCase):
    def run_fixture(self,package_denied=False):
        calls=[]
        with tempfile.TemporaryDirectory() as directory:
            checker=v.Check.__new__(v.Check)
            checker.args=types.SimpleNamespace(serial='fixture_serial',install=True,collect_only=False,screenshot=False)
            checker.adb='mock-adb';checker.output=pathlib.Path(directory);checker.results={}
            def fake(argv,device=True,binary=False):
                calls.append(argv)
                if argv==['devices','-l']:return subprocess.CompletedProcess(argv,0,'fixture_serial device\n','')
                if argv[:2]==['shell','getprop']:return subprocess.CompletedProcess(argv,0,'32\n','')
                if argv[:2]==['shell','wm']:return subprocess.CompletedProcess(argv,1,'','Permission denied')
                if argv[:3]==['shell','dumpsys','package']:
                    return subprocess.CompletedProcess(argv,1 if package_denied else 0,'' if package_denied else 'versionCode=1 minSdk=26\nversionName=0.1.0\n','Permission denied' if package_denied else '')
                if argv[0]=='install':return subprocess.CompletedProcess(argv,1,'Performing Streamed Install','error: not allow package install!')
                if argv[:2]==['shell','am']:return subprocess.CompletedProcess(argv,0,'Status: ok\n','')
                if argv[:2]==['shell','pidof']:return subprocess.CompletedProcess(argv,0,'123\n','')
                if argv[0]=='logcat':return subprocess.CompletedProcess(argv,0,'mock sanitized app log','')
                raise AssertionError(argv)
            checker.run=fake
            with contextlib.redirect_stdout(io.StringIO()):checker.execute()
            return checker.results,calls
    def test_install_policy_does_not_prevent_readonly_collection(self):
        results,calls=self.run_fixture()
        self.assertEqual(results['Install']['status'],'BLOCKED')
        self.assertEqual(results['Installed app']['detail'],'0.1.0 / code 1')
        self.assertEqual(sum(c[0]=='install' for c in calls),1)
        self.assertTrue(any(c[0]=='logcat' for c in calls))
        self.assertFalse(any('uninstall' in c for c in calls))
    def test_unknown_package_version_does_not_trigger_install(self):
        results,calls=self.run_fixture(True)
        self.assertEqual(results['Package inspection']['status'],'BLOCKED')
        self.assertFalse(any(c[0]=='install' for c in calls))
        self.assertTrue(any(c[0]=='logcat' for c in calls))
class CommandFailureChecks(unittest.TestCase):
    def test_closed_transport_does_not_mean_app_failure(self):self.assertEqual(v.failure_status('error: closed'),'BLOCKED')
    def test_timeout_returns_failed_command_without_aborting_collection(self):
        checker=v.Check.__new__(v.Check);checker.adb='mock-adb';checker.args=types.SimpleNamespace(serial='fixture')
        with mock.patch.object(v.subprocess,'run',side_effect=subprocess.TimeoutExpired('logcat',35,output=b'partial',stderr=b'')):
            result=checker.run(['logcat','-d'])
        self.assertEqual(result.returncode,124);self.assertEqual(result.stdout,'partial');self.assertIn('timed out',result.stderr)
        self.assertEqual(v.failure_status(result.stderr),'BLOCKED')
    def test_binary_timeout_is_not_a_valid_screenshot(self):
        checker=v.Check.__new__(v.Check);checker.adb='mock-adb';checker.args=types.SimpleNamespace(serial='fixture')
        with mock.patch.object(v.subprocess,'run',side_effect=subprocess.TimeoutExpired('screencap',35,output=b'partial')):
            result=checker.run(['exec-out','screencap','-p'],binary=True)
        self.assertEqual(result.returncode,124);self.assertIsInstance(result.stdout,bytes)
if __name__=='__main__':unittest.main()
