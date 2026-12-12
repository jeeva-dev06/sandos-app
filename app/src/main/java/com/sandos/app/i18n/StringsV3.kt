package com.sandos.app.i18n

/** Milestone 1–4 bilingual English & Chennai Tamil copy, merged into [Strings.table]. */
val v3Strings: Map<String, Pair<String, String>> = mapOf(
    // #1 Express 10-min strip
    "express.title" to ("Ready in 10 Mins" to "10 நிமிடத்தில் தயார்"),
    "express.chip" to ("10-Min Express" to "10 நிமிட எக்ஸ்பிரஸ்"),
    "express.etaBadge" to ("~{n}m fire" to "~{n} நிமி"),
    "express.sub" to ("Fast-fire Sandos & coolers · Live kitchen pace" to "உடனடி சான்டோஸ் & பானங்கள் · நேரலை சமையல் வேகம்"),

    // #2 Slide to Reorder
    "usual.slideTitle" to ("Express Reorder" to "விரைவு மறுஆர்டர்"),
    "usual.slideHint" to ("Slide to confirm & fire to kitchen" to "உறுதிப்படுத்த வலதுபுறம் ஸ்லைடு செய்க"),
    "usual.slideDone" to ("Firing order…" to "ஆர்டர் அனுப்பப்படுகிறது…"),
    "usual.defaultAddr" to ("Deliver to" to "டெலிவரி முகவரி"),
    "usual.defaultPay" to ("Pay via" to "கட்டண முறை"),
    "usual.tapSlide" to ("Slide Reorder" to "ஸ்லைடு ஆர்டர்"),

    // #3 In-app Live Rider Mini-Map
    "map.title" to ("Live Rider Map" to "நேரலை ரைடர் வரைபடம்"),
    "map.liveGps" to ("Live GPS" to "நேரலை GPS"),
    "map.estimatedRoute" to ("Route active" to "பாதை செயலில்"),
    "map.branch" to ("Sandos Kitchen" to "சாண்டோஸ் சமையலறை"),
    "map.you" to ("Drop Pin" to "டெலிவரி இடம்"),
    "map.openExternal" to ("Open on map" to "மேப்பில் திற"),
    "map.recenter" to ("Recenter" to "மையப்படுத்து"),

    // #4 Craving & Mood Picker
    "mood.title" to ("What's your vibe?" to "இன்றைய மூட் என்ன?"),
    "mood.spicyFiery" to ("Spicy & Fiery" to "காரம் & சுடச்சுட"),
    "mood.highProtein" to ("High-Protein / Gym" to "புரதம் / ஜிம்"),
    "mood.rainyComfort" to ("Rainy Comfort" to "மழைக்கால சூடு"),
    "mood.under250" to ("Under ₹250 Filling" to "₹250-க்குள் நிறைவு"),

    // #5 Dish Stories / Sizzle Clips
    "story.badge" to ("Sizzle" to "சிஸில்"),
    "story.tapPreview" to ("Live sizzle preview" to "நேரலை சிஸில் முன்னோட்டம்"),
    "story.close" to ("Back to menu" to "மெனுவுக்குத் திரும்பு"),

    // #6 Smart Dietary Passport
    "diet.title" to ("Dietary Passport" to "உணவு விருப்பப் பாஸ்போர்ட்"),
    "diet.sub" to ("Auto-highlights matches & warns on allergens" to "பொருத்தமான உணவுகளைக் காட்டி அலர்ஜி எச்சரிக்கை தரும்"),
    "diet.matches" to ("Matches your preference" to "உங்கள் விருப்பத்திற்குப் பொருத்தம்"),
    "diet.filterChip" to ("My Diet" to "என் உணவு முறை"),
    "diet.defaultSpice" to ("Default spice preference" to "வழக்கமான கார அளவு"),
    "diet.allergenWarn" to ("Passport alert: contains {list}" to "எச்சரிக்கை: இதில் {list} உள்ளது"),
    "diet.tag.VEG_ONLY" to ("Pure Veg" to "சைவம் மட்டும்"),
    "diet.tag.EGGLESS" to ("Eggless" to "முட்டையில்லாதது"),
    "diet.tag.HIGH_PROTEIN" to ("High Protein" to "அதிக புரதம்"),
    "diet.tag.JAIN" to ("Jain Friendly" to "ஜெயின் உணவு"),
    "diet.tag.NUT_FREE" to ("Nut-Free" to "நட்ஸ் இல்லாதது"),
    "diet.tag.DAIRY_FREE" to ("Dairy-Free" to "பால் இல்லாதது"),
    "diet.tag.GLUTEN_FREE" to ("Gluten-Free" to "குளூட்டன் இல்லாதது"),
    "diet.tag.LOW_CARB" to ("Low Carb" to "குறைந்த கார்ப்"),
    "diet.spice.MILD" to ("Mild" to "குறைந்த காரம்"),
    "diet.spice.MEDIUM" to ("Medium" to "நடுத்தர காரம்"),
    "diet.spice.SPICY" to ("Spicy" to "அதிக காரம்"),

    // #7 Exact-Gap Micro-Upsell Drawer
    "upsell.freebieTitle" to ("Add {amount} more to unlock Today's Freebie!" to "இன்றைய இலவச உணவைப் பெற இன்னும் {amount} சேர்க்கவும்!"),
    "upsell.deliveryTitle" to ("Add {amount} more for FREE delivery!" to "இலவச டெலிவரி பெற இன்னும் {amount} சேர்க்கவும்!"),
    "upsell.addChip" to ("+ Add · {price}" to "+ சேர் · {price}"),

    // #8 Direct vs Aggregator Comparator
    "compare.title" to ("Sandos Direct vs. Aggregators" to "சாண்டோஸ் நேரடி vs அக்ரிகேட்டர்கள்"),
    "compare.saveBadge" to ("You save {amount}" to "{amount} சேமிப்பு"),
    "compare.direct" to ("Sandos Direct (₹0 platform fee)" to "சாண்டோஸ் நேரடி (₹0 கட்டணம்)"),
    "compare.aggregator" to ("Typical Aggregator Est." to "வழக்கமான அக்ரிகேட்டர் விலை"),
    "compare.markup" to ("Menu markup avoided (~22%)" to "மெனு கூடுதல் விலை தவிர்ப்பு (~22%)"),
    "compare.platform" to ("Platform fee saved" to "பிளாட்ஃபார்ம் கட்டண சேமிப்பு"),
    "compare.delivery" to ("Surge / delivery markup saved" to "டெலிவரி கூடுதல் கட்டண சேமிப்பு"),
    "compare.share" to ("Share how much I saved" to "நான் சேமித்ததைப் பகிர்"),

    // #9 All-In True Price Mode
    "truePrice.title" to ("True Price Mode (incl. GST)" to "முழு விலை முறை (GST உட்பட)"),
    "truePrice.sub" to ("Show 5% GST-inclusive prices on menu — zero checkout surprise" to "மெனுவிலேயே 5% GST சேர்த்த விலையைக் காட்டு"),
    "truePrice.pill" to ("True Price" to "முழு விலை"),
    "truePrice.badge" to ("incl. 5% GST · ₹0 platform fee" to "5% GST உட்பட · ₹0 கட்டணம்"),

    // #10 Veg / Non-Veg Separate Bag Toggle
    "checkout.separateBag" to ("Pack Veg & Non-Veg in separate sealed bags" to "சைவம் & அசைவத்தைத் தனி சீல் பைகளில் பேக் செய்"),
    "checkout.separateBagHint" to ("Printed directly on kitchen KOT & packing slip" to "சமையலறை KOT & பேக்கிங் சீட்டில் அச்சிடப்படும்"),
    "checkout.mixedDetected" to ("Mixed Veg & Non-Veg cart detected" to "சைவம் மற்றும் அசைவ உணவுகள் உள்ளன"),

    // #11 Order for Family / Someone Else + WhatsApp share
    "checkout.someoneElse" to ("Order for family / someone else" to "குடும்பம் / பிறருக்காக ஆர்டர் செய்"),
    "checkout.someoneElseHint" to ("Sends recipient info to rider & keeps Your Usual personal" to "ரைடருக்குப் பெறுநர் விவரம் அனுப்பி, உங்களின் Usual-ஐ பாதுகாக்கும்"),
    "tracker.whatsappTitle" to ("Share Live Tracking" to "நேரலை டிராக்கிங்கைப் பகிர்"),
    "tracker.whatsappSub" to ("Send ETA & live link to family or recipient on WhatsApp" to "குடும்பம் அல்லது பெறுநருக்கு WhatsApp-ல் நேரலை இணைப்பை அனுப்புக"),
    "tracker.whatsappCta" to ("Send on WhatsApp" to "WhatsApp-ல் அனுப்பு"),

    // #12 4-Level Chennai Spice Scale & Verified Photos
    "spice.meterTitle" to ("Chennai Spice Meter" to "சென்னை கார அளவுகோல்"),
    "spice.level1" to ("Mild" to "மிதமான காரம்"),
    "spice.level2" to ("Medium" to "நடுத்தர காரம்"),
    "spice.level3" to ("Chennai Hot" to "சென்னை காரம்"),
    "spice.level4" to ("Fiery" to "தீப்பொறி காரம்"),
    "dish.verifiedPhotos" to ("Verified Customer Photos" to "வாடிக்கையாளர் உண்மைப் படங்கள்"),
    "dish.proteinBadge" to ("{g}g protein" to "{g}கி புரதம்"),

    // #13 Farm-to-Door Freshness Timestamp Ledger
    "freshness.title" to ("Freshness Ledger" to "புத்துணர்ச்சி கால அட்டவணை"),
    "freshness.fired" to ("Order Fired" to "ஆர்டர் தொடக்கம்"),
    "freshness.sealed" to ("Sealed Hot" to "சூடாக சீல்"),
    "freshness.departed" to ("Rider Departed" to "ரைடர் புறப்பட்டார்"),
    "freshness.delivered" to ("Delivered" to "டெலிவரி முடிந்தது"),
    "freshness.pending" to ("Pending" to "காத்திருப்பு"),

    // #14 Honest Rain & Peak-Rush ₹0 Surge Promise
    "surge.title" to ("₹0 Surge Fee Promise" to "₹0 கூடுதல் கட்டண வாக்குறுதி"),
    "surge.body" to ("Kitchen is busy / rainy outside · Honest ETA ~{eta} mins. ₹0 surge fee — we pay our rider's rain bonus." to "சமையலறை பரபரப்பு / மழை · உண்மையான நேரம் ~{eta} நிமிடம். ₹0 சர்ஜ் கட்டணம் — ரைடர் போனஸை நாங்களே ஏற்கிறோம்."),
    "surge.demoToggle" to ("Rain / Peak Rush Demo Banner" to "மழை / பீக் நேர பேனர் டெமோ"),
    "surge.demoSub" to ("Preview the ₹0 Surge Honesty Banner on Home & Checkout" to "முகப்பு & செக்அவுட்டில் ₹0 சர்ஜ் பேனரைக் காண்க"),

    // ================================================================ MILESTONE 2 (#15-#28)
    // #15 Promoted Live Updates
    "live.chip.new" to ("Confirmed" to "உறுதி"),
    "live.chip.prep" to ("Grilling" to "தயார்"),
    "live.chip.ready" to ("Ready" to "ரெடி"),
    "live.chip.out" to ("On way" to "வழியில்"),

    // #16 Glance Widget
    "widget.directBadge" to ("₹0 Fee Direct" to "₹0 கட்டணம்"),
    "widget.trackLive" to ("Track Live Order" to "நேரலையில் பின்தொடர்"),
    "widget.idleTitle" to ("Fresh Sandos & Parotta" to "சுடச்சுட சான்டோஸ் & பரோட்டா"),
    "widget.idleSub" to ("Tap to reorder your usual in seconds" to "நொடிகளில் உங்கள் வழக்கமான உணவை ஆர்டர் செய்"),
    "widget.reorderCta" to ("Reorder Usual" to "மறுஆர்டர்"),
    "widget.voiceCta" to ("Voice" to "குரல்"),

    // #17 AppFunctions
    "appfn.searchTitle" to ("Search Sandos Menu" to "சாண்டோஸ் மெனு தேடல்"),
    "appfn.reorderTitle" to ("Reorder My Usual" to "என் வழக்கமானதை ஆர்டர் செய்"),
    "appfn.statusTitle" to ("Check Active Order" to "ஆர்டர் நிலையைப் பார்"),
    "appfn.searchHits" to ("Found {n} dishes matching your request" to "{n} உணவுகள் கிடைத்தன"),
    "appfn.searchEmpty" to ("No matching dishes right now" to "பொருந்தும் உணவுகள் இல்லை"),
    "appfn.noUsual" to ("Order once to unlock Your Usual quick reorder" to "விரைவு ஆர்டருக்கு ஒருமுறை ஆர்டர் செய்யவும்"),
    "appfn.usualReady" to ("Ready to reorder: {label}" to "மறுஆர்டருக்கு தயார்: {label}"),
    "appfn.noActiveOrder" to ("No active order in the kitchen right now" to "தற்போது செயலில் உள்ள ஆர்டர் இல்லை"),

    // #18 PiP
    "pip.float" to ("Float Mini Tracker (PiP)" to "மினி டிராக்கர் மிதவை (PiP)"),
    "pip.noOrder" to ("Tap to open Sandos" to "சாண்டோஸைத் திறக்க தட்டவும்"),

    // #19 Contact Picker
    "contact.pick" to ("Pick from Contacts" to "தொடர்புகளில் தேர்"),

    // #20 Cross-Device & Tablet
    "handoff.title" to ("Continue on another device" to "மற்றொரு சாதனத்தில் தொடர்"),
    "handoff.sub" to ("Send live order or group cart handoff link" to "நேரலை ஆர்டர் அல்லது குழு இணைப்பை அனுப்புக"),
    "handoff.cta" to ("Handoff Link" to "இணைப்பு அனுப்பு"),
    "split.liveCart" to ("Live Cart & Summary" to "நேரலை கூடை & சுருக்கம்"),

    // #22 Senior Simple Mode
    "senior.title" to ("Simple / Large Text Mode" to "பெரிய எழுத்து எளிய முறை"),
    "senior.sub" to ("1.2x readable fonts, bigger touch targets & Voice button" to "1.2x பெரிய எழுத்துகள் & பெரிய குரல் ஆர்டர் பட்டன்"),

    // #23 Gym Mode Nutrition Tally
    "gym.title" to ("Gym Mode (Calorie & Protein Tally)" to "ஜிம் முறை (கலோரி & புரதம்)"),
    "gym.sub" to ("Show live kcal & protein bar inside Cart and Checkout" to "கூடை & செக்அவுட்டில் கலோரி & புரத அளவைக் காட்டு"),
    "gym.tallyTitle" to ("Meal Macros" to "உணவு ஊட்டச்சத்து"),

    // #24 Smart Substitution
    "sub.title" to ("Quick Smart Swap" to "உடனடி மாற்று உணவு"),
    "sub.sub" to ("One dish from your past order is sold out. Swap in 1 tap:" to "முந்தைய ஆர்டரில் ஒரு உணவு தீர்ந்துவிட்டது. 1-தட்டில் மாற்றவும்:"),
    "sub.soldOut" to ("Unavailable: {name}" to "தற்போது இல்லை: {name}"),
    "sub.swapTo" to ("Swap to {name}" to "மாற்று: {name}"),
    "sub.applyCta" to ("Apply & Go to Checkout" to "மாற்றி செக்அவுட் செய்"),

    // #25 Interactive Sando Builder
    "builder.title" to ("Layer-by-Layer Preview" to "அடுக்கு முன்னோட்டம்"),
    "builder.parotta" to ("Flaky Parotta Stack" to "பரோட்டா அடுக்கு"),
    "builder.brioche" to ("Toasted Sando Stack" to "டோஸ்ட் சான்டோ அடுக்கு"),

    // #27 Biometric Unlock
    "bio.title" to ("Biometric / Passkey Express Lock" to "பயோமெட்ரிக் / பாஸ்கீ பூட்டு"),
    "bio.sub" to ("Unlock Slide-to-Reorder & Account actions with Fingerprint/Face" to "விரல் ரேகை மூலம் விரைவு ஆர்டர் பாதுகாப்பு"),
    "bio.unavailable" to ("Device screen lock / biometric not set up" to "சாதனத்தில் பயோமெட்ரிக் அமைக்கப்படவில்லை"),
    "bio.enable" to ("Enable" to "இயக்கு"),
    "bio.disable" to ("Disable" to "நிறுத்து"),
    "bio.promptTitle" to ("Verify it's you" to "உங்களை உறுதிப்படுத்தவும்"),
    "bio.promptSub" to ("Confirm biometrics to enable Express Lock on Sandos" to "Sandos விரைவு பூட்டை இயக்க பயோமெட்ரிக் உறுதி செய்யவும்"),

    // #28 Launcher Shortcuts
    "shortcut.track" to ("Track Order" to "ஆர்டர் நிலை"),
    "shortcut.usual" to ("Reorder Usual" to "வழக்க ஆர்டர்"),
    "shortcut.voice" to ("Voice Order" to "குரல் ஆர்டர்"),
    "shortcut.group" to ("Group Cart" to "குழு கூடை"),
)
