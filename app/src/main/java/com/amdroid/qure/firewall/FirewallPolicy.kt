package com.amdroid.qure.firewall

/** Egress choices exposed by Qure. CLOUD_ONLY fails closed if the gateway is unavailable. */
enum class EgressMode { DIRECT_ONLY, CLOUD_ONLY, DIRECT_WITH_CLOUD_FALLBACK, CLOUD_WITH_DIRECT_FALLBACK }
enum class EgressPath { DIRECT, CLOUD_GATEWAY, BLOCK }
enum class TransportProtocol { TCP, UDP, OTHER }

data class PortRule(
    val protocol: TransportProtocol,
    val firstPort: Int,
    val lastPort: Int = firstPort,
    val allow: Boolean
) {
    init { require(firstPort in 1..65535 && lastPort in firstPort..65535) }
}

data class FirewallPolicy(
    val defaultAllow: Boolean = false,
    val portRules: List<PortRule> = emptyList(),
    val egressMode: EgressMode = EgressMode.DIRECT_WITH_CLOUD_FALLBACK,
    val cloudGatewayConfigured: Boolean = false
) {
    /** Explicitly chooses an egress; a cloud path is never silently assumed to exist. */
    fun chooseEgress(cloudHealthy: Boolean): EgressPath = when (egressMode) {
        EgressMode.DIRECT_ONLY -> EgressPath.DIRECT
        EgressMode.CLOUD_ONLY -> if (cloudGatewayConfigured && cloudHealthy) EgressPath.CLOUD_GATEWAY else EgressPath.BLOCK
        EgressMode.DIRECT_WITH_CLOUD_FALLBACK -> if (cloudGatewayConfigured && cloudHealthy) EgressPath.CLOUD_GATEWAY else EgressPath.DIRECT
        EgressMode.CLOUD_WITH_DIRECT_FALLBACK -> if (cloudGatewayConfigured && cloudHealthy) EgressPath.CLOUD_GATEWAY else EgressPath.DIRECT
    }

    fun permits(protocol: TransportProtocol, destinationPort: Int): Boolean {
        val matching = portRules.lastOrNull {
            (it.protocol == protocol || it.protocol == TransportProtocol.OTHER) &&
                destinationPort in it.firstPort..it.lastPort
        }
        return matching?.allow ?: defaultAllow
    }
}
