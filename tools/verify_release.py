"""Check the identity, signature and upgrade path of an APK using Android build tools."""
from pathlib import Path
import argparse
import os
import re
import shutil
import subprocess

APP_ID = 'com.mehrshadmatinfar.persianpoem.reader'
CERT = '068b3b2215f6b6a4bcd337323d7fd2b1339f96020c6827e157ebd4cd0aa7805e'


def run(tool, *args):
    path = shutil.which(tool)
    if not path:
        sdk = os.environ.get('ANDROID_HOME') or os.environ['ANDROID_SDK_ROOT']
        suffix = { 'aapt': '.exe', 'apksigner': '.bat' }[tool] if os.name=='nt' else ''
        path = str(Path(sdk) / 'build-tools' / '36.0.0' / (tool + suffix))
    return subprocess.check_output([path, *args], encoding='utf-8', errors='replace')


def check(path, current=True):
    info = run('aapt', 'dump', 'badging', path)
    signature = run('apksigner', 'verify', '--print-certs', path)
    package = re.search(r"package: name='([^']+)' versionCode='([0-9]+)'", info)
    if not package or package[1] != APP_ID or 'application-debuggable' in info:
        raise SystemExit('Wrong application ID or debuggable APK')
    if current and not re.search(r"targetSdkVersion:'37'", info):
        raise SystemExit('Expected Android target SDK 37')
    certs = re.findall(r'certificate SHA-256 digest: (\w+)', signature)
    if certs != [CERT]:
        raise SystemExit('Unexpected signing certificate')
    return int(package[2])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    parser.add_argument('--previous', type=Path)
    args = parser.parse_args()
    code = check(args.apk)
    if args.previous and check(args.previous, current=False) >= code:
        raise SystemExit('Increase versionCode before releasing an update')
    print('Signature verified', APP_ID, code)
