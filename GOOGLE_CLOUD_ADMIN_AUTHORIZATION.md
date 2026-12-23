# Sentinel Google Cloud administration authorization

## Safe default: one project at a time

Sentinel's Cloud Administration feature is designed to connect to **one Google
Cloud project selected by the user**, with additional projects connected
individually. It does not request organization-wide or all-project access.

## Important distinction

Google Sign-In authenticates a person to Sentinel. It does **not** itself grant
the app Google Cloud administrator rights. Google Cloud IAM remains the
authority that determines what the signed-in user or Sentinel's backend can do.

For a future delegated administration module:

1. Use Google's OAuth 2.0 authorization-code flow with PKCE for Android, or a
   backend-managed web OAuth flow with a registered redirect URI.
2. Request the Cloud Platform OAuth scope only when the user explicitly opens
   Cloud Administration and consents. Avoid asking for it during ordinary
   Sentinel sign-in.
3. Show the selected project ID and a plain-language list of requested actions.
4. Use Google Cloud IAM roles/custom roles scoped to that project. Start with
   read-only roles; ask for separate approval before enabling deployment,
   storage, KMS, logging, monitoring, or IAM changes.
5. Keep refresh tokens on the backend in Secret Manager or KMS-encrypted
   storage. Never embed OAuth client secrets or service-account keys in the APK.
6. Do not grant `roles/owner`, organization admin, or broad project IAM
   administration by default. IAM policy editing is especially sensitive and
   should be a separate, optional permission.
7. Provide disconnect/revoke controls and delete stored credentials when the
   user disconnects. Audit each administrative operation.

## What this package currently implements

- Firebase Google sign-in helper for Android.
- Firebase ID-token verification on Sentinel API endpoints.
- Cloud Run backend deployment.
- Cloud Storage, Cloud KMS, Cloud Logging, Monitoring and Pub/Sub provisioning.

## What is not yet enabled

This package does not yet contain a working delegated Google Cloud OAuth
authorization-code callback, token vault, project picker, or Cloud Resource
Manager/IAM administration endpoints. Those require an OAuth web client ID,
client secret held only on the backend, verified redirect URI, OAuth consent
screen configuration, and explicit IAM permissions in the user's project.
Do not treat Firebase sign-in as that delegated authorization.

Google Cloud project-owner/admin consent is required to configure OAuth and
grant the service account or user the roles it needs. The deployment script
does not silently change the user's personal IAM privileges.
