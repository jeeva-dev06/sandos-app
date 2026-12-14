/** Kitchen scheduling (sandos-backend v4.6.1) and audit fixes: English & Chennai Tamil (mirrors Android's StringsV35.kt). */
export const en35 = {
  'order.type.SCHEDULED': 'Scheduled',
  'order.type.BULK': 'Bulk',
  'tracker.status.UPCOMING': 'Scheduled',
  'tracker.upcomingHint': 'The kitchen starts your order at {time}',
  'tracker.upcomingNoTime': 'The kitchen will start your order closer to your slot',
  'tracker.scheduled': 'Scheduled for {time}',
  'live.stage.scheduled': 'Scheduled',
  'map.scheduled': 'Scheduled · {time}',
  'catering.maxHeadcount': 'Headcount can be at most 1000',
  'catering.maxDishes': 'Choose up to 20 dishes',
  'catering.dateRange': 'Pick an event date from tomorrow up to 90 days ahead',
  'cart.keptAfterError': 'Your cart is saved. Tap Place order to try again.',
} as const;

export const ta35: Record<keyof typeof en35, string> = {
  'order.type.SCHEDULED': 'முன்பதிவு',
  'order.type.BULK': 'மொத்தம்',
  'tracker.status.UPCOMING': 'திட்டமிடப்பட்டது',
  'tracker.upcomingHint': '{time}க்கு கிச்சன் உங்க ஆர்டரை ஆரம்பிக்கும்',
  'tracker.upcomingNoTime': 'உங்க நேரத்துக்கு முன்னாடி கிச்சன் ஆர்டரை ஆரம்பிக்கும்',
  'tracker.scheduled': '{time}க்கு முன்பதிவு',
  'live.stage.scheduled': 'திட்டமிடப்பட்டது',
  'map.scheduled': 'முன்பதிவு · {time}',
  'catering.maxHeadcount': 'அதிகபட்சம் 1000 பேர் வரை',
  'catering.maxDishes': 'அதிகபட்சம் 20 உணவுகள் வரை',
  'catering.dateRange': 'நாளை முதல் 90 நாட்களுக்குள் ஒரு தேதியை தேர்ந்தெடுக்கவும்',
  'cart.keptAfterError': 'உங்க கார்ட் பத்திரமா இருக்கு. மறுபடி முயற்சிக்க ஆர்டர் செய் தட்டுங்க.',
};
