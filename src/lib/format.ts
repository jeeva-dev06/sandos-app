/** Indian digit grouping: 1234567 → "12,34,567". */
function groupIndian(intPart: string): string {
  if (intPart.length <= 3) return intPart;
  const last3 = intPart.slice(-3);
  const rest = intPart.slice(0, -3).replace(/\B(?=(\d{2})+(?!\d))/g, ',');
  return `${rest},${last3}`;
}

/** ₹ formatting — whole rupees stay whole, paise show two decimals. */
export function formatINR(amount: number): string {
  const negative = amount < 0;
  const abs = Math.round(Math.abs(amount) * 100) / 100;
  const isWhole = Number.isInteger(abs);
  const [i, d] = abs.toFixed(isWhole ? 0 : 2).split('.');
  const body = `₹${groupIndian(i ?? '0')}${d ? `.${d}` : ''}`;
  return negative ? `−${body}` : body;
}

export function formatPhone(phone: string): string {
  return phone.length === 10 ? `+91 ${phone.slice(0, 5)} ${phone.slice(5)}` : phone;
}

/** "#S-001" style token label. */
export function formatToken(token: string): string {
  return token.startsWith('#') ? token : `#${token}`;
}

export function pluralize(n: number, one: string, many = `${one}s`): string {
  return `${n} ${n === 1 ? one : many}`;
}
