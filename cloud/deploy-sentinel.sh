#!/usr/bin/env bash
set -Eeuo pipefail

usage() {
  cat <<'EOF'
Usage:
  PROJECT_ID=... BUCKET_NAME=... ./cloud/deploy-sentinel.sh

Optional:
  REGION=us-central1 SERVICE=sentinel-api
  KEYRING=sentinel-keyring KMS_KEY=sentinel-data-key
  SERVICE_ACCOUNT=sentinel-backend TOPIC=sentinel-security-events
  ASSISTANT_API_BASE_URL=https://provider.example/v1 ASSISTANT_MODEL=...
  ASSISTANT_API_KEY_SECRET=existing-secret-name

Requires an existing billed Google Cloud project and Firebase enabled on that
same project. This script creates infrastructure and deploys the backend.
It does not create a Google account, Firebase project, OAuth consent screen,
OAuth client, or enable the Google sign-in provider.
EOF
}
[[ "${1:-}" == "--help" || "${1:-}" == "-h" ]] && { usage; exit 0; }

: "${PROJECT_ID:?Set PROJECT_ID}"
: "${BUCKET_NAME:?Set a globally unique BUCKET_NAME}"
REGION="${REGION:-us-central1}"
SERVICE="${SERVICE:-sentinel-api}"
KEYRING="${KEYRING:-sentinel-keyring}"
KMS_KEY="${KMS_KEY:-sentinel-data-key}"
SERVICE_ACCOUNT="${SERVICE_ACCOUNT:-sentinel-backend}"
TOPIC="${TOPIC:-sentinel-security-events}"
ASSISTANT_API_BASE_URL="${ASSISTANT_API_BASE_URL:-}"
ASSISTANT_MODEL="${ASSISTANT_MODEL:-}"
ASSISTANT_API_KEY_SECRET="${ASSISTANT_API_KEY_SECRET:-}"

command -v gcloud >/dev/null 2>&1 || { echo "Install Google Cloud CLI first." >&2; exit 1; }
command -v python3 >/dev/null 2>&1 || { echo "python3 is required for portable timestamp calculation." >&2; exit 1; }
[[ -f backend/Dockerfile && -f backend/main.py ]] || { echo "Run from package root; backend/ is missing." >&2; exit 1; }

echo "This provisions Google Cloud resources and deploys Sentinel in: ${PROJECT_ID}"
read -r -p "Type the project ID to confirm: " CONFIRM
[[ "$CONFIRM" == "$PROJECT_ID" ]] || { echo "Confirmation mismatch; exiting."; exit 1; }

gcloud config set project "$PROJECT_ID" >/dev/null
gcloud services enable \
  run.googleapis.com artifactregistry.googleapis.com cloudkms.googleapis.com \
  storage.googleapis.com logging.googleapis.com monitoring.googleapis.com \
  pubsub.googleapis.com secretmanager.googleapis.com cloudbuild.googleapis.com \
  --project="$PROJECT_ID"

SA="${SERVICE_ACCOUNT}@${PROJECT_ID}.iam.gserviceaccount.com"
gcloud iam service-accounts describe "$SA" --project="$PROJECT_ID" >/dev/null 2>&1 || \
  gcloud iam service-accounts create "$SERVICE_ACCOUNT" \
    --display-name="Sentinel backend runtime" --project="$PROJECT_ID"

gcloud storage buckets describe "gs://${BUCKET_NAME}" --project="$PROJECT_ID" >/dev/null 2>&1 || \
  gcloud storage buckets create "gs://${BUCKET_NAME}" --project="$PROJECT_ID" \
    --location="$REGION" --uniform-bucket-level-access --public-access-prevention
gcloud storage buckets update "gs://${BUCKET_NAME}" \
  --uniform-bucket-level-access --public-access-prevention

gcloud kms keyrings describe "$KEYRING" --location="$REGION" --project="$PROJECT_ID" >/dev/null 2>&1 || \
  gcloud kms keyrings create "$KEYRING" --location="$REGION" --project="$PROJECT_ID"

NEXT_ROTATION="$(python3 -c 'from datetime import datetime, timedelta, timezone; print((datetime.now(timezone.utc)+timedelta(days=90)).strftime("%Y-%m-%dT%H:%M:%SZ"))')"
gcloud kms keys describe "$KMS_KEY" --keyring="$KEYRING" --location="$REGION" --project="$PROJECT_ID" >/dev/null 2>&1 || \
  gcloud kms keys create "$KMS_KEY" --keyring="$KEYRING" --location="$REGION" \
    --purpose=encryption --rotation-period=90d --next-rotation-time="$NEXT_ROTATION" \
    --project="$PROJECT_ID"

