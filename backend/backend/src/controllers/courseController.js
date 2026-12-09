'use strict';

const courseService = require('../services/courseService');

// GET /api/courses — katalog mata kuliah dari RPS aktif
const listCourses = async (_req, res) => {
  try {
    const courses = await courseService.listCourses();
    res.json({ courses });
  } catch (err) {
    console.error('List courses error:', err.message);
    res.status(500).json({ message: 'Gagal mengambil daftar mata kuliah' });
  }
};

module.exports = { listCourses };
