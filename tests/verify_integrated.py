"""Run with the source APK and the AASM-generated integrated APK."""
from pathlib import Path
from zipfile import ZipFile
import hashlib
import json
import re
import sys


def digest(apk, name):
    result = hashlib.sha256()
    with apk.open(name) as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            result.update(block)
    return result.digest()


def verify(original, generated):
    with ZipFile(original) as source, ZipFile(generated) as output:
        names = output.namelist()
        assert len(set(names)) == len(names)
        assert output.testzip() is None
        assert int(output.read("car-app-api.level").strip()) >= 5, "Car version handshake requires API level 5+"
        assert output.read("META-INF/androidx.car.app_app.version").strip()
        config = json.loads(output.read("assets/launcher.json"))
        assert config["integrated"] and config["package"] != config["target"]
        assert b"embedded_component=" in output.read("assets/profile.properties")
        assert output.read("assets/aasm/icon.png").startswith(bytes.fromhex("89504e47"))
        assert len(output.read("resources.arsc")) > len(source.read("resources.arsc"))
        assert any(n.startswith("res/aasm/") for n in names)
        dex = re.compile(r"classes[0-9]*[.]dex")
        assert sum(bool(dex.fullmatch(n)) for n in names) > sum(
            bool(dex.fullmatch(n)) for n in source.namelist())
        for n in source.namelist():
            if not n.endswith("/") and (dex.fullmatch(n) or n.startswith(("res/", "lib/"))):
                assert digest(source, n) == digest(output, n), n
        print(config["package"], "v", config["version"], "passed")


if __name__ == "__main__":
    verify(Path(sys.argv[1]), Path(sys.argv[2]))
