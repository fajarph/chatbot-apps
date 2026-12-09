const test = require('node:test');
const assert = require('node:assert/strict');

const {
  buildAvatarUrl,
  serializeUser,
  normalizeFocusCourse,
  normalizeFocusRpsDocumentId,
  detectAvatarMime,
} = require('../src/utils/userProfile');

test('buildAvatarUrl null bila belum punya avatar', () => {
  assert.equal(buildAvatarUrl({ id: 1, avatar_updated_at: null }), null);
  assert.equal(buildAvatarUrl({ id: 1 }), null);
  assert.equal(buildAvatarUrl(null), null);
});

test('buildAvatarUrl memakai epoch ms avatar_updated_at sebagai versi', () => {
  const date = new Date('2026-01-02T03:04:05.000Z');
  assert.equal(
    buildAvatarUrl({ id: 7, avatar_updated_at: date }),
    `/api/auth/avatar/7?v=${date.getTime()}`
  );
});

test('serializeUser memetakan kolom snake_case ke camelCase', () => {
  const user = serializeUser({
    id: 2,
    name: 'Siti',
    email: 'siti@example.com',
    role: 'student',
    created_at: '2026-01-01T00:00:00.000Z',
    focus_course: 'TIK',
    focus_rps_document_id: 4,
    avatar_updated_at: null,
  });

  assert.deepEqual(user, {
    id: 2,
    name: 'Siti',
    email: 'siti@example.com',
    role: 'student',
    created_at: '2026-01-01T00:00:00.000Z',
    focusCourse: 'TIK',
    focusRpsDocumentId: 4,
    avatarUrl: null,
  });
});

test('normalizeFocusCourse menerima null, trim string, tolak non-string & kepanjangan', () => {
  assert.deepEqual(normalizeFocusCourse(null), { ok: true, value: null });
  assert.deepEqual(normalizeFocusCourse(undefined), { ok: true, value: null });
  assert.deepEqual(normalizeFocusCourse('  TIK  '), { ok: true, value: 'TIK' });
  assert.deepEqual(normalizeFocusCourse('   '), { ok: true, value: null });

  const tooLong = normalizeFocusCourse('x'.repeat(161));
  assert.equal(tooLong.ok, false);
  assert.match(tooLong.message, /maksimal 160/);

  assert.equal(normalizeFocusCourse(123).ok, false);
});

test('normalizeFocusRpsDocumentId menerima angka bulat positif atau null', () => {
  assert.deepEqual(normalizeFocusRpsDocumentId(null), { ok: true, value: null });
  assert.deepEqual(normalizeFocusRpsDocumentId(4), { ok: true, value: 4 });
  assert.deepEqual(normalizeFocusRpsDocumentId('4'), { ok: true, value: 4 });
  assert.deepEqual(normalizeFocusRpsDocumentId('  '), { ok: true, value: null });

  assert.equal(normalizeFocusRpsDocumentId(0).ok, false);
  assert.equal(normalizeFocusRpsDocumentId(-1).ok, false);
  assert.equal(normalizeFocusRpsDocumentId(1.5).ok, false);
  assert.equal(normalizeFocusRpsDocumentId('abc').ok, false);
});

test('detectAvatarMime memakai magic bytes dan hanya menerima JPG/PNG/WEBP', () => {
  const jpeg = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]);
  const png = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d]);
  const webp = Buffer.from([
    0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50,
  ]);
  const gif = Buffer.from([0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00]);

  assert.equal(detectAvatarMime(jpeg), 'image/jpeg');
  assert.equal(detectAvatarMime(png), 'image/png');
  assert.equal(detectAvatarMime(webp), 'image/webp');
  assert.equal(detectAvatarMime(gif), null);
  assert.equal(detectAvatarMime(Buffer.from([0x00, 0x01])), null);
  assert.equal(detectAvatarMime(null), null);
});
