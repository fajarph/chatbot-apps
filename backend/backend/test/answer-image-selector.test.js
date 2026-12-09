'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const {
  hasImageIntent,
  buildImageCaption,
  selectAnswerImages,
  MAX_ANSWER_IMAGES,
  MAX_ANSWER_IMAGES_WITHOUT_INTENT,
} = require('../src/utils/answerImageSelector');

const chunks = [
  { materialId: 7, slideNumber: 3, materialTitle: 'Materi Pertemuan 6' },
  { materialId: 7, slideNumber: 3, materialTitle: 'Materi Pertemuan 6' },
  { materialId: 8, slideNumber: 10, materialTitle: 'Materi Pertemuan 9' },
];

const images = [
  { id: 1, materialId: 7, materialTitle: 'Materi Pertemuan 6', pageNumber: 3, imageIndex: 0 },
  { id: 2, materialId: 7, materialTitle: 'Materi Pertemuan 6', pageNumber: 1, imageIndex: 0 },
  { id: 3, materialId: 7, materialTitle: 'Materi Pertemuan 6', pageNumber: 5, imageIndex: 0 },
  { id: 4, materialId: 8, materialTitle: 'Materi Pertemuan 9', pageNumber: 10, imageIndex: 0 },
  { id: 5, materialId: 8, materialTitle: 'Materi Pertemuan 9', pageNumber: 2, imageIndex: 0 },
  { id: 6, materialId: 99, materialTitle: 'Materi Tidak Dikutip', pageNumber: 3, imageIndex: 0 },
];

test('hasImageIntent mengenali kata kunci gambar bahasa Indonesia', () => {
  ['tampilkan gambar diagramnya', 'Tunjukkan skema jaringan', 'contoh gambar topologi', 'ada ilustrasi?', 'peta konsep'].forEach(
    (question) => assert.equal(hasImageIntent(question), true, question)
  );

  ['apa itu TCP?', 'jelaskan pertemuan 6', ''].forEach((question) =>
    assert.equal(hasImageIntent(question), false, question)
  );
});

test('buildImageCaption memakai judul materi + halaman', () => {
  assert.equal(buildImageCaption('Materi Pertemuan 6', 3), 'Materi Pertemuan 6 · Halaman 3');
  assert.equal(buildImageCaption('Materi Pertemuan 6', null), 'Materi Pertemuan 6');
  assert.equal(buildImageCaption(null, 3), 'Halaman 3');
  assert.equal(buildImageCaption(null, null), 'Gambar materi');
});

test('tanpa niat gambar: maksimal 2 dan hanya halaman yang dikutip', () => {
  const selected = selectAnswerImages({ question: 'jelaskan materi ini', chunks, images });

  assert.equal(selected.length, MAX_ANSWER_IMAGES_WITHOUT_INTENT);
  assert.deepEqual(selected.map((image) => image.id), [1, 4]);
  // Gambar dari materi yang tidak dikutip tidak pernah ikut.
  assert.equal(selected.some((image) => image.materialId === 99), false);
});

test('tanpa niat gambar: gambar tanpa nomor halaman tidak diambil', () => {
  const selected = selectAnswerImages({
    question: 'jelaskan materi ini',
    chunks: [{ materialId: 7, slideNumber: 3 }],
    images: [{ id: 10, materialId: 7, pageNumber: null, materialTitle: 'A' }],
  });

  assert.deepEqual(selected, []);
});

test('dengan niat gambar: halaman yang dikutip dulu, lalu halaman paling awal, cap 4', () => {
  const selected = selectAnswerImages({ question: 'tampilkan gambar diagramnya', chunks, images });

  assert.equal(selected.length, MAX_ANSWER_IMAGES);
  assert.deepEqual(selected.map((image) => image.id), [1, 4, 2, 5]);
  assert.equal(selected.some((image) => image.materialId === 99), false);
});

test('payload gambar mengikuti kontrak klien', () => {
  const selected = selectAnswerImages({
    question: 'tampilkan gambar',
    chunks: [{ materialId: 7, slideNumber: 3 }],
    images: [{ id: 12, materialId: 7, pageNumber: 3, imageIndex: 0, materialTitle: 'Materi Pertemuan 6' }],
  });

  assert.deepEqual(selected, [
    {
      id: 12,
      materialId: 7,
      url: '/api/materials/7/images/12',
      caption: 'Materi Pertemuan 6 · Halaman 3',
      pageNumber: 3,
    },
  ]);
});

test('tanpa chunk yang dikutip tidak ada gambar yang dipilih', () => {
  assert.deepEqual(selectAnswerImages({ question: 'tampilkan gambar', chunks: [], images }), []);
  assert.deepEqual(
    selectAnswerImages({ question: 'tampilkan gambar', chunks: [{ materialTitle: 'tanpa id' }], images }),
    []
  );
});

test('gambar duplikat tidak dikirim dua kali', () => {
  const selected = selectAnswerImages({
    question: 'tampilkan gambar',
    chunks: [{ materialId: 7, slideNumber: 3 }],
    images: [
      { id: 1, materialId: 7, pageNumber: 3, imageIndex: 0 },
      { id: 1, materialId: 7, pageNumber: 3, imageIndex: 0 },
    ],
  });

  assert.equal(selected.length, 1);
});
