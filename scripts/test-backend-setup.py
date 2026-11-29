#!/usr/bin/env python3
import importlib.util
from pathlib import Path
import stat
import tempfile
import unittest

spec = importlib.util.spec_from_file_location('backend_setup', Path(__file__).with_name('configure-backend.py'))
setup = importlib.util.module_from_spec(spec)
spec.loader.exec_module(setup)

class ConfigurationTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.path = Path(self.directory.name) / '.env'
        self.key = 'fixture-not-an-actual-api-key'
    def tearDown(self):
        self.directory.cleanup()
    def test_private_file_permissions(self):
        setup.configure(self.path, self.key, 'fixture-model', '123456')
        self.assertEqual(stat.S_IMODE(self.path.stat().st_mode), 0o600)
    def test_fields_written_without_shell_evaluation(self):
        setup.configure(self.path, self.key, 'fixture-model', '123456')
        text = self.path.read_text()
        self.assertIn('OPENAI_MODEL="fixture-model"', text)
        self.assertIn('HOST="127.0.0.1"', text)
        self.assertIn('PAIRING_CODE="123456"', text)
    def test_invalid_key_preserves_existing_settings(self):
        self.path.write_text('original')
        with self.assertRaises(ValueError): setup.configure(self.path, 'invalid\nkey', 'fixture-model', '123456')
        self.assertEqual(self.path.read_text(), 'original')
    def test_invalid_pairing_code_rejected(self):
        with self.assertRaises(ValueError): setup.configure(self.path, self.key, 'fixture-model', '12345')
        self.assertFalse(self.path.exists())
    def test_model_cannot_inject_environment_lines(self):
        with self.assertRaises(ValueError): setup.configure(self.path, self.key, 'model\nHOST=elsewhere', '123456')
        self.assertFalse(self.path.exists())
    def test_symlink_does_not_replace_another_file(self):
        original = self.path.parent / 'other'
        original.write_text('unchanged')
        self.path.symlink_to(original)
        with self.assertRaises(ValueError): setup.configure(self.path, self.key, 'fixture-model', '123456')
        self.assertEqual(original.read_text(), 'unchanged')
    def test_replace_leaves_no_secret_temporary_files(self):
        setup.configure(self.path, self.key, 'fixture-model', '123456')
        setup.configure(self.path, self.key, 'another-model', '654321')
        self.assertEqual([p.name for p in self.path.parent.iterdir()], ['.env'])

if __name__ == '__main__':
    unittest.main()
