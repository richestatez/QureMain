# Sentinel Android VPN filtering (v1.2.0)

## What this implementation does

- Uses Android's `VpnService` API and the system VPN-consent screen.
- Requires the user to enter one or more IPv4 CIDR destination ranges and explicitly approve VPN access.
- Adds only those ranges as VPN routes. Packets routed to those selected destinations are read from the local TUN interface and discarded.
- Leaves destinations outside the selected routes on Android's normal network path. Google sign-in and the existing Firebase authentication code are unchanged.
- Records start, stop, failure, and consent-denial events in the existing encrypted app-private audit log.
- Shows an ongoing notification while the VPN service is active and provides an in-app stop control.

## Important limitations

This is destination-IP/CIDR filtering, **not TCP/UDP port filtering** and not a full-tunnel VPN. It does not inspect individual transport ports, forward traffic to a VPN server, or close listening sockets on Android. Android's VPN API cannot provide a reliable port firewall by merely routing all traffic into a local sink; doing that would blackhole all network access. A future port-aware firewall needs a properly implemented packet engine and a deliberate forwarding strategy, plus explicit user consent and testing.

The first version accepts IPv4 only and rejects routes broader than `/8`; `/0` is explicitly disallowed. Choose ranges carefully: blocking a destination range can make services hosted there unreachable. Android VPN consent is separate from Google/Firebase sign-in. The app does not silently grant or bypass that consent.

## Build

From this directory:

```bash
gradle --version
./build/build-apk.sh
```

Firebase sign-in still requires the owner's `app/google-services.json`, the matching Firebase Android app registration, and signing fingerprints. No Firebase configuration or credentials are bundled in this source archive.

## Android platform behavior

- Minimum SDK: 26.
- Target SDK: 35.
- VPN service is non-exported and protected by `BIND_VPN_SERVICE`.
- Foreground-service notification is displayed while filtering is active.
- User can stop the service in Sentinel or revoke VPN permission in Android settings.

## Dual egress and port policy additions

See `FIREWALL_EGRESS_DESIGN.md` and `app/src/main/java/com/sentinel/security/firewall/`.
These add the IPv4 TCP/UDP destination-port classifier and direct/Cloud egress policy model.
They are policy primitives, not a complete forwarding engine. The current VPN service still
only drops selected IPv4 CIDRs. Do not enable full-tunnel or advertise port-level protection
until audited TUN-to-socket and Cloud gateway adapters are implemented and tested.
