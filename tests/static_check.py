from pathlib import Path
import xml.etree.ElementTree as ET
import zipfile,hashlib
root=Path(__file__).resolve().parents[1]
a=root/'app/src/main'
ns='{http://schemas.android.com/apk/res/android}'
manifest=ET.parse(a/'AndroidManifest.xml').getroot()
perms={p.get(ns+'name') for p in manifest.findall('uses-permission')}
assert perms=={'android.permission.INTERNET','android.permission.REQUEST_INSTALL_PACKAGES'}
provider=manifest.find('application/provider')
assert provider.get(ns+'exported')=='false'
assert provider.get(ns+'grantUriPermissions')=='true'
assert manifest.get('package')=='com.waxy.manager'
blob=(a/'assets/waxy-automation.apk').read_bytes()
assert hashlib.sha256(blob).hexdigest()=='231d642d256194acc390fa10fc140b9c1b35d6bd757ceaa8d1f9961855df13ba'
apk=root/'build/Waxy-Manager-v0.1.1-alpha.apk'
with zipfile.ZipFile(apk) as z:
    assert z.read('assets/waxy-automation.apk')==blob
    assert b'WaxyManager' in z.read('classes.dex')
    assert z.testzip() is None
print('Manifest, minimal permissions, embedded APK checksum and ZIP structure: OK')
