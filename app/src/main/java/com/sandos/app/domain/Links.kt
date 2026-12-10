package com.sandos.app.domain

import java.net.URI
import java.net.URISyntaxException

sealed interface DeepLink {
    data class Group(val code: String) : DeepLink
    data class Referral(val code: String) : DeepLink
    data class Tracker(val orderId: Int) : DeepLink
    data class Track(val token: String) : DeepLink
}

private val GROUP_CODE = Regex("^SND-[A-Z0-9]{4,8}$")
private val REFERRAL_CODE = Regex("^[A-Z0-9-]{4,20}$")
private val TRACK_TOKEN = Regex("^[A-Za-z0-9_-]{16,64}$")

/** Accepts a typed group code with or without its `SND-` prefix. */
fun normaliseGroupCode(input: String): String? {
    val raw = input.trim().uppercase()
    val code = if (raw.startsWith("SND-")) raw else "SND-$raw"
    return code.takeIf { GROUP_CODE.matches(it) }
}

/** `sandos://group|refer|tracker|track/{value}` and the matching `https://sandos.app/...` forms. */
fun parseDeepLink(url: String?): DeepLink? {
    if (url.isNullOrBlank()) return null
    val uri = try {
        URI(url.trim())
    } catch (_: URISyntaxException) {
        return null
    }
    val path = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
    val (route, value) = when (uri.scheme?.lowercase()) {
        "sandos" -> uri.authority.orEmpty().lowercase() to path.firstOrNull()
        "https" -> {
            if (!uri.host.equals("sandos.app", ignoreCase = true)) return null
            path.firstOrNull().orEmpty().lowercase() to path.getOrNull(1)
        }
        else -> return null
    }
    if (value.isNullOrEmpty()) return null
    return when (route) {
        "group" -> value.uppercase().takeIf { GROUP_CODE.matches(it) }?.let { DeepLink.Group(it) }
        "refer", "referral" -> value.uppercase().takeIf { REFERRAL_CODE.matches(it) }?.let { DeepLink.Referral(it) }
        "tracker", "track" -> {
            val id = value.toIntOrNull()
            when {
                id != null && id > 0 -> DeepLink.Tracker(id)
                TRACK_TOKEN.matches(value) -> DeepLink.Track(value)
                else -> null
            }
        }
        else -> null
    }
}

object ServerUrl {
    private val SHAPE = Regex("^(https?)://([^/?#\\s:@]+)(?::(\\d{1,5}))?(/[^\\s?#]*)?$", RegexOption.IGNORE_CASE)
    private val IPV4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val LABEL = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")

    private fun validHost(host: String): Boolean {
        if (host == "localhost") return true
        IPV4.matchEntire(host)?.let { m -> return m.groupValues.drop(1).all { it.toInt() <= 255 } }
        val labels = host.split('.')
        return host.length <= 253 && labels.size >= 2 &&
            Regex("^[a-z]{2,63}$").matches(labels.last()) && labels.all { LABEL.matches(it) }
    }

    /** The cleaned-up URL, or null when the input is not a usable http(s) server address. */
    fun normalise(input: String): String? {
        val m = SHAPE.matchEntire(input.trim()) ?: return null
        val scheme = m.groupValues[1].lowercase()
        val host = m.groupValues[2].lowercase()
        val port = m.groupValues[3]
        if (!validHost(host)) return null
        if (port.isNotEmpty() && port.toInt() !in 1..65535) return null
        val suffix = if (port.isEmpty()) "" else ":${port.toInt()}"
        return "$scheme://$host$suffix${m.groupValues[4].trimEnd('/')}"
    }

    fun webSocket(base: String, path: String): String =
        base.trimEnd('/').replaceFirst(Regex("^http", RegexOption.IGNORE_CASE), "ws") + path

    /** Server-relative upload paths become absolute; full URLs pass through. */
    fun media(base: String, path: String?): String? = when {
        path.isNullOrBlank() -> null
        path.startsWith("http://") || path.startsWith("https://") -> path
        else -> base.trimEnd('/') + "/" + path.trimStart('/')
    }
}
