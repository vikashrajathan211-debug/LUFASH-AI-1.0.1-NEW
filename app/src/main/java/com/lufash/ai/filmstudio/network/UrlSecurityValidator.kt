package com.lufash.ai.filmstudio.network

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.Locale

sealed interface UrlValidationResult {
    data class Valid(
        val normalizedBaseUrl: String,
        val fullUrl: String,
        val host: String,
    ) : UrlValidationResult

    data class Invalid(val reason: String) : UrlValidationResult
}

object UrlSecurityValidator {

    /**
     * Validates and normalizes main website URLs, share links, and redirect links.
     * Enforces HTTPS only and rejects embedded credentials, loopback, and private network targets.
     */
    fun validateHttpsUrl(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("Paste a valid website URL or share link (e.g., https://example.com).")
        }
        if (trimmed.any { it.isWhitespace() }) {
            return UrlValidationResult.Invalid("URL cannot contain spaces. Check the link and try again.")
        }

        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) ->
                return UrlValidationResult.Invalid("Only secure https:// links are allowed for account safety.")
            trimmed.contains("://") ->
                return UrlValidationResult.Invalid("Unsupported link scheme. Use an https:// website link.")
            trimmed.contains(".") -> "https://$trimmed"
            else ->
                return UrlValidationResult.Invalid("Enter a valid website domain or https:// link.")
        }

        val uri = runCatching { URI(withScheme) }.getOrNull()
            ?: return UrlValidationResult.Invalid("URL syntax is invalid. Check spelling and try again.")

        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme != "https") {
            return UrlValidationResult.Invalid("Only secure https:// URLs are allowed.")
        }
        if (!uri.userInfo.isNullOrEmpty()) {
            return UrlValidationResult.Invalid("Do not embed credentials inside the URL.")
        }
        val host = uri.host?.lowercase(Locale.US)?.trim()
            ?: return UrlValidationResult.Invalid("URL is missing a valid hostname.")

        if (!host.contains(".") && !host.startsWith("[")) {
            return UrlValidationResult.Invalid("Enter a complete public website domain (e.g., example.com).")
        }
        if (isBlockedHostName(host)) {
            return UrlValidationResult.Invalid("Local, loopback, and private network addresses are blocked for security.")
        }

        val cleanedPath = (uri.rawPath ?: "").trimEnd('/')
        val portPart = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
        val normalizedBase = "https://$host$portPart$cleanedPath"
        val queryPart = if (!uri.rawQuery.isNullOrBlank()) "?${uri.rawQuery}" else ""
        val fullPath = if (uri.rawPath.isNullOrEmpty()) "" else uri.rawPath
        val fullUrl = "https://$host$portPart$fullPath$queryPart"

        return UrlValidationResult.Valid(
            normalizedBaseUrl = normalizedBase,
            fullUrl = fullUrl,
            host = host,
        )
    }

    /**
     * Resolves DNS before opening a socket and rejects private, loopback, or link-local targets.
     */
    fun verifyPublicHostResolution(host: String): String? {
        if (isBlockedHostName(host)) {
            return "Blocked local or private host: $host"
        }
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            ?: return "Could not resolve DNS for $host. Check the website link and your internet connection."
        if (addresses.isEmpty()) {
            return "No DNS addresses found for $host."
        }
        for (addr in addresses) {
            if (isDisallowedAddress(addr)) {
                return "Website host resolves to a private, loopback, or link-local address, which is blocked for security."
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

    fun isSameSiteOrSubdomain(baseHost: String, targetHost: String): Boolean {
        val base = baseHost.lowercase(Locale.US).removePrefix("www.")
        val target = targetHost.lowercase(Locale.US).removePrefix("www.")
        return target == base || target.endsWith(".$base")
    }

    private fun isBlockedHostName(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) return true
        if (host == "0.0.0.0" || host == "127.0.0.1" || host == "::1" || host == "[::1]") return true
        if (host == "metadata.google.internal" || host == "169.254.169.254") return true
        return false
    }

    private fun isDisallowedAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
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
