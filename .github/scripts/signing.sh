#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${ORVITUBE_SIGNING_BUNDLE:?Missing permanent OrviTube signing secret}"
python3 - <<'PY'
import os,json,base64,pathlib
bundle=json.loads(os.environ['ORVITUBE_SIGNING_BUNDLE'])
path=pathlib.Path(os.environ['RUNNER_TEMP'])/'orvitube-release.p12'
path.write_bytes(base64.b64decode(bundle['keystore'],validate=True))
# All values are generated alphanumeric strings; refuse unexpected property/file injection.
for key in ['password','alias']:
    v=bundle[key]
    if not v.isalnum(): raise SystemExit('Invalid signing configuration')
    print('::add-mask::'+v)
with open('keystore.properties','w') as f:
    f.write(f'storeFile={path}\nstorePassword={bundle["password"]}\nkeyAlias={bundle["alias"]}\nkeyPassword={bundle["password"]}\n')
PY