KEY_NAME="projects/${PROJECT_ID}/locations/${REGION}/keyRings/${KEYRING}/cryptoKeys/${KMS_KEY}"
gcloud kms keys add-iam-policy-binding "$KMS_KEY" --keyring="$KEYRING" --location="$REGION" \
  --member="serviceAccount:${SA}" --role="roles/cloudkms.cryptoKeyEncrypterDecrypter" \
  --project="$PROJECT_ID"
gcloud storage buckets update "gs://${BUCKET_NAME}" --default-encryption-key="$KEY_NAME"
gcloud storage buckets add-iam-policy-binding "gs://${BUCKET_NAME}" \
  --member="serviceAccount:${SA}" --role="roles/storage.objectCreator" --project="$PROJECT_ID"

gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="serviceAccount:${SA}" \
  --role="roles/logging.logWriter" --quiet >/dev/null
gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="serviceAccount:${SA}" \
  --role="roles/monitoring.metricWriter" --quiet >/dev/null

gcloud pubsub topics describe "$TOPIC" --project="$PROJECT_ID" >/dev/null 2>&1 || \
  gcloud pubsub topics create "$TOPIC" --project="$PROJECT_ID"
gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="serviceAccount:${SA}" \
  --role="roles/pubsub.publisher" --quiet >/dev/null

echo "Deploying Cloud Run. Public invocation is needed for mobile clients; protected API"
echo "routes still require a valid Firebase ID token. Add App Check and rate limiting."
RUN_ENV_VARS="GOOGLE_CLOUD_PROJECT=${PROJECT_ID},SENTINEL_BUCKET=${BUCKET_NAME},SENTINEL_KMS_KEY_NAME=${KEY_NAME},SENTINEL_EVENTS_TOPIC=projects/${PROJECT_ID}/topics/${TOPIC}"
RUN_ARGS=(--set-env-vars "$RUN_ENV_VARS")
if [[ -n "$ASSISTANT_API_BASE_URL" || -n "$ASSISTANT_MODEL" || -n "$ASSISTANT_API_KEY_SECRET" ]]; then
  : "${ASSISTANT_API_BASE_URL:?Set ASSISTANT_API_BASE_URL to an HTTPS OpenAI-compatible API base URL, including /v1}"
  : "${ASSISTANT_MODEL:?Set ASSISTANT_MODEL}"
  : "${ASSISTANT_API_KEY_SECRET:?Set ASSISTANT_API_KEY_SECRET to an existing Secret Manager secret name}"
  [[ "$ASSISTANT_API_BASE_URL" == https://* ]] || { echo "ASSISTANT_API_BASE_URL must use HTTPS." >&2; exit 1; }
  gcloud secrets add-iam-policy-binding "$ASSISTANT_API_KEY_SECRET" \
    --member="serviceAccount:${SA}" --role="roles/secretmanager.secretAccessor" \
    --project="$PROJECT_ID" --quiet >/dev/null
  RUN_ENV_VARS="${RUN_ENV_VARS},ASSISTANT_API_BASE_URL=${ASSISTANT_API_BASE_URL},ASSISTANT_MODEL=${ASSISTANT_MODEL}"
  RUN_ARGS=(--set-env-vars "$RUN_ENV_VARS" --update-secrets "ASSISTANT_API_KEY=${ASSISTANT_API_KEY_SECRET}:latest")
fi
gcloud run deploy "$SERVICE" \
  --source backend \
  --region "$REGION" \
  --project "$PROJECT_ID" \
  --service-account "$SA" \
  "${RUN_ARGS[@]}" \
  --memory 512Mi --cpu 1 --timeout 60 --concurrency 40 --max-instances 5 \
  --ingress all --allow-unauthenticated

URL="$(gcloud run services describe "$SERVICE" --region "$REGION" --project "$PROJECT_ID" --format='value(status.url)')"
echo
echo "Sentinel backend deployed: ${URL}"
echo "Health check: curl ${URL}/healthz"
echo "Build the Android app with: ./gradlew assembleDebug -PQURE_ASSISTANT_BACKEND_URL=${URL}"
echo "Next: complete Firebase Google-provider setup and register Android SHA-1/SHA-256."
