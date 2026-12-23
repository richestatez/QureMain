# Sentinel dual-egress firewall design

Sentinel is configured to support **both** local/direct egress and a Google Cloud gateway.
The policy layer exposes four modes:

- `DIRECT_ONLY`: use the Android device's underlying network.
- `CLOUD_ONLY`: send permitted traffic through the configured Cloud gateway; block when it is unavailable.
- `DIRECT_WITH_CLOUD_FALLBACK`: prefer the healthy Cloud gateway, otherwise use direct egress.
- `CLOUD_WITH_DIRECT_FALLBACK`: prefer Cloud and use direct egress only when the gateway is unavailable.

The initial default in the policy model is `DIRECT_WITH_CLOUD_FALLBACK`. The operator must
explicitly choose a mode before enabling a full-tunnel deployment. Cloud gateway credentials
must be short-lived and scoped to the authenticated Sentinel device/account; never embed service
account keys in the APK.

## Important implementation boundary

The current `NetworkFilterVpnService` in this source archive is a **selected-IPv4-CIDR dropper**.
It is not a full-tunnel firewall and must not be represented as one. The new `firewall` package
adds a bounds-checked IPv4 TCP/UDP destination-port classifier, allow/deny policy model, and
dual-egress selection policy. It does not yet supply the TCP/UDP user-space network stack,
DNS proxy, TLS tunnel transport, Cloud gateway server, IPv6 classifier, or TUN-to-socket
forwarding adapters. Those are required before enabling full port filtering and dual egress.

## Required forwarding adapters before production

1. A maintained TUN-to-socket implementation (or equivalent audited user-space TCP/IP stack)
   must consume packets and create real TCP/UDP flows. Do not implement TCP by simply writing
   packets to ordinary sockets; TCP sequence numbers, retransmission, MTU, ICMP, and connection
   state require a complete stack.
2. The adapter must invoke `Ipv4PacketClassifier` and `FirewallPolicy.permits` before opening
   an outbound flow. Unknown/malformed packets are rejected; fragments require safe handling.
3. Direct adapter: protect its outbound sockets with `VpnService.protect()` to prevent routing
   them back into the TUN interface, then bind/use Android's selected underlying network.
4. Cloud adapter: encapsulate permitted flows through an authenticated encrypted tunnel to a
   separately deployed Cloud gateway. Verify gateway identity and authorization; use no static
   APK secrets.
5. Health checks and fallback must be explicit and audited. `CLOUD_ONLY` fails closed; fallback
   modes may change the egress path and must log the change.
6. Route IPv4 and IPv6 intentionally. Until IPv6 forwarding/filtering is implemented, do not
   claim IPv6 protection; either exclude IPv6 with a clearly disclosed limitation or block it
   without causing silent leaks. DNS must follow the selected egress policy.

## Cloud deployment boundary

The existing Google Cloud deployment scripts provision the Sentinel backend, but that backend
is not automatically a packet gateway. A separate gateway service, network topology, firewall
rules, TLS identity, device authorization, capacity controls, and operational monitoring must be
implemented and deployed before `CLOUD_ONLY` can work. Do not close the only management path;
retain a restricted, authenticated administrative channel and audit changes.

## Validation checklist

- Unit-test malformed packets, IPv4 options, TCP/UDP ports, fragments, and rule precedence.
- Integration-test TUN forwarding on supported Android versions and physical devices.
- Verify direct and Cloud paths independently, then test outage/fallback behavior.
- Verify no DNS, IPv6, or reconnect leak when the VPN or gateway stops.
- Test emergency calling and device recovery before enabling always-on/lockdown VPN.
- Run Gradle build, Android lint, dependency/security review, and end-to-end tests before APK release.
