const test = require('node:test');
const assert = require('node:assert/strict');

const {
  detectSlideNumber,
  detectSlideNumbers,
} = require('../src/services/retrieval/queryPreprocessor');

test('mendeteksi satu nomor slide', () => {
  assert.deepEqual(detectSlideNumbers('jelaskan slide 17'), [17]);
  assert.equal(detectSlideNumber('jelaskan slide 17'), 17);
});

test('mendeteksi beberapa nomor slide dalam satu pertanyaan', () => {
  assert.deepEqual(detectSlideNumbers('pada slide 17 dan 18 membahas apa'), [17, 18]);
  assert.deepEqual(detectSlideNumbers('slide 14, 17, 36'), [14, 17, 36]);
  assert.deepEqual(detectSlideNumbers('halaman 5-7'), [5, 7]);
});

test('tidak salah menangkap angka tahun sebagai slide', () => {
  assert.deepEqual(detectSlideNumbers('mengapa tahun 1990 penting?'), []);
});
