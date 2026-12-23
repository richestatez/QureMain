# Sentinel unified network lockdown

## Google Cloud Compute Engine

`cloud/lockdown-network.sh` applies an ingress policy only to Compute Engine VMs carrying the `sentinel-managed` network tag (override with `SENTINEL_VM_TAG`). It creates an IAP-only TCP/22 ingress exception and a deny-all-ingress rule. It does not change egress, Cloud Run, GKE, load balancers, or untagged resources.

Run from the package root after selecting the intended project and network:

```bash
PROJECT_ID=your-existing-project NETWORK=default ./cloud/lockdown-network.sh
```

The script prints current rules and target instances, then requires an exact confirmation phrase. Review all pre-existing ingress ALLOW rules: a rule with a numerically lower priority than 900 can override the deny. Verify IAP/OS Login permissions and establish a second IAP session before closing an existing administration session. The script does not stop `sshd`; IAP SSH requires it. Provider-side Cloud Audit Logs are independent of Sentinel's local audit log.

**Not included:** Cloud Run ingress changes. The existing Sentinel API is a mobile-facing Cloud Run service and uses Firebase ID-token verification at the application layer. Restricting its ingress to internal-only would break direct mobile access unless a suitable authenticated gateway/proxy is introduced first. Do not apply VM firewall assumptions to Cloud Run.

## Android device

An ordinary Android application cannot enumerate and close every system listening socket or directly edit the OS firewall. Device-wide traffic filtering requires a user-approved `VpnService` (with a foreground notification and explicit VPN consent), or OEM/device-owner capabilities on a managed device. A VPN must forward allowed traffic correctly; a blackhole tunnel would disconnect Google sign-in, Firebase, and normal connectivity. Therefore this source package does **not** claim that Android port lockdown is active. Android VPN enforcement remains a separate implementation and on-device consent/validation step.

## Security behavior

- Default goal: deny unsolicited inbound exposure and allow only explicitly authorized administration.
- Keep authorized administration via Google Cloud IAP for tagged VMs.
- Do not disable all egress by default; that would prevent updates, authentication, monitoring, and backend communication.
- No passwords, OAuth tokens, or service-account keys are written to the local lockdown log.
