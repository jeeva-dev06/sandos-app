package com.sandos.app.i18n

/** v2.2 lock-screen live order notification copy (owned by the live order notifier). */
internal val liveStrings: Map<String, Pair<String, String>> = mapOf(
    "live.channel" to ("Live order progress" to "நேரடி ஆர்டர் நிலை"),
    "live.channelBody" to ("Your order's stage, ETA and delivery PIN on the lock screen" to "பூட்டுத் திரையில் ஆர்டர் நிலை, நேரம், டெலிவரி PIN"),
    "live.title" to ("Order {token} · {stage}" to "ஆர்டர் {token} · {stage}"),
    "live.stage.confirmed" to ("Confirmed" to "உறுதியானது"),
    "live.stage.grilling" to ("Grilling" to "கிரில் ஆகிறது"),
    "live.stage.packing" to ("Packing" to "பேக் ஆகிறது"),
    "live.stage.ready" to ("Ready for pickup" to "பிக்அப்புக்குத் தயார்"),
    "live.stage.out" to ("Out for delivery" to "டெலிவரிக்குப் புறப்பட்டது"),
    "live.eta" to ("Arriving in ~{n} min" to "~{n} நிமிடத்தில் வரும்"),
    "live.etaPickup" to ("Ready in ~{n} min" to "~{n} நிமிடத்தில் தயார்"),
    "live.pin" to ("Delivery PIN: {pin}" to "டெலிவரி PIN: {pin}"),
    "live.pinHint" to ("Share this PIN with the rider" to "இந்த PIN-ஐ டெலிவரி நபரிடம் சொல்லுங்கள்"),
)
