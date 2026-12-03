const test = require('node:test');
const assert = require('node:assert/strict');

const { escapeLikePattern, buildSnippet } = require('../src/utils/searchUtils');

test('escapeLikePattern meng-escape %, _, dan backslash', () => {
  assert.equal(escapeLikePattern('50%_a\\b'), '50\\%\\_a\\\\b');
});

test('escapeLikePattern menangani nilai non-string', () => {
  assert.equal(escapeLikePattern(null), '');
  assert.equal(escapeLikePattern(undefined), '');
});

test('buildSnippet mengembalikan teks utuh bila masih pendek', () => {
  assert.equal(buildSnippet('subnetting dasar', 'subnet'), 'subnetting dasar');
});

test('buildSnippet memotong teks panjang di sekitar kecocokan', () => {
  const text = `${'a'.repeat(400)}subnetting${'b'.repeat(400)}`;
  const snippet = buildSnippet(text, 'subnetting', 100);

  assert.ok(snippet.length <= 102, `panjang snippet ${snippet.length}`);
  assert.ok(snippet.includes('subnetting'));
  assert.ok(snippet.startsWith('…'));
  assert.ok(snippet.endsWith('…'));
});

test('buildSnippet tetap aman bila kata kunci tidak ditemukan', () => {
  const text = 'z'.repeat(500);
  const snippet = buildSnippet(text, 'tidak-ada', 120);

  assert.equal(snippet.length, 121); // 120 karakter + elipsis di akhir
  assert.ok(snippet.endsWith('…'));
});
