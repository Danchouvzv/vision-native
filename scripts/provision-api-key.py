#!/usr/bin/env python3
"""USB-only credential provisioning. No secret argv, temp file, clipboard, env file or HTTP server."""
from pathlib import Path
import argparse
import getpass
import hashlib
import hmac
import json
import re
import secrets
import socket
import struct
import os
import shutil
import subprocess
import sys

SOCKET_NAME = 'com.visionnative.glasses.keyimport'

def find_adb():
    """adb on PATH, else the usual SDK locations (this project's local tool folder included)."""
    found = shutil.which('adb')
    if found:
        return found
    candidates = [os.environ.get('ANDROID_HOME'), os.environ.get('ANDROID_SDK_ROOT'),
                  str(Path.home() / 'Library/Android/sdk'), str(Path.home() / 'Library/VisionNativeTools/sdk')]
    for sdk in filter(None, candidates):
        adb = Path(sdk) / 'platform-tools' / 'adb'
        if adb.is_file() and os.access(adb, os.X_OK):
            return str(adb)
    return None

def encode_payload(pin, key):
    if not re.fullmatch(r'[0-9]{6}', pin):
        raise ValueError('Enter the six-digit code shown on the glasses.')
    if not re.fullmatch(r'sk-[A-Za-z0-9_-]{20,500}', key):
        raise ValueError('Invalid API key format. Enter a newly created key.')
    payload = bytearray(json.dumps({'pin': pin, 'apiKey': key}, separators=(',', ':')).encode('utf-8'))
    if len(payload) > 1024:
        raise ValueError('Credential packet exceeds its limit.')
    return payload

def read_reply(connection):
    response = bytearray()
    while b'\n' not in response:
        chunk = connection.recv(128)
        if not chunk or len(response) + len(chunk) > 256:
            raise ValueError('No valid confirmation from glasses. Reopen USB setup.')
        response.extend(chunk)
    try:
        result = json.loads(response)
    except (ValueError, UnicodeError):
        raise ValueError('Invalid confirmation. Reopen USB setup.') from None
    if not isinstance(result, dict):
        raise ValueError('Invalid confirmation. Reopen USB setup.')
    return result

def transfer(connection, payload, pin):
    nonce = secrets.token_hex(32)
    hello = json.dumps({'nonce': nonce}, separators=(',', ':')).encode()
    connection.sendall(struct.pack('!I', len(hello)))
    connection.sendall(hello)
    server = read_reply(connection)
    proof = server.get('proof')
    expected = hmac.new(pin.encode(), nonce.encode(), hashlib.sha256).hexdigest()
    if not isinstance(proof, str) or not hmac.compare_digest(proof, expected):
        raise ValueError('USB server verification failed. No API key was sent. Open a fresh USB setup window.')
    connection.sendall(struct.pack('!I', len(payload)))
    connection.sendall(payload)
    result = read_reply(connection)
    if result.get('saved') is not True:
        if result.get('code') == 'KEY_STORAGE':
            raise ValueError('Android Keystore could not save the key. Check the glasses screen and collect app logs.')
        raise ValueError('Key not saved. Check the code and open a fresh USB setup window.')

def only_device(adb):
    """The one connected, authorized device; otherwise stop before any secret is asked for."""
    result = subprocess.run([adb, 'devices'], capture_output=True, text=True, timeout=15)
    lines = [l.split('\t') for l in result.stdout.splitlines()[1:] if '\t' in l]
    ready = [p[0] for p in lines if p[1].strip() == 'device']
    if len(ready) == 1:
        return ready[0]
    if any(p[1].strip() == 'unauthorized' for p in lines):
        raise SystemExit('Очки не разрешили отладку: подтвердите доступ этого компьютера на очках и запустите снова. Ключ не отправлен.')
    if not ready:
        raise SystemExit('Очки не найдены: проверьте USB-кабель и режим отладки (adb devices). Ключ не отправлен.')
    raise SystemExit('Подключено несколько устройств: укажите --serial НОМЕР из "adb devices". Ключ не отправлен.')

def main():
    parser = argparse.ArgumentParser(description='Privately provision a fresh OpenAI key to Vision Native over authorized USB ADB.')
    parser.add_argument('--serial', default=None, help='Glasses serial from "adb devices"; optional when only one device is connected.')
    args = parser.parse_args()
    if not sys.stdin.isatty():
        raise SystemExit('Run in your normal Terminal: hidden credential input requires a TTY.')
    adb = find_adb()
    if adb is None:
        raise SystemExit('adb не найден. Установите Android platform-tools или задайте ANDROID_HOME. Ключ не отправлен.')
    if args.serial is None:
        args.serial = only_device(adb)
    print('На очках: Settings → API Key Settings → USB: Add / Replace Key.')
    print('Нужен новый ключ. Он не сохраняется на Mac и не выводится в журнал.')
    pin = getpass.getpass('Шестизначный USB-код с очков: ').strip()
    key = getpass.getpass('Новый OpenAI API key (ввод скрыт): ').strip()
    payload = None
    port = None
    try:
        payload = encode_payload(pin, key)
        del key
        result = subprocess.run([adb, '-s', args.serial, 'forward', 'tcp:0', 'localabstract:' + SOCKET_NAME], capture_output=True, text=True, timeout=15)
        if result.returncode != 0 or not result.stdout.strip().isdigit():
            raise ValueError('ADB forwarding failed. Check USB debugging and the glasses connection.')
        port = int(result.stdout.strip())
        if not 1 <= port <= 65535:
            raise ValueError('Invalid ADB forwarding port.')
        with socket.create_connection(('127.0.0.1', port), timeout=10) as connection:
            connection.settimeout(10)
            transfer(connection, payload, pin)
        print('Ключ сохранен на очках в зашифрованном виде. Его полное значение не показывается.')
        print('Теперь: Settings → AI Connection Test — With Key → Run Text-Only AI Test.')
    except ValueError as error:
        raise SystemExit(str(error)) from None
    except KeyboardInterrupt:
        raise SystemExit('Настройка отменена.') from None
    except Exception:
        raise SystemExit('USB provisioning failed. Reopen the USB window on the glasses and retry.') from None
    finally:
        if payload is not None:
            for index in range(len(payload)):
                payload[index] = 0
        if port is not None:
            try:
                subprocess.run([adb, '-s', args.serial, 'forward', '--remove', 'tcp:' + str(port)], capture_output=True, timeout=10)
            except Exception:
                pass

if __name__ == '__main__':
    main()
