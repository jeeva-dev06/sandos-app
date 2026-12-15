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
    "checkout.someoneElseHint" to ("Sends recipient info to rider & keeps Your Usual personal" to "ரைடருக்குப் பெறுநர் விவரம் அனுப்பி, உங்கள் வழக்கமான ஆர்டர்களைத் தனிப்பட்டதாக வைக்கும்"),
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
    "pip.float" to ("Float Mini Tracker (PiP)" to "மினி டிராக்கர் மிதவை"),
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

    // ================================================================ MILESTONE 3 (#29-#41)
    // #29 Instant UPI Intent
    "upi.instantTitle" to ("Pay Instantly via UPI App" to "UPI செயலி மூலம் உடனடி கட்டணம்"),
    "upi.instantSub" to ("Opens GPay / PhonePe / Paytm for {amount} & auto-refreshes" to "GPay / PhonePe / Paytm-ல் {amount} செலுத்தி தானாக புதுப்பிக்கும்"),
    "upi.payNow" to ("Pay {amount} via UPI App" to "UPI மூலம் {amount} செலுத்துக"),
    "upi.chooserTitle" to ("Choose UPI App" to "UPI செயலியைத் தேர்ந்தெடுக்கவும்"),

    // #30 Scratch Card
    "scratch.bannerTitle" to ("You won a Scratch Card!" to "உங்களுக்கு ஒரு ஸ்கிராட்ச் கார்டு!"),
    "scratch.bannerSub" to ("Scratch to reveal a 7-day perk on your next order" to "அடுத்த ஆர்டருக்கான 7 நாள் பரிசை அறிய தேய்க்கவும்"),
    "scratch.tapOpen" to ("Scratch" to "தேய்"),
    "scratch.sheetTitle" to ("Sandos Scratch & Win" to "சாண்டோஸ் ஸ்கிராட்ச் பரிசு"),
    "scratch.sheetSub" to ("Rub the gold foil to unlock your 7-day reward" to "உங்கள் 7 நாள் பரிசைத் திறக்க தங்கப் படலத்தைத் தேய்க்கவும்"),
    "scratch.dragHint" to ("Scratch here with your finger" to "விரலால் இங்கே தேய்க்கவும்"),
    "scratch.validSevenDays" to ("Saved in Rewards · Valid for 7 days" to "ரிவார்ட்ஸில் சேமிக்கப்பட்டது · 7 நாட்கள் செல்லும்"),
    "scratch.applyCode" to ("Apply {code} to Cart" to "கூடையில் {code} பயன்படுத்து"),
    "scratch.revealNow" to ("Reveal Reward" to "பரிசைக் காட்டு"),
    "scratch.savedTitle" to ("Your Scratch & Bonus Perks" to "உங்களின் ஸ்கிராட்ச் & போனஸ் பரிசுகள்"),

    // #31 Stamp Card
    "stamp.title" to ("5-Sandos Stamp Card" to "5-சான்டோஸ் ஸ்டாம்ப் கார்டு"),
    "stamp.sub" to ("Buy 5 Sandos, get the 6th Free!" to "5 சான்டோஸ் வாங்கினால் 6-வது இலவசம்!"),
    "stamp.sixthFree" to ("6th Free" to "6-வது இலவசம்"),
    "stamp.claim" to ("Claim 6th Free Sando" to "6-வது இலவச சான்டோவைப் பெறு"),
    "stamp.claimed" to ("Unlocked free Sando code {code}!" to "இலவச சான்டோ குறியீடு {code} திறக்கப்பட்டது!"),

    // #32 Box QR & Table QR Scanner
    "qr.title" to ("Scan Box / Table QR" to "பாக்ஸ் / டேபிள் QR ஸ்கேன்"),
    "qr.sub" to ("Convert aggregator box QR to ₹50 Direct Bonus or scan Table QR" to "பாக்ஸ் QR மூலம் ₹50 போனஸ் அல்லது டேபிள் QR-ஐ ஸ்கேன் செய்"),
    "qr.openScanner" to ("Open Camera QR Scanner" to "கேமரா QR ஸ்கேனர் திற"),
    "qr.scannerUnavailable" to ("No QR scanner app found — enter code below" to "QR ஸ்கேனர் இல்லை — கீழே குறியீட்டை உள்ளிடவும்"),
    "qr.inputHint" to ("Enter box code or table link" to "பாக்ஸ் குறியீடு அல்லது டேபிள் லிங்க்"),
    "qr.claimBtn" to ("Verify & Claim" to "சரிபார்த்துப் பெறு"),
    "qr.alreadyClaimed" to ("This Box QR bonus was already claimed on this device" to "இந்த பாக்ஸ் QR போனஸ் ஏற்கனவே பெறப்பட்டுவிட்டது"),
    "qr.boxSuccess" to ("{amount} Direct Bonus ({code}) applied to your cart!" to "{amount} நேரடி போனஸ் ({code}) கூடையில் சேர்க்கப்பட்டது!"),
    "qr.tableSwitched" to ("Switched to Dine-In · Table {table}" to "உணவகத்தில் அமர்ந்து உண்ணல் · டேபிள் {table}"),
    "qr.invalid" to ("Enter a valid Sandos Box or Table QR code" to "சரியான Sandos பாக்ஸ் அல்லது டேபிள் QR-ஐ உள்ளிடவும்"),

    // #33 Birthday Treat
    "bday.bannerTitle" to ("Happy Birthday Week!" to "பிறந்தநாள் வார வாழ்த்துக்கள்!"),
    "bday.bannerSub" to ("Your complimentary Sandos craving treat is unlocked" to "உங்களின் இலவச பிறந்தநாள் விருந்து தயாராக உள்ளது"),
    "bday.claim" to ("Claim Treat" to "பரிசு பெறு"),
    "bday.claimed" to ("Birthday treat BDAYTREAT applied & saved!" to "பிறந்தநாள் பரிசு BDAYTREAT சேர்க்கப்பட்டது!"),
    "bday.profileTitle" to ("Birthday / Craving Day" to "பிறந்தநாள் / சிறப்பு நாள்"),
    "bday.profileEmpty" to ("Set date to unlock your Birthday-Week freebie" to "பிறந்தநாள் வார இலவசத்தைப் பெற தேதியை அமைக்கவும்"),
    "bday.month" to ("Birth Month (1-12)" to "பிறந்த மாதம் (1-12)"),
    "bday.day" to ("Birth Day (1-31)" to "பிறந்த தேதி (1-31)"),

    // #34 Abandoned Cart Nudge
    "nudge.channel" to ("Cart Reminders" to "கூடை நினைவூட்டல்"),
    "nudge.title" to ("Your Sandos basket is waiting!" to "உங்கள் சாண்டோஸ் கூடை காத்திருக்கிறது!"),
    "nudge.body" to ("Complete your {amount} order direct with ₹0 platform fees" to "₹0 கட்டணத்துடன் உங்கள் {amount} ஆர்டரை முடிக்கவும்"),

    // #35 Care Tip & Micro-Issue Auto-Credit
    "care.title" to ("Chef's Care & Reheat Tip" to "சமையல்காரரின் பராமரிப்பு குறிப்பு"),
    "care.parotta" to ("Best enjoyed hot! Warm flaky parotta sando on a dry tawa for 45s per side." to "சூடாகச் சாப்பிடுங்கள்! தவா அல்லது ஏர்-ஃப்ரையரில் 45 விநாடி சூடாக்கினால் மொறுமொறுப்பு கூடும்."),
    "care.sando" to ("Best enjoyed fresh! Toast in an air-fryer or sandwich griller for 60s for peak crunch." to "சூடாகச் சாப்பிடுங்கள்! 60 விநாடிகள் கிரில் செய்தால் மொறுமொறு சுவை கிடைக்கும்."),
    "care.cooler" to ("Serve chilled with ice! Give the bottle a gentle swirl before pouring." to "குளிர்ச்சியாகப் பரிமாறுங்கள்! ஊற்றும் முன் பாட்டிலை மெதுவாகக் குலுக்கவும்."),
    "support.autoCreditBadge" to ("Instant Micro-Credit Eligible: ~{amount}" to "உடனடி வாலெட் கிரெடிட் தகுதி: ~{amount}"),

    // #36 Taste Lab
    "tastelab.title" to ("Sandos Taste Lab" to "சாண்டோஸ் சுவை ஆய்வகம்"),
    "tastelab.sub" to ("Vote for next month's Chennai test-kitchen drop" to "அடுத்த மாத சென்னை சிறப்பு உணவுக்கு வாக்களியுங்கள்"),
    "tastelab.secretOpen" to ("Secret Menu Unlocked" to "ரகசிய மெனு திறந்தது"),
    "tastelab.secretLocked" to ("Silver/Gold Secret Menu" to "சில்வர்/கோல்டு ரகசிய மெனு"),

    // #37 Eco Impact
    "eco.title" to ("{n} plastic cutlery sets saved" to "{n} பிளாஸ்டிக் கட்லரி செட்கள் சேமிக்கப்பட்டன"),
    "eco.sub" to ("Thank you for keeping cutlery skipped on direct Sandos orders" to "பிளாஸ்டிக் கட்லரி தவிர்த்ததற்கு நன்றி"),
    "eco.heroBadge" to ("Zero-Plastic Hero" to "பிளாஸ்டிக் தவிர்ப்பு வீரர்"),

    // #38 Group Split Who Paid Tracker
    "split.markPaid" to ("Mark Paid ✓" to "செலுத்தியதாக குறி ✓"),
    "split.markPending" to ("Pending ⏳" to "நிலுவையில் ⏳"),
    "split.nudgeWhatsapp" to ("Nudge on WhatsApp" to "WhatsApp நினைவூட்டல்"),

    // #39 Shared Cart Handoff
    "cart.handoff" to ("Hand Off My Cart" to "கூடையைப் பகிர்"),
    "cart.handoffSub" to ("Share a 1-tap link so a friend can inspect & pay for this exact cart" to "நண்பர் இந்தக் கூடையைப் பார்த்து கட்டணம் செலுத்த 1-தட்டு இணைப்பு"),

    // #40 Severe Allergen Hard Lock Shield
    "allergen.shieldTitle" to ("Allergen Hard Lock Shield" to "தீவிர அலர்ஜி பாதுகாப்புப் பூட்டு"),
    "allergen.shieldSub" to ("Blocks conflicting dishes with a lock & requires confirmation before adding" to "அலர்ஜி உணவுகளைப் பூட்டி, சேர்க்கும் முன் உறுதிப்படுத்தல் கேட்கும்"),
    "allergen.lockedBadge" to ("Allergen Lock" to "அலர்ஜி பூட்டு"),
    "allergen.lockTitle" to ("Severe Allergen Lock" to "தீவிர அலர்ஜி எச்சரிக்கை"),
    "allergen.lockBody" to ("{dish} contains {list}, which is on your Hard Lock Shield. Add anyway?" to "{dish}-ல் {list} உள்ளது (உங்கள் அலர்ஜி பூட்டில் உள்ளது). சேர்க்கவா?"),
    "allergen.override" to ("Yes, Add Anyway" to "ஆம், சேர்"),

    // #41 Rider Tipping
    "tip.title" to ("Tip Your Sandos Rider" to "ரைடருக்கு டிப்ஸ் கொடுங்கள்"),
    "tip.promise" to ("100% goes directly to your Sandos rider" to "100% தொகை நேரடியாக உங்கள் ரைடருக்குச் சேரும்"),
    "tip.custom" to ("Custom ₹" to "பிற தொகை ₹"),
    "tip.confirmed" to ("Tipped {amount} to your Sandos rider · 100% direct" to "ரைடருக்கு {amount} டிப்ஸ் வழங்கப்பட்டது · 100% நேரடி"),

    // ================================================================ MILESTONE 4 (#42-#54)
    // #42 Office Lunch Subscriptions
    "lunch.title" to ("Office Lunch Drop" to "அலுவலக மதிய உணவுத் திட்டம்"),
    "lunch.sub" to ("Recurring Mon–Fri drop · Skip or swap before 11 AM IST" to "திங்கள்–வெள்ளி தினசரி டெலிவரி · காலை 11 மணிக்குள் மாற்றலாம்"),
    "lunch.activeSub" to ("{slot} · {dish} · {place}" to "{slot} · {dish} · {place}"),
    "lunch.enable" to ("Activate Mon–Fri Lunch Drop" to "திங்கள்–வெள்ளி மதிய உணவை இயக்கு"),
    "lunch.slot" to ("Preferred Drop Slot" to "விருப்பமான நேரம்"),
    "lunch.dish" to ("Recurring Sando / Bowl" to "தினசரி சான்டோ / பவுல்"),
    "lunch.place" to ("Drop Address Label" to "டெலிவரி முகவரி"),
    "lunch.nextDrop" to ("Next drop: {date}" to "அடுத்த டெலிவரி: {date}"),
    "lunch.skipBtn" to ("Skip Next Drop" to "அடுத்ததைத் தவிர்க்கவும்"),
    "lunch.skippedBadge" to ("Skipped for {date}" to "{date} தவிர்க்கப்பட்டது"),
    "lunch.cutoffClosed" to ("After 11 AM IST cutoff — changes apply from next drop" to "காலை 11 மணிக்குப் பிறகு — அடுத்த டெலிவரியில் மாற்றப்படும்"),
    "lunch.saved" to ("Office lunch schedule updated" to "அலுவலக மதிய உணவுத் திட்டம் புதுப்பிக்கப்பட்டது"),

    // #43 Bulk Catering Mode
    "bulk.title" to ("Ordering for 10+? Corporate Bulk Mode" to "10+ பேருக்கு ஆர்டரா? மொத்த ஆர்டர்"),
    "bulk.sub" to ("10% off 10–24 items · 15% off 25+ items · Instant GST invoice" to "10–24 உணவுகளுக்கு 10% தள்ளுபடி · 25+ உணவுகளுக்கு 15% தள்ளுபடி"),
    "bulk.unlocked" to ("Bulk Tier Unlocked: {percent}% off (~{amount} est. saving)" to "மொத்த தள்ளுபடி: {percent}% (~{amount} சேமிப்பு)"),
    "bulk.packHint" to ("Individual labeled boxes + GSTIN billing enabled" to "தனித்தனி பெயரிடப்பட்ட பெட்டிகள் + GST பில் இயக்கப்பட்டது"),

    // #44 Off-Peak Happy Hour
    "happy.title" to ("Kitchen-Fill Happy Hour · {percent}% Off" to "ஹாப்பி ஹவர் சிறப்பு · {percent}% தள்ளுபடி"),
    "happy.sub" to ("2:30–5:30 PM IST off-peak specials · Fresh off the grill" to "பிற்பகல் 2:30–5:30 மணி சிறப்புச் சலுகை · சூடான தயாரிப்பு"),
    "happy.badge" to ("Happy Hour" to "ஹாப்பி ஹவர்"),

    // #45 Pre-Order Meal Planner
    "planner.openBtn" to ("Plan Today / Tomorrow" to "இன்று / நாளை திட்டமிடு"),
    "planner.title" to ("Pre-Order Meal Planner" to "முன்பதிவு நேர அட்டவணை"),
    "planner.today" to ("Today" to "இன்று"),
    "planner.tomorrow" to ("Tomorrow" to "நாளை"),
    "planner.empty" to ("No remaining slots for this day" to "இன்றைய நேரங்கள் முடிந்துவிட்டன"),
    "planner.picked" to ("Scheduled: {day} {time}" to "முன்பதிவு: {day} {time}"),

    // #46 Curbside Bike/Car Pickup
    "curbside.title" to ("Curbside: Bring to My Bike / Car" to "பைக் / காருக்கு நேராக டெலிவரி"),
    "curbside.hint" to ("Bike/Car colour & number (e.g. TN 09 Black Creta)" to "வாகன நிறம் & எண் (எ.கா. TN 09 கருப்பு கிரெட்டா)"),
    "curbside.arrivedBtn" to ("I'm in my Bike/Car" to "நான் பைக்/காரில் உள்ளேன்"),
    "curbside.badge" to ("Curbside: {vehicle}" to "வாகனம்: {vehicle}"),

    // #47 Weather-Aware Hero Shelf
    "weather.hotTitle" to ("Chennai Heat Beat · Chillers & Coolers" to "சென்னை வெயிலுக்கு குளிர் பானங்கள்"),
    "weather.hotSub" to ("Ice-cold shakes & light crisp bites to cool down" to "வெயிலைச் சமாளிக்க ஜில்லென்ற பானங்கள் & லைட் சான்டோஸ்"),
    "weather.rainyTitle" to ("Chennai Monsoon Comfort · Hot & Crispy" to "மழை நேரச் சூடான ருசி"),
    "weather.rainySub" to ("Flaky parotta sandos, pepper fries & hot chai comfort" to "சூடான பரோட்டா சான்டோஸ் & மழை நேர சிற்றுண்டிகள்"),
    "weather.breezyTitle" to ("Marina Breeze Picks · Evening Specials" to "மாலை நேர சிறப்புத் தேர்வுகள்"),
    "weather.breezySub" to ("Fresh-grilled evening favourites from our Chennai kitchen" to "சென்னை சமையலறையின் மாலை நேரச் சிறப்புகள்"),
    "weather.modeAuto" to ("Auto" to "தானியங்கி"),
    "weather.modeHot" to ("Hot Sun" to "வெயில்"),
    "weather.modeRainy" to ("Rainy" to "மழை"),
    "weather.profileTitle" to ("Weather Shelf Preview" to "வானிலை மெனு முன்னோட்டம்"),

    // #48 Dine-In Open Running Tab
    "tab.title" to ("Dine-In Open Running Tab" to "உணவக திறந்த பில்"),
    "tab.sub" to ("Table {table} · Current subtotal {amount} (+~{tax} GST)" to "டேபிள் {table} · தற்போதைய தொகை {amount} (+~{tax} GST)"),
    "tab.addMore" to ("Add More to Table" to "மேலும் உணவு சேர்"),
    "tab.sendCurrentCart" to ("Send Cart to Table Tab" to "கூடையை டேபிளில் சேர்"),
    "tab.settle" to ("Ask for Final Bill" to "இறுதி பில் கேட்கவும்"),
    "tab.settleSent" to ("Server notified to bring final table bill" to "இறுதி பில் கொண்டுவரப் பணியாளருக்குத் தெரிவிக்கப்பட்டது"),

    // #49 Last-Hour Zero-Waste Night Owl Box
    "nightOwl.title" to ("Zero-Waste Night Owl Box · 35% Off" to "நைட் அவுல் ஜீரோ-வேஸ்ட் பாக்ஸ் · 35% தள்ளுபடி"),
    "nightOwl.sub" to ("Last-hour fresh kitchen surplus before closing · Zero waste" to "கடைசி மணி நேரச் சிறப்பு விலை · உணவு வீணாவதைத் தடுக்க"),
    "nightOwl.cta" to ("Add Box · {price}" to "பாக்ஸ் சேர் · {price}"),
    "nightOwl.demoTitle" to ("Night Owl Box Demo Window" to "நைட் அவுல் பாக்ஸ் சோதனை நேரம்"),
    "nightOwl.demoSub" to ("Preview the 35%-off last-hour surplus box on Home" to "முகப்பில் 35% தள்ளுபடி நைட் அவுல் பாக்ஸைக் காட்டு"),

    // #50 Auto Low-Bandwidth Basement Lite Mode
    "lite.banner" to ("Basement Lite Mode active · HD images paused to load fast" to "பேஸ்மென்ட் லைட் பயன்முறை · வேகத்திற்காகப் படங்கள் நிறுத்தப்பட்டன"),
    "lite.turnOff" to ("Full Mode" to "முழு பயன்முறை"),
    "lite.profileTitle" to ("Basement Lite Bandwidth Mode" to "குறைந்த இணைய வேக லைட் பயன்முறை"),
    "lite.profileSub" to ("Skips heavy photos on slow connections (Auto < 450 kbps)" to "மெதுவான நெட்வொர்க்கில் படங்களைத் தவிர்த்து வேகமாக இயங்கும்"),
    "lite.off" to ("Off" to "ஆஃப்"),
    "lite.on" to ("On" to "ஆன்"),

    // #51 Monthly Corporate GST Invoice Bundle
    "gstBundle.title" to ("Monthly Corporate GST Bundle" to "மாதாந்திர GST பில் தொகுப்பு"),
    "gstBundle.sub" to ("Download all {n} non-cancelled invoices as one ZIP" to "{n} பில்களையும் ஒரே ZIP கோப்பாகப் பதிவிறக்கவும்"),
    "gstBundle.export" to ("Export GST ZIP" to "GST ZIP பதிவிறக்கு"),
    "gstBundle.exporting" to ("Preparing ZIP…" to "ZIP தயாராகிறது…"),
    "gstBundle.empty" to ("No invoices found for {month}" to "{month} மாதத்திற்கான பில்கள் இல்லை"),

    // #52 Live Kitchen Hygiene & Chef Proof
    "hygiene.title" to ("Kitchen Hygiene & Shift Chef" to "சமையலறை சுகாதாரம் & சமையல்காரர்"),
    "hygiene.badge" to ("Hygiene {score}% · Tap for Proof" to "சுகாதாரம் {score}% · விவரம் காண்க"),
    "hygiene.fssai" to ("FSSAI License: {n}" to "FSSAI உரிமம்: {n}"),
    "hygiene.sanitized" to ("Surface Sanitized: {time}" to "சமையலறை சுத்தம்: {time}"),
    "hygiene.oil" to ("Fresh Cooking Oil Verified: {time}" to "புதிய சமையல் எண்ணெய்: {time}"),
    "hygiene.chef" to ("On-Duty Shift Lead: {name}" to "பொறுப்பு சமையல்காரர்: {name}"),

    // #53 Digital Sandos Gift Vouchers
    "voucher.title" to ("Digital Sandos Gift Cards" to "சாண்டோஸ் டிஜிட்டல் பரிசு அட்டைகள்"),
    "voucher.sub" to ("Send instant ₹250 / ₹500 / ₹1,000 Chennai craving cards on WhatsApp" to "WhatsApp மூலம் ₹250 / ₹500 / ₹1,000 பரிசு அட்டை அனுப்புங்கள்"),
    "voucher.recipient" to ("Recipient Name" to "பெறுபவர் பெயர்"),
    "voucher.message" to ("Personal Note (optional)" to "வாழ்த்துச் செய்தி (விருப்பம்)"),
    "voucher.mintShare" to ("Create & Share Gift Card" to "பரிசு அட்டை உருவாக்கிப் பகிர்"),
    "voucher.redeemTitle" to ("Redeem a Gift Code" to "பரிசுக் குறியீட்டைப் பயன்படுத்து"),
    "voucher.codeHint" to ("SND-GIFT-XXXX" to "SND-GIFT-XXXX"),
    "voucher.redeemBtn" to ("Redeem" to "பயன்படுத்து"),
    "voucher.redeemedToast" to ("Redeemed {amount} Gift Card ({code})!" to "{amount} பரிசு அட்டை ({code}) சேர்க்கப்பட்டது!"),
    "voucher.invalid" to ("Invalid or already redeemed gift code" to "தவறான அல்லது ஏற்கனவே பயன்படுத்திய குறியீடு"),
    "voucher.shareBtn" to ("Share on WhatsApp" to "WhatsApp-ல் பகிர்"),

    // #54 Real Ingredients & Sourcing Drawer
    "sourcing.title" to ("Real Ingredients & TN Sourcing" to "உண்மையான மூலப்பொருட்கள் & தமிழ்நாடு கொள்முதல்"),
    "sourcing.sub" to ("Tap to inspect kitchen provenance & oil transparency" to "சமையலறை மூலப்பொருட்கள் & எண்ணெய் விவரங்களைக் காண தட்டவும்"),
)
