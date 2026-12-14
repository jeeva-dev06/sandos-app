package com.sandos.app.i18n

/** v3.2.0 bilingual English & Chennai Tamil copy for the decluttered Home, merged into [Strings.table]. */
val v32Strings: Map<String, Pair<String, String>> = mapOf(
    // One honest header status line
    "status.eta" to ("~{n} min" to "~{n} நிமி"),
    "status.pace.LOW" to ("Kitchen quick" to "கிச்சன் வேகம்"),
    "status.pace.MODERATE" to ("Kitchen steady" to "கிச்சன் சீரா போகுது"),
    "status.pace.BUSY" to ("Kitchen busy" to "கிச்சன் பிஸி"),
    "status.fee" to ("₹0 platform fee" to "₹0 தளக் கட்டணம்"),
    "status.open" to ("Kitchen status & why order direct" to "கிச்சன் நிலை & ஏன் நேரடி ஆர்டர்"),

    // Direct-from-Sandos info sheet and cart savings note
    "direct.title" to ("Why order direct?" to "ஏன் நேரடியா ஆர்டர் பண்ணணும்?"),
    "direct.noFee" to ("₹0 platform fee: you pay kitchen prices" to "₹0 தளக் கட்டணம்: கிச்சன் விலை மட்டும்தான்"),
    "direct.livePrices" to ("Live kitchen prices, no aggregator markup" to "நேரடி கிச்சன் விலை, கூடுதல் மார்க்அப் இல்லை"),
    "direct.support" to ("Help comes straight from your branch" to "உதவி நேரடியா உங்க கிளையிலிருந்தே வரும்"),
    "direct.savingsNote" to ("Direct from Sandos · ₹0 platform fee" to "நேரடியாக சாண்டோஸ் · ₹0 தளக் கட்டணம்"),
    "direct.kitchenNow" to ("Right now at {branch}" to "இப்போ {branch} கிளையில்"),

    // Unified filter rail + Vibes
    "filters.vibes" to ("Vibes" to "மூட்"),
    "filters.vibesTitle" to ("Pick a vibe" to "இன்னைக்கு என்ன மூட்?"),
    "filters.vibesSub" to ("Shows only dishes that match how you feel right now" to "இப்போ உங்க மூடுக்கு ஏத்த உணவுகள் மட்டும் காட்டும்"),
    "filters.vibeOff" to ("Any vibe" to "எந்த மூடும் ஓகே"),
    "filters.display" to ("Display" to "காட்சி"),
    "filters.truePriceSub" to ("Show prices with GST and packing included" to "GST, பேக்கிங் சேர்த்த விலையைக் காட்டு"),
    "filters.clear" to ("Clear ({n})" to "நீக்கு ({n})"),
    "filters.clearA11y" to ("Clear all filters" to "எல்லா ஃபில்டர்களையும் நீக்கு"),
    "filters.noMatchTitle" to ("Nothing matches yet" to "இன்னும் எதுவும் பொருந்தல"),
    "filters.noMatch" to ("Try fewer filters or a different vibe." to "கொஞ்சம் ஃபில்டர்களைக் குறைச்சு, வேற மூட் ட்ரை பண்ணுங்க."),
    "filters.reset" to ("Reset filters" to "ஃபில்டர்களை ரீசெட் செய்"),
    "filters.showing" to ("{n} dishes" to "{n} உணவுகள்"),
    "filters.showingOne" to ("1 dish" to "1 உணவு"),

    // Promo quick-apply
    "promo.apply" to ("Apply {code}" to "{code} பயன்படுத்து"),
    "promo.applied" to ("{code} applied · {percent}% off" to "{code} பயன்படுத்தப்பட்டது · {percent}% தள்ளுபடி"),
    "promo.appliedCode" to ("{code} applied" to "{code} பயன்படுத்தப்பட்டது"),
    "promo.inCart" to ("Applied at checkout" to "செக்அவுட்டில் சேர்ந்துடும்"),
    "promo.dismiss" to ("Hide offer" to "சலுகையை மறை"),

    "common.working" to ("Please wait…" to "கொஞ்சம் பொறுங்க…"),

    // Your Usual strip
    "usual.creations" to ("My creations" to "என் கிரியேஷன்ஸ்"),

    // Live Rider Map
    "map.kitchenPrepping" to ("Kitchen prepping" to "கிச்சன்ல தயாராகுது"),
    "map.awaitingRider" to ("Awaiting rider" to "ரைடருக்காக காத்திருக்கு"),
    "map.delivered" to ("Delivered" to "டெலிவரி ஆச்சு"),
    "map.offline" to ("Map preview offline" to "மேப் முன்னோட்டம் இப்போ இல்ல"),
    "map.attribution" to ("© OpenStreetMap" to "© OpenStreetMap"),
    "map.attributionA11y" to ("Map data © OpenStreetMap contributors" to "வரைபடத் தரவு © OpenStreetMap பங்களிப்பாளர்கள்"),

    // Dish cards
    "dish.fastFire" to ("~{n}m" to "~{n}நி"),
    "dish.fastFireA11y" to ("Ready in about {n} minutes" to "சுமார் {n} நிமிடத்தில் ரெடி"),
    "dish.story" to ("Watch" to "பாருங்க"),
    "dish.addA11y" to ("Add {name}" to "{name} சேர்"),
)
