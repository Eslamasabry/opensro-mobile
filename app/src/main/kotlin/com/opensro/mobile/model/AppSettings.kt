package com.opensro.mobile.model

enum class ServerPreset(
    val displayName: String,
    val url: String,
) {
    PLAY("Play OpenSRO", UrlSanitizer.DEFAULT_PLAY_URL),
    PORTAL("Account Portal", UrlSanitizer.DEFAULT_LOGIN_URL),
    CUSTOM("Custom Server", ""),
}

enum class OrientationMode(
    val displayName: String,
) {
    LANDSCAPE_LOCK("Landscape"),
    AUTO("Auto Rotate"),
}

enum class BotScriptMode(
    val displayName: String,
    val scriptUrl: String,
    val cacheFileName: String,
) {
    OFF("Off", "", ""),
    NIX(
        "NIX Bot",
        "https://raw.githubusercontent.com/nixxane/opensro-bot-lean/main/bot.lean.user.js",
        "nix.user.js",
    ),
    OSB(
        "OSB Bot",
        "https://raw.githubusercontent.com/corevider/osb/main/osb.user.js",
        "osb.user.js",
    ),
}

data class AppSettings(
    val serverPreset: ServerPreset = ServerPreset.PLAY,
    val customUrl: String = "",
    val orientationMode: OrientationMode = OrientationMode.LANDSCAPE_LOCK,
    val immersiveMode: Boolean = true,
    val keepScreenOn: Boolean = true,
    val keepAliveInBackground: Boolean = true,
    val botScriptMode: BotScriptMode = BotScriptMode.NIX,
    val showQuickHotbar: Boolean = false,
    val showSideShortcuts: Boolean = false,
    val overlayOpacity: Float = 0.72f,
    val backSendsEscape: Boolean = true,
) {
    fun clampedOpacity(): Float = overlayOpacity.coerceIn(0.30f, 1.0f)

    fun activeUrl(): String =
        when (serverPreset) {
            ServerPreset.CUSTOM -> UrlSanitizer.sanitize(customUrl) ?: UrlSanitizer.DEFAULT_PLAY_URL
            ServerPreset.PLAY, ServerPreset.PORTAL -> serverPreset.url
        }
}

data class WebDiagnostics(
    val engineInfo: String = "Unknown",
    val webGpuStatus: String = "Not checked",
    val webTransportStatus: String = "Not checked",
    val canvasDetected: Boolean = false,
    val botStatus: String = "Not checked",
    val userAgentSummary: String = "",
)

object UrlSanitizer {
    const val DEFAULT_PLAY_URL = "https://opensro.online/play"
    const val DEFAULT_LOGIN_URL = "https://opensro.online/login"

    fun sanitize(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

        val schemeSep = trimmed.indexOf("://")
        val normalized = if (schemeSep >= 0) {
            val scheme = trimmed.substring(0, schemeSep).lowercase()
            if (scheme != "http" && scheme != "https") return null
            val rest = trimmed.substring(schemeSep + 3)
            if (rest.isEmpty()) return null
            "$scheme://$rest"
        } else {
            val authorityEnd = trimmed.indexOfAny(charArrayOf('/', '?', '#'))
            val authority = if (authorityEnd >= 0) trimmed.substring(0, authorityEnd) else trimmed
            if (!isValidHostPortWithoutScheme(authority)) return null

            val hostOnly = stripPort(authority)?.lowercase() ?: return null
            val scheme = if (isLocalHost(hostOnly)) "http" else "https"
            "$scheme://$trimmed"
        }

        val host = extractHost(normalized) ?: return null
        if (host.startsWith('.') || host.endsWith('.')) return null
        if (host.any { it in "<>\"'\\`{}|^" }) return null
        return normalized
    }

    fun extractHost(url: String): String? {
        val trimmed = url.trim()
        val schemeSep = trimmed.indexOf("://")
        if (schemeSep <= 0) return null
        val scheme = trimmed.substring(0, schemeSep).lowercase()
        if (scheme != "http" && scheme != "https") return null

        val afterScheme = trimmed.substring(schemeSep + 3)
        val authorityEnd = afterScheme.indexOfAny(charArrayOf('/', '?', '#'))
        val authorityWithUser = if (authorityEnd >= 0) afterScheme.substring(0, authorityEnd) else afterScheme
        if (authorityWithUser.isEmpty()) return null

        val atIdx = authorityWithUser.lastIndexOf('@')
        val hostPort = if (atIdx >= 0) authorityWithUser.substring(atIdx + 1) else authorityWithUser
        if (hostPort.isEmpty()) return null

        val host = stripPort(hostPort)?.lowercase() ?: return null
        return host.takeIf { it.isNotEmpty() && !it.any { ch -> ch.isWhitespace() } }
    }

    fun isInAppHost(targetUrl: String, configuredUrl: String): Boolean {
        val host = extractHost(targetUrl) ?: return false
        if (host == "opensro.online" || host.endsWith(".opensro.online")) return true
        val configuredHost = extractHost(configuredUrl)
        return configuredHost != null && host == configuredHost
    }

    private fun isValidHostPortWithoutScheme(authority: String): Boolean {
        if (authority.isEmpty()) return false
        if (authority.startsWith("[")) {
            val closeBracket = authority.indexOf(']')
            if (closeBracket <= 1) return false
            val after = authority.substring(closeBracket + 1)
            return after.isEmpty() || (after.startsWith(":") && isValidPort(after.substring(1)))
        }
        val colonIdx = authority.indexOf(':')
        if (colonIdx >= 0) {
            if (colonIdx == 0) return false
            val portStr = authority.substring(colonIdx + 1)
            if (!isValidPort(portStr)) return false
        }
        return true
    }

    private fun stripPort(hostPort: String): String? {
        if (hostPort.startsWith("[")) {
            val closeBracket = hostPort.indexOf(']')
            if (closeBracket <= 1) return null
            return hostPort.substring(0, closeBracket + 1)
        }
        val colonIdx = hostPort.indexOf(':')
        return if (colonIdx >= 0) {
            val portStr = hostPort.substring(colonIdx + 1)
            if (!isValidPort(portStr)) return null
            hostPort.substring(0, colonIdx)
        } else {
            hostPort
        }
    }

    private fun isValidPort(portStr: String): Boolean {
        if (portStr.isEmpty() || portStr.length > 5 || !portStr.all { it.isDigit() }) return false
        val port = portStr.toIntOrNull() ?: return false
        return port in 1..65535
    }

    private fun isLocalHost(host: String): Boolean =
        host == "localhost" ||
            host.startsWith("127.") ||
            host.startsWith("10.") ||
            host.startsWith("192.168.")
}
