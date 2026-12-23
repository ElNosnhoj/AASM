"""Check generated standalone and integrated wrappers with Android SDK aapt2."""
from hashlib import sha256
import json
from pathlib import Path
import subprocess
import sys
from zipfile import ZipFile


def check(aapt2, apk):
    with ZipFile(apk) as archive:
        config = json.loads(archive.read("assets/launcher.json"))
        pkg = config["package"]
        suffix = sha256(pkg.encode()).hexdigest()[:24]
        service = "com.mag.anyauto.car.DirectService_" + suffix
        manifest = subprocess.check_output(
            [aapt2, "dump", "xmltree", apk, "--file", "AndroidManifest.xml"]
        ).decode()
        if not config["direct"]:
            assert "com.mag.anyauto.car.AnyAutoService" in manifest
            assert "com.mag.anyauto.car.DirectService" not in manifest
            return
        assert service in manifest
        descriptor = ("L" + service.replace(".", "/")).encode()
        dex = archive.read("classes.dex" if not config["integrated"] else
                           max((n for n in archive.namelist() if n.startswith("classes")
                                and n.endswith(".dex") and n[7:-4].isdigit()),
                               key=lambda n: int(n[7:-4])))
        assert descriptor + b";" in dex and descriptor + b"$Host;" in dex
        assert b"Lcom/mag/anyauto/car/DirectService_000000000000000000000000" not in dex
        print(pkg, service)


if __name__ == "__main__":
    for apk in sys.argv[2:]:
        check(sys.argv[1], Path(apk))
