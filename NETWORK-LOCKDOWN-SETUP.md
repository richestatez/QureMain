# Sentinel: Google sign-in and Cloud deployment package

## Included
- `backend/`: FastAPI service with Firebase ID-token validation.
- `cloud/deploy-sentinel.sh`: provisions cloud infrastructure and deploys to Cloud Run.
- `cloud/GOOGLE_CLOUD_ADMIN_AUTHORIZATION.md`: safe project-scoped administration plan.
- `android/`: Android Google Credential Manager + Firebase Authentication integration.

## A. Prepare Firebase / Google Sign-In
1. Use an existing Google account and an existing Google Cloud project with billing enabled.
2. Add Firebase to that same project in Firebase Console.
3. In Firebase Authentication, enable Google under Sign-in providers.
4. Register Android package `com.sentinel.security`.
5. Add the app's signing-certificate SHA-1 and SHA-256 fingerprints.
6. Download `google-services.json` and place it in `android/app/`.
7. Open `android/` in Android Studio and sync Gradle.

The Android code uses Credential Manager to let Google handle account selection,
then exchanges the Google ID token with Firebase Authentication. Sentinel's API
accepts a Firebase ID token, not a Google password or raw Google account token.

## B. Deploy the backend
From the package root:

```bash
gcloud auth login
gcloud auth application-default login
PROJECT_ID="your-project-id" \
BUCKET_NAME="globally-unique-sentinel-bucket" \
REGION="us-central1" \
./cloud/deploy-sentinel.sh
```

The script asks you to type the project ID before making changes. It enables
required APIs, creates a runtime service account, private storage bucket, KMS
key, Pub/Sub topic, assigns runtime permissions, builds the backend, and deploys
Cloud Run. The backend uses Firebase Admin SDK to verify Firebase ID tokens.
`/v1/events`, `/v1/backups`, and `/v1/me` require a valid Firebase token.

## C. Cloud Administration
The default design is **one selected project at a time**, with each project
connected individually. The admin OAuth flow is deliberately not represented as
complete: Google Sign-In and Google Cloud delegated administration are separate
authorizations. See `cloud/GOOGLE_CLOUD_ADMIN_AUTHORIZATION.md`.

## Important limitations before production
- The package does not create Google/Firebase accounts, enable provider settings,
  configure OAuth consent screens, register signing fingerprints, or compile APK.
- The backend's encrypted records are stored with per-record AES-256-GCM data
  keys wrapped by Cloud KMS. A restore/decryption endpoint and user-facing backup
  restore flow still need implementation and testing.
- Add Firebase App Check, rate limiting, abuse monitoring, retention/deletion
  controls, budget alerts, and tested recovery before real production data.
- Cloud Run is publicly invokable for mobile reachability; protected data routes
  still verify Firebase ID tokens. Add App Check and edge protections before
  production.
- No Google passwords, service-account private keys, or OAuth client secrets
  belong in the Android APK.

## D. SSH hardening with retained administration

After identifying the Compute Engine VMs that are specifically Sentinel-managed,
apply the `sentinel-managed` network tag only to those VMs. Then run:

```bash
PROJECT_ID="your-project-id" NETWORK="default" ./cloud/harden-ssh.sh
```

The script blocks public TCP SSH for tagged VMs and permits SSH only from the
Google IAP TCP-forwarding range. It enables OS Login on tagged VMs. It does not
stop `sshd`, because IAP SSH still requires the SSH daemon. Grant only the
required IAP tunnel and OS Login IAM roles, and test IAP access before changing
or removing any existing recovery path. HTTPS is not changed.

## E. In-app audit journal

The Android app now records sign-in and sign-out events in an app-private,
no-backup file. Each journal line is encrypted with an Android Keystore AES-256-GCM
key and shown in a read-only in-app history. The UI exposes no edit, delete, or
export operation. This local journal is not a complete record of commands run
through a remote shell, and clearing app data or uninstalling the app removes it.
Google Cloud may independently retain provider-side IAM/IAP audit records;
Sentinel cannot disable or erase Google's provider records. Do not represent
this app-local journal as tamper-proof against a device owner or root access.

## Network lockdown

See `NETWORK-LOCKDOWN.md` and `cloud/lockdown-network.sh` for scoped Compute Engine ingress lockdown that preserves IAP SSH administration. This does not deploy automatically and does not alter Cloud Run. Android-wide filtering requires a separately authorized VPN service; see the same document.
