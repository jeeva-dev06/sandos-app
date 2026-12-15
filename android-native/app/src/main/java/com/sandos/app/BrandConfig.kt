package com.sandos.app

/**
 * The one place for the brand's built-in defaults. Live store data from the server (branch name, coordinates,
 * support phone/email, FSSAI licence, UPI payee) always wins; these values only fill in when the server has not
 * sent them yet or the phone is offline. To white-label the app for another client, change the values here
 * (see docs/CLIENT_ASSET_SWAP.md for the full checklist of files to swap).
 */
object BrandConfig {
    /** Shown to customers where no store name is known, and used as the UPI/Razorpay payee name. */
    const val BRAND_NAME = "Sandos"

    // ---------------------------------------------------------------- fallback branch
    /** Matches the backend's default branch (`BRANCH_FALLBACK_LAT/LNG`); riders and ETAs start from here. */
    const val FALLBACK_BRANCH_CODE = "THORAIPAKKAM"
    const val FALLBACK_BRANCH_NAME = "Thoraipakkam"
    const val FALLBACK_BRANCH_AREA = "Chennai"
    const val FALLBACK_BRANCH_LAT = 12.9416
    const val FALLBACK_BRANCH_LNG = 80.2362

    /** Kitchen name on the hygiene card when the active store has no name. */
    const val FALLBACK_KITCHEN_NAME = "$BRAND_NAME $FALLBACK_BRANCH_AREA Kitchen"

    /** Known branch pins (code fragment → lat/lng) for stores the server sends without coordinates. */
    val BRANCH_ANCHORS: Map<String, Pair<Double, Double>> = linkedMapOf(
        FALLBACK_BRANCH_CODE to (FALLBACK_BRANCH_LAT to FALLBACK_BRANCH_LNG),
        "ANNA" to (13.0850 to 80.2101),
        "ADYAR" to (13.0012 to 80.2565),
        "VELACHERY" to (12.9792 to 80.2206),
        "TNAGAR" to (13.0418 to 80.2341),
        "OMR" to (12.9165 to 80.2275),
        "NUNGAM" to (13.0569 to 80.2425),
    )

    // ---------------------------------------------------------------- payments & compliance
    /** UPI payee used when the server has not sent the store's own VPA. */
    const val DEFAULT_UPI_VPA = "sandos@okicici"

    /** FSSAI licence shown when neither the store nor the legal settings carry one. */
    const val FALLBACK_FSSAI_LICENSE = "12423008001942"

    // ---------------------------------------------------------------- support & sharing
    const val SUPPORT_EMAIL = "support@sandos.in"

    /** Public backend host named in the map-tile User-Agent (OSM tile policy asks for a contact). */
    const val PUBLIC_BACKEND_URL = "https://sandos-backend.onrender.com"

    /** WhatsApp share link base; the message is appended as `?text=`. */
    const val WHATSAPP_SHARE_BASE = "https://wa.me/"

    /** App identifier sent in the map-tile User-Agent. */
    const val TILE_USER_AGENT_NAME = "SandosCustomer"
}
