package com.lufash.ai.filmstudio.network

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.Locale

sealed interface UrlValidationResult {
    data class Valid(val normalizedBaseUrl: String, val host: String) : UrlValidationResult
    data class Invalid(val reason: String) : UrlValidationResult
}

object UrlSecurityValidator {

    fun validateHttpsUrl(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("Enter a valid HTTPS provider URL (e.g., https://api.provider.com).")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return UrlValidationResult.Invalid("URL syntax is invalid. Check spelling and try again.")

        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme != "https") {
            return UrlValidationResult.Invalid("Only secure https:// URLs are allowed.")
        }
        if (!uri.userInfo.isNullOrEmpty()) {
            return UrlValidationResult.Invalid("Do not embed credentials inside the URL. Use the API Key field instead.")
        }
        val host = uri.host?.lowercase(Locale.US)?.trim()
            ?: return UrlValidationResult.Invalid("URL is missing a valid hostname.")

        if (isBlockedHostName(host)) {
            return UrlValidationResult.Invalid("Local, loopback, and private network addresses are blocked for security.")
        }

        val cleanedPath = (uri.rawPath ?: "").trimEnd('/')
        val portPart = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
        val normalized = "https://$host$portPart$cleanedPath"
        return UrlValidationResult.Valid(normalizedBaseUrl = normalized, host = host)
    }

    /**
     * Resolves DNS before opening a socket and rejects private, loopback, or link-local targets.
     */
    fun verifyPublicHostResolution(host: String): String? {
        if (isBlockedHostName(host)) {
            return "Blocked local or private host: $host"
        }
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            ?: return "Could not resolve DNS for $host. Check the URL and internet connection."
        if (addresses.isEmpty()) {
            return "No DNS addresses found for $host."
        }
        for (addr in addresses) {
            if (isDisallowedAddress(addr)) {
                return "Provider host resolves to a private, loopback, or link-local address, which is blocked."
            }
        }
        return null
    }

    fun isSameOrigin(urlA: String, urlB: String): Boolean {
        val a = runCatching { URI(urlA) }.getOrNull() ?: return false
        val b = runCatching { URI(urlB) }.getOrNull() ?: return false
        val portA = if (a.port == -1) 443 else a.port
        val portB = if (b.port == -1) 443 else b.port
        return a.scheme.equals(b.scheme, ignoreCase = true) &&
            a.host.equals(b.host, ignoreCase = true) &&
            portA == portB
    }

    private fun isBlockedHostName(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
        if (host == "0.0.0.0" || host == "127.0.0.1" || host == "::1" || host == "[::1]") return true
        if (host == "metadata.google.internal" || host == "169.254.169.254") return true
        return false
    }

    private fun isDisallowedAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress) {
            return true
        }
        if (address is Inet4Address) {
            val b = address.address.map { it.toInt() and 0xFF }
            if (b[0] == 100 && b[1] in 64..127) return true // CGNAT 100.64.0.0/10
            if (b[0] == 169 && b[1] == 254) return true
            if (b[0] == 0) return true
        }
        if (address is Inet6Address) {
            val b = address.address.map { it.toInt() and 0xFF }
            if ((b[0] and 0xFE) == 0xFC) return true // Unique local fc00::/7
        }
        return false
    }
}
