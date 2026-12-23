#!/usr/bin/env bash
# Sentinel ingress lockdown for explicitly tagged Compute Engine VMs.
# Keeps SSH administration through Google Cloud IAP; does not alter egress,
# Cloud Run, GKE, load balancers, or untagged instances.
set -Eeuo pipefail
: "${PROJECT_ID:?Set PROJECT_ID}"
NETWORK="${NETWORK:-default}"
TAG="${SENTINEL_VM_TAG:-sentinel-managed}"
ALLOW_RULE="${IAP_ALLOW_RULE:-sentinel-iap-ssh-allow}"
DENY_RULE="${DENY_RULE:-sentinel-deny-all-ingress}"
REGION="${REGION:-us-central1}"
LOG_FILE="${LOG_FILE:-sentinel-network-lockdown.log}"
command -v gcloud >/dev/null || { echo 'Install Google Cloud CLI first.' >&2; exit 1; }

printf 'Sentinel network lockdown\nProject: %s\nNetwork: %s\nTarget tag: %s\n' "$PROJECT_ID" "$NETWORK" "$TAG"
echo 'Scope: Compute Engine VMs carrying this network tag only.'
echo 'Ingress policy: allow SSH only through IAP; deny all other ingress.'
echo 'Egress policy: unchanged. Cloud Run/GKE/load balancers: unchanged.'
echo
echo 'Current ingress rules (review priorities below 900 carefully):'
gcloud compute firewall-rules list --project="$PROJECT_ID" \
  --filter="network:$NETWORK AND direction=INGRESS" \
  --format='table(name,priority,disabled,sourceRanges.list():label=SOURCE_RANGES,allowed[].map().firewall_rule().list():label=ALLOWED,denied[].map().firewall_rule().list():label=DENIED,targetTags.list():label=TARGET_TAGS)'
echo
echo 'Target instances:'
gcloud compute instances list --project="$PROJECT_ID" \
  --filter="tags.items=$TAG" --format='table(name,zone,status,tags.items)'
read -r -p 'Type LOCKDOWN-SENTINEL-INGRESS to apply: ' CONFIRM
[[ "$CONFIRM" == 'LOCKDOWN-SENTINEL-INGRESS' ]] || { echo 'Cancelled; no changes made.'; exit 0; }

gcloud services enable compute.googleapis.com iap.googleapis.com --project="$PROJECT_ID"

# IAP TCP forwarding is the sole explicit ingress exception created here.
if ! gcloud compute firewall-rules describe "$ALLOW_RULE" --project="$PROJECT_ID" >/dev/null 2>&1; then
  gcloud compute firewall-rules create "$ALLOW_RULE" \
    --project="$PROJECT_ID" --network="$NETWORK" --direction=INGRESS \
    --priority=700 --action=ALLOW --rules=tcp:22 \
    --source-ranges=35.235.240.0/20 --target-tags="$TAG" \
    --description='Sentinel: SSH administration through Google Cloud IAP only'
else
  echo "Existing $ALLOW_RULE found; leaving it unchanged. Verify it allows only tcp:22 from 35.235.240.0/20 for $TAG."
fi

# Deny all remaining ingress to tagged VMs. Higher-priority (numerically lower)
# existing allow rules may override this; inspect the rules printed above.
if ! gcloud compute firewall-rules describe "$DENY_RULE" --project="$PROJECT_ID" >/dev/null 2>&1; then
  gcloud compute firewall-rules create "$DENY_RULE" \
    --project="$PROJECT_ID" --network="$NETWORK" --direction=INGRESS \
    --priority=900 --action=DENY --rules=all \
    --source-ranges=0.0.0.0/0,::/0 --target-tags="$TAG" \
    --description='Sentinel: deny all ingress except higher-priority approved rules such as IAP SSH'
else
  echo "Existing $DENY_RULE found; leaving it unchanged. Inspect it before relying on this policy."
fi

# Provider audit logs remain authoritative; this local record contains no credentials.
printf '%s project=%s network=%s tag=%s action=ingress_lockdown_requested\n' \
  "$(date -u +%FT%TZ)" "$PROJECT_ID" "$NETWORK" "$TAG" | tee -a "$LOG_FILE"
echo
echo 'Rule state after operation:'
gcloud compute firewall-rules describe "$ALLOW_RULE" --project="$PROJECT_ID" \
  --format='yaml(name,priority,direction,allowed,sourceRanges,targetTags,disabled)' || true
gcloud compute firewall-rules describe "$DENY_RULE" --project="$PROJECT_ID" \
  --format='yaml(name,priority,direction,denied,sourceRanges,targetTags,disabled)' || true
cat <<'OUT'

Review required before treating lockdown as complete:
- A pre-existing ingress ALLOW rule with priority numerically below 900 can override the deny.
- Test IAP administration in a second session before ending any existing admin session.
- This script does not close listeners inside guest operating systems; it blocks network ingress at the VPC firewall.
- This script does not modify egress or serverless services. Cloud Run has a separate ingress/IAM configuration.
- Google Cloud provider audit logs remain outside Sentinel's control.
OUT
