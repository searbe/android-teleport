#!/usr/bin/env python3
"""Plays the agent and the phone against the real CLI and server, in a temporary store.

    python3 tests/test_cli.py

The "phone" here does what the app does: asks /latest, reads the manifest, fetches only the chunks it
lacks as byte ranges, copies the rest from the build it kept, and checks every hash.
"""
import hashlib
import json
import os
import random
import signal
import socket
import subprocess
import sys
import tempfile
import threading
import time
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TELEPORT = str(ROOT / "cli" / "teleport")


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


class Agent:
    def __init__(self, home, port):
        self.env = dict(os.environ, TELEPORT_HOME=str(home), TELEPORT_PORT=str(port))
        self.url = f"http://127.0.0.1:{port}"

    def teleport(self, *args):
        run = subprocess.run([sys.executable, TELEPORT, *args], env=self.env, capture_output=True, text=True)
        return run.returncode, run.stdout + run.stderr

    code = None     # the pairing code this "phone" sends, once it has been given one

    def get(self, path, headers=None):
        headers = dict(headers or {}, **({"X-Teleport-Code": self.code} if self.code else {}))
        with urllib.request.urlopen(urllib.request.Request(self.url + path, headers=headers), timeout=10) as r:
            return r.read()

    def post(self, path, value):
        headers = {"X-Teleport-Code": self.code} if self.code else {}
        req = urllib.request.Request(self.url + path, data=json.dumps(value).encode(), method="POST", headers=headers)
        with urllib.request.urlopen(req, timeout=10) as r:
            return json.load(r)

    def refused(self, call):
        try:
            call()
        except urllib.error.HTTPError as e:
            return e.code == 401
        return False


class Phone:
    """Keeps the builds it downloaded, as the app does."""

    def __init__(self, agent):
        self.agent = agent
        self.kept = []   # (manifest, bytes)

    def fetch(self, build):
        """Returns (the APK's bytes, bytes downloaded)."""
        manifest = json.loads(self.agent.get(f"/builds/{build['id']}/manifest"))
        have = {}
        for old, data in self.kept:
            offset = 0
            for sha, length in old["chunks"]:
                have[sha] = data[offset:offset + length]
                offset += length
        out, downloaded, offset, missing = [], 0, 0, []
        for sha, length in manifest["chunks"]:
            if sha in have:
                out.append(have[sha])
            else:
                out.append(None)
                if missing and missing[-1][1] == offset:
                    missing[-1][1] = offset + length          # join neighbours into one request
                else:
                    missing.append([offset, offset + length])
            offset += length
        fetched = {}
        for a, b in missing:
            fetched[a] = self.agent.get(f"/builds/{build['id']}/apk", {"Range": f"bytes={a}-{b - 1}"})
            assert len(fetched[a]) == b - a, "the server returned a different length than asked for"
            downloaded += b - a
        offset = 0
        for n, (sha, length) in enumerate(manifest["chunks"]):
            if out[n] is None:
                start = max(a for a in fetched if a <= offset)
                out[n] = fetched[start][offset - start:offset - start + length]
            assert hashlib.sha256(out[n]).hexdigest() == sha, f"chunk {n} doesn't match its hash"
            offset += length
        apk = b"".join(out)
        assert hashlib.sha256(apk).hexdigest() == manifest["sha256"], "the assembled APK doesn't match"
        assert len(apk) == manifest["size"]
        self.kept = (self.kept + [(manifest, apk)])[-2:]
        return apk, downloaded


def make_apk(path, rng, changed=False):
    """A zip shaped like an APK: big stored libraries, compressed code, many small resources."""
    rng.seed(1)
    libs = {f"lib/arm64-v8a/lib{n}.so": rng.randbytes(3_000_000 + n * 700_000) for n in range(4)}
    small = {f"res/layout/screen_{n}.xml": rng.randbytes(900 + n) for n in range(400)}
    dex = rng.randbytes(1_500_000)
    if changed:
        dex = rng.randbytes(1_600_000)                         # the code changed
        small["res/layout/added.xml"] = rng.randbytes(1200)    # and a file was added
    with zipfile.ZipFile(path, "w") as z:
        z.writestr(zipfile.ZipInfo("AndroidManifest.xml"), b"<manifest/>" * 50, zipfile.ZIP_DEFLATED)
        z.writestr(zipfile.ZipInfo("classes.dex"), dex, zipfile.ZIP_DEFLATED)
        for name in sorted(small):
            z.writestr(zipfile.ZipInfo(name), small[name], zipfile.ZIP_DEFLATED)
        for name, data in libs.items():
            z.writestr(zipfile.ZipInfo(name), data, zipfile.ZIP_STORED)


