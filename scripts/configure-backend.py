#!/usr/bin/env python3
"""Enter server credentials locally, never as command-line arguments or chat text."""
from pathlib import Path
import getpass
import json
import os
import re
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]

def configure(destination, api_key, model, pairing_code):
    destination = Path(destination)
    if destination.is_symlink():
        raise ValueError('Configuration path must not be a symlink')
    if not re.fullmatch(r'[A-Za-z0-9_-]{20,512}', api_key):
        raise ValueError('Invalid API key format')
    if not re.fullmatch(r'[A-Za-z0-9._:/-]{1,160}', model):
        raise ValueError('Invalid model name')
    if not re.fullmatch(r'[0-9]{6}', pairing_code):
        raise ValueError('Pairing code must contain six digits')
    values = {'OPENAI_API_KEY': api_key, 'OPENAI_MODEL': model, 'PAIRING_CODE': pairing_code,
              'HOST': '127.0.0.1', 'PORT': '8787', 'TOKEN_TTL_SECONDS': '28800'}
    content = ''.join(key + '=' + json.dumps(value) + '\n' for key, value in values.items())
    descriptor, temporary = tempfile.mkstemp(prefix='.env.', suffix='.tmp', dir=str(destination.parent))
    try:
        with os.fdopen(descriptor, 'w', encoding='utf-8') as stream:
            stream.write(content)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, destination)
        os.chmod(destination, 0o600)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)

def main():
    if not sys.stdin.isatty():
        raise SystemExit('Run this command in your normal Terminal for hidden credential input.')
    print('Настройка AI-сервера Vision Native. Ключ вводится скрыто и остается в backend/.env.')
    key = getpass.getpass('Новый OpenAI API key: ').strip()
    model = input('Модель [gpt-4.1-mini]: ').strip() or 'gpt-4.1-mini'
    code = getpass.getpass('Придумай шестизначный код для Settings / Pair Backend: ').strip()
    confirm = getpass.getpass('Повтори шестизначный код: ').strip()
    if code != confirm:
        raise SystemExit('Коды не совпали. Настройки не изменены.')
    try:
        configure(ROOT / 'backend/.env', key, model, code)
    except ValueError as error:
        raise SystemExit(str(error))
    print('Настройки сохранены в backend/.env с правами 600. Ключ не выводится в журнал.')

if __name__ == '__main__':
    main()
