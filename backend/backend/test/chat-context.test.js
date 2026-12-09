const test = require('node:test');
const assert = require('node:assert/strict');

const {
  buildInternalContext,
  normalizeFocusCourse,
} = require('../src/utils/chatContext');

test('normalizeFocusCourse: kosong menjadi null', () => {
  assert.equal(normalizeFocusCourse(undefined), null);
  assert.equal(normalizeFocusCourse(null), null);
  assert.equal(normalizeFocusCourse('   '), null);
  assert.equal(normalizeFocusCourse(123), null);
  assert.equal(normalizeFocusCourse('  TIK  '), 'TIK');
});

test('buildInternalContext null bila tidak ada topik maupun fokus', () => {
  assert.equal(buildInternalContext(), null);
  assert.equal(buildInternalContext({}), null);
  assert.equal(buildInternalContext({ topic: null, focusCourse: '' }), null);
});

test('buildInternalContext menambah baris fokus ke blok topik yang sudah ada', () => {
  const block = buildInternalContext({
    topic: {
      title: 'Subnetting',
      meeting_number: 3,
      cpmk: null,
      sub_cpmk: 'Sub-CPMK 2: menjelaskan pembagian subnet',
    },
    focusCourse: 'Teknologi Informasi dan Komunikasi',
  });

  assert.ok(block.includes('Topik: Subnetting'));
  assert.ok(block.includes('Pertemuan 3'));
  assert.ok(block.includes('Target Pembelajaran'));
  assert.ok(block.includes('Mata kuliah fokus pengguna: Teknologi Informasi dan Komunikasi'));
  assert.ok(
    block.indexOf('Mata kuliah fokus pengguna') > block.indexOf('Target Pembelajaran'),
    'baris fokus harus setelah bagian topik'
  );
});

test('buildInternalContext hanya berisi fokus bila topik tidak ada', () => {
  assert.equal(
    buildInternalContext({ focusCourse: 'TIK' }),
    'Mata kuliah fokus pengguna: TIK'
  );
});
