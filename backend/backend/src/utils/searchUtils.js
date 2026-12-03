/**
 * Helper pencarian teks.
 *
 * `escapeLikePattern` mencegah karakter wildcard user (`%`, `_`, `\`) memperluas
 * hasil ILIKE. `buildSnippet` memotong teks di sekitar kecocokan agar respons
 * pencarian tetap ringan.
 */
const escapeLikePattern = (value) => String(value ?? '').replace(/[\\%_]/g, (char) => `\\${char}`);

const buildSnippet = (text, query, maxLength = 180) => {
  const source = String(text ?? '');

  if (source.length <= maxLength) {
    return source;
  }

  const lowerSource = source.toLowerCase();
  const lowerQuery = String(query ?? '').toLowerCase();
  const matchIndex = lowerQuery ? lowerSource.indexOf(lowerQuery) : -1;

  let start = matchIndex === -1
    ? 0
    : Math.max(0, matchIndex - Math.floor((maxLength - lowerQuery.length) / 2));
  const end = Math.min(source.length, start + maxLength);

  // Geser jendela ke kiri bila sudah menyentuh ujung teks.
  start = Math.max(0, end - maxLength);

  const prefix = start > 0 ? '…' : '';
  const suffix = end < source.length ? '…' : '';

  return `${prefix}${source.slice(start, end).trim()}${suffix}`;
};

module.exports = {
  escapeLikePattern,
  buildSnippet,
};