def main():
    tmp = Path(tempfile.mkdtemp(prefix="teleport-test-"))
    agent_home = tmp / "home"
    agent = Agent(agent_home, free_port())
    phone = Phone(agent)
    rng = random.Random()
    v1, v2 = tmp / "v1.apk", tmp / "v2.apk"
    make_apk(v1, rng)
    make_apk(v2, rng, changed=True)
    try:
        # The first push starts the server, and says the phone has never asked.
        code, out = agent.teleport(str(v1), "-m", "first", "--package", "com.example", "--version-code", "1")
        assert code == 0, out
        assert "server started" in out and "never checked in" in out, out
        print(out.strip())

        # The phone asks, and with nothing kept it downloads everything.
        build = json.loads(agent.get("/latest"))["builds"][0]
        assert build["message"] == "first" and build["package"] == "com.example"
        apk, downloaded = phone.fetch(build)
        assert apk == v1.read_bytes() and downloaded == len(apk)

        # The second push: only what changed is downloaded.
        code, out = agent.teleport(str(v2), "-m", "second", "--package", "com.example", "--version-code", "2")
        assert code == 0 and "server started" not in out and "phone last checked in" in out, out
        builds = json.loads(agent.get("/latest"))["builds"]
        assert len(builds) == 1 and builds[0]["message"] == "second", "the phone is offered only the newest build"
        apk, downloaded = phone.fetch(builds[0])
        assert apk == v2.read_bytes()
        print(f"second build: downloaded {downloaded / 1e6:.2f} MB of {len(apk) / 1e6:.2f} MB")
        assert downloaded < 2_500_000, "a changed dex and one added file should cost about the dex"

        code, out = agent.teleport("status", builds[0]["id"])
        assert "waiting: the phone hasn't fetched it yet" in out, out

        # --wait follows what the phone reports, and gives up quietly when the phone doesn't come.
        seen = set()

        def report(state, **more):
            for _ in range(100):      # wait for the build this push makes, not an earlier one
                other = [b for b in json.loads(agent.get("/latest"))["builds"]
                         if b["package"] == "com.other" and b["id"] not in seen]
                if other:
                    break
                time.sleep(0.1)
            seen.add(other[0]["id"])
            agent.post(f"/builds/{other[0]['id']}/status", {"state": "downloading", "bytes": 0, "total": 5})
            time.sleep(1)
            agent.post(f"/builds/{other[0]['id']}/status", dict(more, state=state))
        other = ("--package", "com.other", "--version-code", "1")
        code, out = agent.teleport(str(v2), "--wait", "--timeout", "1", *other)
        assert code == 0 and "hasn't finished" in out, out
        seen.add([b for b in json.loads(agent.get("/latest"))["builds"] if b["package"] == "com.other"][0]["id"])
        threading.Thread(target=report, args=("downloaded",), kwargs={"bytes": 5}).start()
        code, out = agent.teleport(str(v2), "--wait", "--timeout", "20", *other)
        assert code == 0 and "downloading:" in out and "downloaded: transferred" in out, out
        print(out.strip())
        threading.Thread(target=report, args=("held_for_budget",)).start()
        code, out = agent.teleport(str(v2), "--wait", "--timeout", "20", *other)
        assert code == 0 and "held_for_budget" in out, out
        threading.Thread(target=report, args=("failed",), kwargs={"error": "no space left"}).start()
        code, out = agent.teleport(str(v2), "--wait", "--timeout", "20", *other)
        assert code == 1 and "failed: no space left" in out, out

        # The phone says when it can't show notifications, and the agent is told.
        agent.get("/latest?notifications=0&work_mode=1")
        code, out = agent.teleport("status")
        assert "notifications are off" in out, out
        agent.get("/latest?notifications=1&work_mode=0")
        code, out = agent.teleport("status")
        assert "notifications are off" not in out and "work mode off" in out, out

        # A lower versionCode gets a warning.
        code, out = agent.teleport(str(v1), "--package", "com.example", "--version-code", "1")
        assert code == 0 and "lower than the last build" in out, out

        # Paths outside the store, and builds that don't exist, are refused.
        for path in ("/builds/../phone.json/manifest", "/builds/nope/apk", "/etc/passwd"):
            try:
                agent.get(path)
                raise AssertionError(f"{path} was served")
            except urllib.error.HTTPError as e:
                assert e.code == 404

        # Pairing. Until a phone shows the code the server answers anyone, and says so.
        code, out = agent.teleport("code")
        assert "not paired" in out, out
        shown = out.split("code ")[1].split(" ")[0]             # as printed: abcd-efgh
        assert json.loads(agent.get("/latest"))["paired"] is False
        agent.code = "wrong-one"
        assert agent.refused(lambda: agent.get("/latest"))      # a typo is refused at once, and doesn't pair
        assert "not paired" in agent.teleport("status")[1]
        agent.code = shown.upper()                              # typed with capitals and the hyphen
        assert json.loads(agent.get("/latest"))["paired"] is True
        code, out = agent.teleport("status")
        assert "paired: only a phone with the code" in out, out
        # From now on nothing is answered without it: not the list, a build, or a status.
        agent.code = None
        newest_id = [b for b in agent_home.joinpath("builds").iterdir()][0].name
        assert agent.refused(lambda: agent.get("/latest"))
        assert agent.refused(lambda: agent.get(f"/builds/{newest_id}/apk"))
        assert agent.refused(lambda: agent.post(f"/builds/{newest_id}/status", {"state": "failed"}))
        agent.code = "wrong-one"
        assert agent.refused(lambda: agent.get("/latest"))
        agent.code = shown
        agent.get(f"/builds/{newest_id}/manifest")
        # A new code unpairs: the phone has to be given it again.
        code, out = agent.teleport("code", "--new")
        assert "not paired" in out and shown not in out, out
        agent.code = None

        # Only this machine can push: nothing sent over the network adds, replaces or removes a build.
        newest = [b for b in json.loads(agent.get("/latest"))["builds"] if b["package"] == "com.example"][0]
        before = sorted(p.name for p in (agent_home / "builds").iterdir())
        for method, path in (("POST", "/builds"), ("PUT", "/builds/x/apk"), ("POST", "/builds/new/manifest"),
                             ("PUT", f"/builds/{newest['id']}/apk"), ("DELETE", f"/builds/{newest['id']}")):
            req = urllib.request.Request(agent.url + path, data=b"not an apk", method=method)
            try:
                urllib.request.urlopen(req, timeout=10)
                raise AssertionError(f"{method} {path} was accepted")
            except urllib.error.HTTPError as e:
                assert e.code in (404, 501), f"{method} {path} answered {e.code}"
        assert sorted(p.name for p in (agent_home / "builds").iterdir()) == before
        assert (agent_home / "builds" / newest["id"] / "app.apk").read_bytes() == v1.read_bytes()

        # A real APK, read with aapt2, if the app has been built.
        real = ROOT / "app/build/outputs/apk/debug/teleport-debug.apk"
        if real.exists():
            code, out = agent.teleport(str(real), "-m", "real")
            assert code == 0 and "dev.teleport.app" in out, out
            build = [b for b in json.loads(agent.get("/latest"))["builds"] if b["package"] == "dev.teleport.app"][0]
            apk, _ = Phone(agent).fetch(build)
            assert apk == real.read_bytes()
            print(out.strip().splitlines()[0])
        else:
            print("skipped: the real APK (app not built)")
        print("ok")
    finally:
        try:
            os.kill(json.loads(agent.get("/health"))["pid"], signal.SIGTERM)
        except OSError:
            pass


if __name__ == "__main__":
    main()
