export const MAX_EDGE = 2048;

const SOF_MARKERS = new Set([
  0xc0, 0xc1, 0xc2, 0xc3, 0xc5, 0xc6, 0xc7, 0xc9, 0xca, 0xcb, 0xcd, 0xce, 0xcf,
]);
const APP1 = 0xe1;
const SOS = 0xda;
const EOI = 0xd9;

export function isAppJpeg(bytes: Uint8Array): boolean {
  if (bytes.length < 4 || bytes[0] !== 0xff || bytes[1] !== 0xd8) return false;
  let at = 2;
  while (at + 4 <= bytes.length) {
    if (bytes[at] !== 0xff) return false;
    const marker = bytes[at + 1];
    if (marker === 0xff) {
      at += 1;
      continue;
    }
    if (marker === SOS || marker === EOI) return false;
    const length = (bytes[at + 2] << 8) | bytes[at + 3];
    if (length < 2 || at + 2 + length > bytes.length) return false;
    if (marker === APP1) return false;
    if (SOF_MARKERS.has(marker)) {
      if (length < 7) return false;
      const height = (bytes[at + 5] << 8) | bytes[at + 6];
      const width = (bytes[at + 7] << 8) | bytes[at + 8];
      return (
        width > 0 &&
        height > 0 &&
        width <= MAX_EDGE &&
        height <= MAX_EDGE &&
        hasNoApp1Before(bytes, at + 2 + length)
      );
    }
    at += 2 + length;
  }
  return false;
}

function hasNoApp1Before(bytes: Uint8Array, from: number): boolean {
  let at = from;
  while (at + 4 <= bytes.length) {
    if (bytes[at] !== 0xff) return false;
    const marker = bytes[at + 1];
    if (marker === 0xff) {
      at += 1;
      continue;
    }
    if (marker === SOS) return true;
    if (marker === APP1 || marker === EOI) return false;
    const length = (bytes[at + 2] << 8) | bytes[at + 3];
    if (length < 2) return false;
    at += 2 + length;
  }
  return false;
}
