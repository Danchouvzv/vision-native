#!/usr/bin/env python3
import hashlib
import hmac
import importlib.util
import json
from pathlib import Path
import struct
import unittest
import uuid

spec = importlib.util.spec_from_file_location('provision', Path(__file__).with_name('provision-api-key.py'))
provision = importlib.util.module_from_spec(spec)
spec.loader.exec_module(provision)

class FakeUsb:
    """Mocked USB peer. No socket, device, real key or Keystore claim."""
    def __init__(self, pin, bad_proof=False, saved=True):
        self.pin = pin; self.bad_proof = bad_proof; self.saved = saved; self.sent = []; self.phase = 0
    def sendall(self, data): self.sent.append(bytes(data))
    def recv(self, size):
        if self.phase == 0:
            nonce = json.loads(self.sent[1])['nonce']
            proof = hmac.new(self.pin.encode(), nonce.encode(), hashlib.sha256).hexdigest()
            self.phase += 1
            return (json.dumps({'proof': '0' * 64 if self.bad_proof else proof}) + '\n').encode()
        self.phase += 1
        return (json.dumps({'saved': self.saved}) + '\n').encode()

class ProvisionTests(unittest.TestCase):
    def setUp(self): self.key = 'sk-' + uuid.uuid4().hex; self.pin = '123456'
    def test_bounded_frame_matches_payload(self):
        payload = provision.encode_payload(self.pin, self.key)
        peer = FakeUsb(self.pin)
        provision.transfer(peer, payload, self.pin)
        self.assertEqual(struct.unpack('!I', peer.sent[2])[0], len(payload))
        self.assertEqual(json.loads(peer.sent[3])['apiKey'], self.key)
    def test_wrong_server_proof_never_receives_credential(self):
        peer = FakeUsb(self.pin, bad_proof=True)
        with self.assertRaises(ValueError): provision.transfer(peer, provision.encode_payload(self.pin, self.key), self.pin)
        self.assertEqual(len(peer.sent), 2)
        self.assertNotIn(self.key.encode(), b''.join(peer.sent))
    def test_wrong_pin_never_sends_credential(self):
        peer = FakeUsb('654321')
        with self.assertRaises(ValueError): provision.transfer(peer, provision.encode_payload(self.pin, self.key), self.pin)
        self.assertNotIn(self.key.encode(), b''.join(peer.sent))
    def test_false_save_not_reported_as_success(self):
        peer = FakeUsb(self.pin, saved=False)
        with self.assertRaises(ValueError): provision.transfer(peer, provision.encode_payload(self.pin, self.key), self.pin)
    def test_string_boolean_not_accepted(self):
        peer = FakeUsb(self.pin, saved='true')
        with self.assertRaises(ValueError): provision.transfer(peer, provision.encode_payload(self.pin, self.key), self.pin)
    def test_invalid_inputs_rejected_before_usb(self):
        for pin, key in [('12345', self.key), (self.pin, self.key + '\n'), ('123456\n', self.key)]:
            with self.assertRaises(ValueError): provision.encode_payload(pin, key)
    def test_connection_close_and_oversize_response_are_errors(self):
        class Closed:
            def recv(self, size): return b''
        class Large:
            def recv(self, size): return b'a' * 128
        for peer in [Closed(), Large()]:
            with self.assertRaises(ValueError): provision.read_reply(peer)
    def test_error_does_not_echo_supplied_credential(self):
        try: provision.encode_payload('12345', self.key)
        except ValueError as error: self.assertNotIn(self.key, str(error))

if __name__ == '__main__': unittest.main()
