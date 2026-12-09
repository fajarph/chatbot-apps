const test = require('node:test');
const assert = require('node:assert/strict');

const {
  parseCourseIdentity,
  createCourseService,
} = require('../src/services/courseService');

const SAMPLE_TEXT = `Nama Mata Kuliah : Teknologi Informasi dan Komunikasi   Nomor Kode/ SKS : 221000001/ 3 SKS
Semester : 3
III. Rancangan Interaksi`;

test('parseCourseIdentity mem-parse nama, kode, sks, semester, dan meetings', () => {
  const course = parseCourseIdentity(SAMPLE_TEXT, { id: 4, meetings: 14 });

  assert.deepEqual(course, {
    id: 4,
    name: 'Teknologi Informasi dan Komunikasi',
    code: '221000001',
    sks: 3,
    semester: 3,
    meetings: 14,
    isAvailable: true,
  });
});

test('parseCourseIdentity memberi null saat identitas tidak terbaca', () => {
  const course = parseCourseIdentity('dokumen tanpa identitas mata kuliah', {
    id: 9,
    meetings: 0,
  });

  assert.equal(course.name, null);
  assert.equal(course.code, null);
  assert.equal(course.sks, null);
  assert.equal(course.semester, null);
  assert.equal(course.meetings, 0);
  assert.equal(course.isAvailable, false);
});

test('parseCourseIdentity: semester null bila tidak ada angka', () => {
  const course = parseCourseIdentity(
    'Nama Mata Kuliah : Jaringan Komputer   Nomor Kode/ SKS : 221000002/ 2 SKS\nSemester Gasal',
    { id: 1, meetings: 16 }
  );

  assert.equal(course.name, 'Jaringan Komputer');
  assert.equal(course.code, '221000002');
  assert.equal(course.sks, 2);
  assert.equal(course.semester, null);
  assert.equal(course.meetings, 16);
});

test('listCourses memetakan RPS terbaru menjadi tepat satu course', async () => {
  const service = createCourseService({
    getLatestRpsDocument: async () => ({ id: 4, extracted_text: SAMPLE_TEXT }),
    countTopics: async () => 14,
  });

  const courses = await service.listCourses();

  assert.equal(courses.length, 1);
  assert.deepEqual(courses[0], {
    id: 4,
    name: 'Teknologi Informasi dan Komunikasi',
    code: '221000001',
    sks: 3,
    semester: 3,
    meetings: 14,
    isAvailable: true,
  });
});

test('listCourses mengembalikan array kosong bila belum ada RPS', async () => {
  const service = createCourseService({
    getLatestRpsDocument: async () => null,
    countTopics: async () => 0,
  });

  assert.deepEqual(await service.listCourses(), []);
});

test('listCourses tidak mengarang course saat identitas RPS gagal di-parse', async () => {
  const service = createCourseService({
    getLatestRpsDocument: async () => ({ id: 12, extracted_text: 'teks acak' }),
    countTopics: async () => 3,
  });

  assert.deepEqual(await service.listCourses(), []);
});

test('listCourses tidak mengembalikan course tanpa nama (kontrak klien non-null)', async () => {
  const service = createCourseService({
    getLatestRpsDocument: async () => ({
      id: 13,
      extracted_text: 'Nomor Kode/ SKS : 221000009/ 3 SKS',
    }),
    countTopics: async () => 4,
  });

  assert.deepEqual(await service.listCourses(), []);
});
