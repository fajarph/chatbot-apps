const express = require('express');
const {
  getNotifications,
  readNotification,
  readAllNotifications,
} = require('../controllers/notificationController');
const authMiddleware = require('../middleware/auth');

const router = express.Router();

router.use(authMiddleware);

router.get('/', getNotifications);
router.post('/read-all', readAllNotifications);
router.patch('/:id/read', readNotification);

module.exports = router;
