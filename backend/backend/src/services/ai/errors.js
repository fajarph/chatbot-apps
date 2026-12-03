const { SAFE_AI_MESSAGE } = require('../../config/ai');

/**
 * Error provider-agnostik untuk seluruh layer AI.
 *
 * `publicMessage` adalah satu-satunya teks yang boleh dikirim ke klien.
 * `message` (internal) hanya untuk log server.
 */
class AIError extends Error {
  constructor(internalMessage, statusCode = 502, publicMessage = SAFE_AI_MESSAGE, retryable) {
    super(internalMessage);
    this.name = 'AIError';
    this.statusCode = statusCode;
    this.publicMessage = publicMessage;

    if (retryable !== undefined) {
      this.retryable = retryable;
    }
  }
}

module.exports = {
  AIError,
};
