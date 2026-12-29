# Persistent Android APK signing

The Actions workflow still builds `app-debug.apk`, uploads it as the
`posepilot-debug-apk` artifact, and optionally attaches it to the selected
release. It re-signs that APK with the persistent `upload` key after the build,
including when building a release tag. Local debug builds keep using the normal
Android debug key. The application ID is unchanged.

## Create the key on Android

Use Termux and its matching Termux:API add-on from the same trusted source.
In Termux, install the tools and generate the key. `keytool` prompts for the
keystore password without putting it in the command history; for PKCS12 the key
password is the same password.

```sh
pkg update
pkg install openjdk-17 coreutils termux-api
mkdir -p "$HOME/.posepilot"
chmod 700 "$HOME/.posepilot"
keytool -genkeypair -v \
  -keystore "$HOME/.posepilot/posepilot-upload.p12" \
  -storetype PKCS12 \
  -alias upload \
  -keyalg RSA \
  -keysize 4096 \
  -sigalg SHA256withRSA \
  -validity 10000 \
  -dname "CN=PosePilot Android Signing"
chmod 600 "$HOME/.posepilot/posepilot-upload.p12"
```

Keep the keystore and password backed up somewhere private. Never commit or
send them in chat. Copy the base64-encoded keystore to the phone clipboard
without printing it:

```sh
base64 "$HOME/.posepilot/posepilot-upload.p12" | tr -d '\n' | termux-clipboard-set
```

Get the certificate fingerprint. Enter the same keystore password when
prompted; the output is a public certificate digest, not a private key:

```sh
keytool -exportcert \
  -alias upload \
  -keystore "$HOME/.posepilot/posepilot-upload.p12" \
  -storetype PKCS12 |
  sha256sum | cut -d' ' -f1
```

## Configure GitHub

On GitHub in a mobile browser, open **Posepilot-AI → Settings → Secrets and
variables → Actions**. Under **Repository secrets**, add:

| Secret name | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Paste the clipboard value from the base64 command |
| `ANDROID_KEYSTORE_PASSWORD` | The password entered during key generation |
| `ANDROID_KEY_PASSWORD` | The same password (PKCS12 key password) |

Under **Repository variables**, add `ANDROID_SIGNING_CERT_SHA256` with the
64-character lowercase hex digest printed by the fingerprint command. Do not
include spaces or colons. This public fingerprint is pinned so a changed or
mistaken keystore fails the build instead of silently signing with another key.

After these are saved, run **Actions → Build and publish APK → Run workflow**.
The workflow fails early with an explicit message if any required setting is
missing or does not match. Its final signing check compares the built APK's
certificate to the pinned fingerprint.
Clear the clipboard after saving the base64 secret (`printf '' |
termux-clipboard-set`).

## First-install transition

Past Actions builds generated a new debug key on each runner and did not retain
the private key. Those APKs cannot be updated in place with the new permanent
key. Before installing the first APK signed with the permanent key, export any
photos you need, uninstall the old PosePilot, then install the new APK. Android
will preserve app data on later updates signed by this same key when the
incoming APK has a higher `versionCode`.
