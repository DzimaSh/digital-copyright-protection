"""Reproducible educational checks; never use the toy curve or fixed keys in production."""
import argparse
import hashlib
import json
import platform
from pathlib import Path

import cryptography
from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives.asymmetric import ed25519, x25519
from cryptography.hazmat.primitives.serialization import Encoding, PublicFormat

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--check", action="store_true", help="Compare with the saved results without rewriting them.")
args = parser.parse_args()

P, A, B, N = 17, 2, 2, 19
G = (5, 1)


def add(p, q):
    if p is None:
        return q
    if q is None:
        return p
    x, y = p
    u, v = q
    if x == u and (y + v) % P == 0:
        return None
    slope = ((3 * x * x + A) * pow(2 * y, -1, P) if p == q
             else (v - y) * pow(u - x, -1, P)) % P
    rx = (slope * slope - x - u) % P
    return rx, (slope * (x - rx) - y) % P


def mul(k, p=G):
    result = None
    while k:
        if k & 1:
            result = add(result, p)
        p = add(p, p)
        k >>= 1
    return result


def sign(z, d, k):
    r = mul(k)[0] % N
    s = pow(k, -1, N) * (z + r * d) % N
    if not r or not s:
        raise ValueError("Invalid toy nonce")
    return r, s


def verify(z, q, sig):
    r, s = sig
    if not (0 < r < N and 0 < s < N):
        return False
    w = pow(s, -1, N)
    result = add(mul(z * w % N), mul(r * w % N, q))
    return result is not None and result[0] % N == r


checks = []


def check(name, condition):
    if not condition:
        raise AssertionError(name)
    checks.append({"name": name, "passed": True})


points = [(x, y) for x in range(P) for y in range(P)
          if (y * y - x**3 - A * x - B) % P == 0]
group = [None] + points
check("toy curve has 19 points including infinity", len(group) == N)
check("G has order 19", mul(N) is None and all(mul(i) is not None for i in range(1, N)))
check("closure, identity, inverse and associativity on all toy points",
      all(add(p, None) == p for p in group)
      and all(add(p, (p[0], -p[1] % P)) is None for p in points)
      and all(add(p, q) in group for p in group for q in group)
      and all(add(add(p, q), r) == add(p, add(q, r)) for p in group for q in group for r in group))
qa, qb = mul(7), mul(11)
check("toy ECDH: both shared points equal G", mul(7, qb) == mul(11, qa) == G)
sig1, sig2 = sign(9, 7, 3), sign(4, 7, 3)
check("toy signatures equal (10,1) and (10,12)", sig1 == (10, 1) and sig2 == (10, 12))
check("valid toy signature accepted", verify(9, qa, sig1))
check("changed digest rejected", not verify(10, qa, sig1))
k = (9 - 4) * pow(sig1[1] - sig2[1], -1, N) % N
d = (sig1[1] * k - 9) * pow(sig1[0], -1, N) % N
check("reused nonce exposes k=3 and d=7", (k, d) == (3, 7))

# RFC 8032, section 7.1, TEST 1. Public test material, not a real secret.
seed = bytes.fromhex("9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60")
key = ed25519.Ed25519PrivateKey.from_private_bytes(seed)
pub = key.public_key()
expected_pk = bytes.fromhex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
expected_sig = bytes.fromhex(
    "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555f"
    "b8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b")
check("RFC 8032 test 1 public key", pub.public_bytes(Encoding.Raw, PublicFormat.Raw) == expected_pk)
check("RFC 8032 test 1 empty-message signature", key.sign(b"") == expected_sig)

# RFC 7748, section 6.1, Alice/Bob test vector.
alice = x25519.X25519PrivateKey.from_private_bytes(bytes.fromhex(
    "77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a"))
bob = x25519.X25519PrivateKey.from_private_bytes(bytes.fromhex(
    "5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb"))
shared = alice.exchange(bob.public_key())
check("RFC 7748 shared secret", shared == bob.exchange(alice.public_key()) == bytes.fromhex(
    "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742"))

work = "Учебное произведение: версия 1.\n".encode("utf-8")
license_data = {
    "version": 1, "license_id": "DEMO-001", "work_id": "WORK-001",
    "sha256": hashlib.sha256(work).hexdigest(), "recipient": "student-demo",
    "rights": ["read"], "expires": "2026-12-31T23:59:59Z",
}
prefix = b"COPYRIGHT-LICENSE-V1\x00"
# This serializes a restricted demo format; it is not a general JCS implementation.
payload = json.dumps(license_data, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")
signature = key.sign(prefix + payload)


def accepts(public, data, sig):
    try:
        public.verify(sig, data)
        return True
    except InvalidSignature:
        return False


check("original license signature accepted", accepts(pub, prefix + payload, signature))
check("changed license rights rejected", not accepts(pub, prefix + payload.replace(b'"read"', b'"edit"'), signature))
check("wrong verification key rejected", not accepts(
    ed25519.Ed25519PrivateKey.from_private_bytes(bytes(range(32))).public_key(), prefix + payload, signature))
check("changed signature rejected", not accepts(pub, prefix + payload, bytes([signature[0] ^ 1]) + signature[1:]))
check("changed work detected by signed digest", hashlib.sha256(work + b"!").hexdigest() != license_data["sha256"])

result = {
    "python": platform.python_version(), "cryptography": cryptography.__version__,
    "checks_passed": len(checks), "checks": checks,
    "toy": {"points": points, "multiples": {str(i): mul(i) for i in range(1, N + 1)},
            "QA": qa, "QB": qb, "shared": mul(7, qb), "signature_1": sig1,
            "signature_2": sig2, "recovered_nonce": k, "recovered_private_key": d},
    "license": {"payload_utf8": payload.decode(), "signature_hex": signature.hex(),
                "public_key_hex": expected_pk.hex(), "public_key_bytes": 32, "signature_bytes": len(signature)},
    "limitations": "Fixed public test keys; toy arithmetic is variable-time; not a production DRM or HPKE implementation.",
}
path = Path(__file__).with_name("experiment_results.json")
serialized = json.dumps(result, ensure_ascii=False, indent=2) + "\n"
if args.check:
    expected = json.loads(path.read_text(encoding="utf-8"))
    # Interpreter and library versions describe the run, not the numerical results.
    for field in ("python", "cryptography"):
        expected[field] = result[field]
    # Round-trip the computed point tuples to the same JSON arrays as the snapshot.
    if expected != json.loads(serialized):
        raise SystemExit("Results differ from experiment_results.json")
else:
    path.write_text(serialized, encoding="utf-8")
print(json.dumps({"checks_passed": len(checks), "python": result["python"],
                  "cryptography": result["cryptography"], "toy": result["toy"]}, ensure_ascii=False, indent=2))
