# 7.7.7.7 Release Signing & Auto-Release Setup

This directory holds the **public verification files** for **7.7.7.7** (`com.sevenvpn.app`) so every automated GitHub Actions release is signed with the exact same certificate and never causes Android signature mismatch errors.

## Tracked Public Files (Safe in Git)
- `7777-public-cert.pem` — X.509 public signing certificate
- `7777-public-cert.der` — Binary X.509 public certificate
- `7777-public-key.pem` — RSA-2048 public key (`SubjectPublicKeyInfo`)
- `7777-signature-info.txt` — SHA-1 & SHA-256 certificate fingerprints

## Private Files (Gitignored — Never Commit)
- `7777-release.jks` — Persistent PKCS12 release keystore
- `keystore.properties` — Local release signing credentials
- `7777-keystore.b64.txt` — Base64-encoded keystore for GitHub Actions

## One-Time GitHub Secrets Setup
Add these 4 secrets in **GitHub Repository → Settings → Secrets and variables → Actions** (or run `./signing/setup-github-secrets.ps1` if using `gh` CLI):

| Secret Name | Source File |
|---|---|
| `KEYSTORE_BASE64` | Contents of `signing/7777-keystore.b64.txt` |
| `KEYSTORE_PASSWORD` | `storePassword` in `signing/keystore.properties` |
| `KEY_ALIAS` | `keyAlias` in `signing/keystore.properties` (`seven7777`) |
| `KEY_PASSWORD` | `keyPassword` in `signing/keystore.properties` |

> **Important:** Back up `signing/7777-release.jks` and `signing/keystore.properties` in a safe password manager. Keeping the same keystore guarantees seamless in-place updates for all users.

## How the Auto-Release Worker Works
Workflow file: `.github/workflows/android-auto-release.yml`

- Triggers automatically on pushes to `main`/`master`, tags matching `v*`, or manual dispatch.
- Decodes `KEYSTORE_BASE64` and builds a signed Release APK & AAB (`assembleRelease`, `bundleRelease`) with a monotonic `versionCode`.
- Verifies with `apksigner` that the built APK's SHA-256 certificate matches `signing/7777-public-cert.pem`.
- Publishes a GitHub Release attaching the signed `.apk`, `.aab`, `7777-public-cert.pem`, `7777-public-key.pem`, `SHA256SUMS.txt`, and `release-manifest.json`.

