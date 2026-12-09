'use strict';

const express = require('express');
const authMiddleware = require('../middleware/auth');
const { listCourses } = require('../controllers/courseController');

const router = express.Router();

// GET /api/courses — butuh auth, sama seperti endpoint /api/auth/me
router.get('/', authMiddleware, listCourses);

module.exports = router;
