# Qure lockdown behavior and limits

| Control | Implementation | Consent / limitation |
|---|---|---|
| Selected IPv4 destination blocking | Android `VpnService` sink | User approves VPN; only entered CIDRs are dropped |
| Do Not Disturb | `NotificationManager.setInterruptionFilter` | User grants Notification Policy Access |
| Screen lock | Device Administrator API | User activates optional admin receiver |
| Wi-Fi/mobile data off | Not automated | Modern Android restricts ordinary apps |
| Bluetooth connection control | Not globally automated | Android/OEM/managed-device restrictions |
| Remote access detection | No universal detector | Android exposes no complete list of all remote sessions |
| USB data lockdown | Not globally enforced | Requires supported managed-device/OEM privileges |

No scoped-storage bypass, silent permission grant, hidden persistence, or remote lockout is included.
