const pool = require('./database');

const migrate = async () => {
  const client = await pool.connect();
  try {
    console.log('🔄 Menjalankan migrasi database...');

    await client.query(`
      CREATE TABLE IF NOT EXISTS users (
        id SERIAL PRIMARY KEY,
        name VARCHAR(100) NOT NULL,
        email VARCHAR(150) UNIQUE NOT NULL,
        password VARCHAR(255) NOT NULL,
        created_at TIMESTAMP DEFAULT NOW(),
        updated_at TIMESTAMP DEFAULT NOW()
      );
    `);

    await client.query(`ALTER TABLE users ADD COLUMN IF NOT EXISTS role VARCHAR(20) DEFAULT 'student' CHECK (role IN ('admin', 'student'));`);

    // Fitur fokus belajar (single RPS) + avatar profil. Kolom
    // `focus_rps_document_id` sengaja ditambahkan SETELAH tabel rps_documents
    // dibuat (lihat di bawah) karena butuh foreign key ke tabel tersebut.
    await client.query(`ALTER TABLE users ADD COLUMN IF NOT EXISTS focus_course VARCHAR(160);`);
    await client.query(`ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_mime VARCHAR(60);`);
    await client.query(`ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_data BYTEA;`);
    await client.query(`ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_updated_at TIMESTAMP;`);

    await client.query(`
      CREATE TABLE IF NOT EXISTS rps_documents (
        id SERIAL PRIMARY KEY,
        original_name VARCHAR(255) NOT NULL,
        file_name VARCHAR(255) NOT NULL,
        file_path VARCHAR(500),
        file_size INTEGER NOT NULL,
        mime_type VARCHAR(100) NOT NULL,
        extracted_text TEXT,
        parsed_json JSONB,
        uploaded_by INTEGER REFERENCES users(id) ON DELETE SET NULL,
        created_at TIMESTAMP DEFAULT NOW(),
        updated_at TIMESTAMP DEFAULT NOW()
      );
    `);

    // DB lama: `CREATE TABLE IF NOT EXISTS` tidak mengubah kolom yang sudah ada,
    // jadi NOT NULL pada file_path harus dilepas lewat ALTER. File diproses di
    // memori (multer memoryStorage) dan controller menyimpan `file_path: null`.
    await client.query(
      'ALTER TABLE rps_documents ALTER COLUMN file_path DROP NOT NULL;'
    );

    // FK fokus belajar harus setelah rps_documents ada.
    await client.query(`ALTER TABLE users ADD COLUMN IF NOT EXISTS focus_rps_document_id INTEGER REFERENCES rps_documents(id) ON DELETE SET NULL;`);

    await client.query(`
      CREATE TABLE IF NOT EXISTS chat_sessions (
        id SERIAL PRIMARY KEY,
        user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        title VARCHAR(255) DEFAULT 'Chat Baru',
        created_at TIMESTAMP DEFAULT NOW(),
        updated_at TIMESTAMP DEFAULT NOW()
      );
    `);

    await client.query(`
      CREATE TABLE IF NOT EXISTS chat_messages (
        id SERIAL PRIMARY KEY,
        session_id INTEGER NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
        sender VARCHAR(10) NOT NULL CHECK (sender IN ('user', 'bot')),
        message TEXT NOT NULL,
        created_at TIMESTAMP DEFAULT NOW()
      );
    `);

    // Idempotensi POST /api/chat (BE-07): client_message_id nullable, unik per
    // session + sender agar retry dengan id sama tidak membuat pesan ganda.
    await client.query(`
      ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS client_message_id VARCHAR(64);
      CREATE UNIQUE INDEX IF NOT EXISTS uq_chat_messages_client_user
        ON chat_messages (session_id, client_message_id)
        WHERE client_message_id IS NOT NULL AND sender = 'user';
      CREATE UNIQUE INDEX IF NOT EXISTS uq_chat_messages_client_bot
        ON chat_messages (session_id, client_message_id)
        WHERE client_message_id IS NOT NULL AND sender = 'bot';
    `);

    // Sitasi jawaban AI disimpan per pesan agar tetap tampil saat sesi dibuka
    // ulang. Sebelumnya source/references hanya ada di response POST /api/chat.
    await client.query(`
      ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS source VARCHAR(20);
      ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS "references" JSONB;
    `);

    // Index untuk performa query
    await client.query(`
      CREATE INDEX IF NOT EXISTS idx_chat_sessions_user_id ON chat_sessions(user_id);
      CREATE INDEX IF NOT EXISTS idx_chat_messages_session_id ON chat_messages(session_id);
    `);

    await client.query(`
      CREATE TABLE IF NOT EXISTS materials (
        id SERIAL PRIMARY KEY,
        title VARCHAR(255) NOT NULL,
        filename VARCHAR(255),
        file_path VARCHAR(500),
        content TEXT,
        created_at TIMESTAMP DEFAULT NOW(),
        updated_at TIMESTAMP DEFAULT NOW()
      );
    `);

    // Migrasi kolom untuk instalasi lama
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS filename VARCHAR(255);`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS file_path VARCHAR(500);`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS content TEXT;`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS content_tsv TSVECTOR;`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS file_type VARCHAR(20);`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS user_id INTEGER REFERENCES users(id) ON DELETE CASCADE;`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS conversation_id INTEGER REFERENCES chat_sessions(id) ON DELETE CASCADE;`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS uploaded_at TIMESTAMP DEFAULT NOW();`);
    await client.query(`ALTER TABLE materials ADD COLUMN IF NOT EXISTS is_global BOOLEAN DEFAULT FALSE;`);

    

    await client.query(`
      CREATE INDEX IF NOT EXISTS idx_materials_conversation_id ON materials(conversation_id);
      CREATE INDEX IF NOT EXISTS idx_materials_user_id ON materials(user_id);
      CREATE INDEX IF NOT EXISTS idx_materials_user_uploaded_at ON materials(user_id, uploaded_at);
    `);

    await client.query(`
      UPDATE materials SET uploaded_at = created_at WHERE uploaded_at IS NULL;
    `);

    await client.query(`
      CREATE INDEX IF NOT EXISTS idx_materials_content_tsv ON materials USING GIN(content_tsv);
    `);

    // Trigger full-text search pada title + content
    await client.query(`
      CREATE OR REPLACE FUNCTION materials_tsv_trigger() RETURNS trigger AS $$
      BEGIN
        NEW.content_tsv := to_tsvector('indonesian',
          COALESCE(NEW.title, '') || ' ' || COALESCE(NEW.content, ''));
        NEW.updated_at := NOW();
        RETURN NEW;
      END
      $$ LANGUAGE plpgsql;
    `);

    await client.query(`
      DROP TRIGGER IF EXISTS trg_materials_tsv ON materials;
      CREATE TRIGGER trg_materials_tsv
      BEFORE INSERT OR UPDATE OF title, content ON materials
      FOR EACH ROW EXECUTE FUNCTION materials_tsv_trigger();
    `);

    await client.query(`
      UPDATE materials
      SET content_tsv = to_tsvector('indonesian', COALESCE(title, '') || ' ' || COALESCE(content, ''))
      WHERE content IS NOT NULL AND content_tsv IS NULL;
    `);

    // Tabel material_chunks untuk RAG
    await client.query(`
      CREATE TABLE IF NOT EXISTS material_chunks (
        id SERIAL PRIMARY KEY,
        material_id INTEGER NOT NULL REFERENCES materials(id) ON DELETE CASCADE,
        chunk_index INTEGER NOT NULL,
        content TEXT NOT NULL,
        content_tsv TSVECTOR,
        created_at TIMESTAMP DEFAULT NOW(),
        UNIQUE(material_id, chunk_index)
      );
    `);

    await client.query(`ALTER TABLE material_chunks ADD COLUMN IF NOT EXISTS slide_number INTEGER;`);
    await client.query(`ALTER TABLE material_chunks ADD COLUMN IF NOT EXISTS slide_title VARCHAR(255);`);

    await client.query(`
      CREATE INDEX IF NOT EXISTS idx_material_chunks_material_id ON material_chunks(material_id);
      CREATE INDEX IF NOT EXISTS idx_material_chunks_content_tsv ON material_chunks USING GIN(content_tsv);
    `);

    await client.query(`
      CREATE OR REPLACE FUNCTION material_chunks_tsv_trigger() RETURNS trigger AS $$
      BEGIN
        NEW.content_tsv := to_tsvector('indonesian', COALESCE(NEW.content, ''));
        RETURN NEW;
      END
      $$ LANGUAGE plpgsql;
    `);

    await client.query(`
      DROP TRIGGER IF EXISTS trg_material_chunks_tsv ON material_chunks;
      CREATE TRIGGER trg_material_chunks_tsv
      BEFORE INSERT OR UPDATE OF content ON material_chunks
      FOR EACH ROW EXECUTE FUNCTION material_chunks_tsv_trigger();
    `);

    await client.query(`
      UPDATE material_chunks
      SET content_tsv = to_tsvector('indonesian', COALESCE(content, ''))
      WHERE content_tsv IS NULL;
    `);

    // Backfill: gabungkan chunk lama ke kolom content jika materials.content masih kosong
    await client.query(`
      UPDATE materials m
      SET content = sub.content_agg
      FROM (
        SELECT material_id,
               string_agg(content, E'\\n\\n' ORDER BY chunk_index) AS content_agg
        FROM material_chunks
        GROUP BY material_id
      ) sub
      WHERE m.id = sub.material_id
        AND (m.content IS NULL OR TRIM(m.content) = '');
    `);

    // Rechunk otomatis untuk materi lama yang belum punya chunk
    const { splitTextIntoChunks } = require('../services/chunkService');
    const materialsNeedChunk = await client.query(`
      SELECT id, content FROM materials
      WHERE content IS NOT NULL AND TRIM(content) != ''
        AND NOT EXISTS (
          SELECT 1 FROM material_chunks mc WHERE mc.material_id = materials.id
        )
    `);

    for (const row of materialsNeedChunk.rows) {
      const chunks = splitTextIntoChunks(row.content);
      for (let i = 0; i < chunks.length; i++) {
        await client.query(
          `INSERT INTO material_chunks (material_id, chunk_index, content)
           VALUES ($1, $2, $3)`,
          [row.id, i, chunks[i]]
        );
      }
    }

    if (materialsNeedChunk.rows.length > 0) {
      console.log(`  ↳ Rechunk ${materialsNeedChunk.rows.length} materi lama`);
    }

    // Tabel topik pembelajaran dari RPS
    await client.query(`
      CREATE TABLE IF NOT EXISTS rps_topics (
        id SERIAL PRIMARY KEY,
        rps_document_id INTEGER NOT NULL REFERENCES rps_documents(id) ON DELETE CASCADE,
        meeting_number INTEGER,
        topic_title VARCHAR(255) NOT NULL,
        sub_cpmk TEXT,
        cpmk TEXT,
        "references" TEXT,
        created_at TIMESTAMP DEFAULT NOW(),
        updated_at TIMESTAMP DEFAULT NOW()
      );
    `);

    await client.query(`
      CREATE INDEX IF NOT EXISTS idx_rps_topics_document_id ON rps_topics(rps_document_id);
    `);

    // Notifikasi in-app per user (materi selesai diproses, RPS baru, sapaan).
    await client.query(`
      CREATE TABLE IF NOT EXISTS notifications (
        id SERIAL PRIMARY KEY,
        user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        type VARCHAR(40) NOT NULL DEFAULT 'general',
        title VARCHAR(160) NOT NULL,
        body TEXT,
        data JSONB,
        is_read BOOLEAN NOT NULL DEFAULT FALSE,
        created_at TIMESTAMP DEFAULT NOW()
      );
      CREATE INDEX IF NOT EXISTS idx_notifications_user_created
        ON notifications(user_id, created_at DESC);
      CREATE INDEX IF NOT EXISTS idx_notifications_user_unread
        ON notifications(user_id) WHERE is_read = FALSE;
    `);

    // Gambar/figur dari dokumen materi (PDF/PPTX/DOCX). Bytes disimpan di
    // Postgres (bytea), bukan di disk; `images` pada chat_messages menyimpan
    // daftar gambar yang ditampilkan bersama jawaban bot.
    await client.query(`
      CREATE TABLE IF NOT EXISTS material_images (
        id SERIAL PRIMARY KEY,
        material_id INTEGER NOT NULL REFERENCES materials(id) ON DELETE CASCADE,
        page_number INTEGER,
        image_index INTEGER NOT NULL DEFAULT 0,
        mime_type VARCHAR(60) NOT NULL,
        width INTEGER,
        height INTEGER,
        byte_size INTEGER NOT NULL,
        data BYTEA NOT NULL,
        created_at TIMESTAMP DEFAULT NOW()
      );
      CREATE INDEX IF NOT EXISTS idx_material_images_material ON material_images(material_id, page_number);
      ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS images JSONB;
    `);

    console.log('✅ Migrasi database selesai!');
  } catch (err) {
    console.error('❌ Migrasi gagal:', err.message);
    throw err;
  } finally {
    client.release();
  }
};

migrate().then(() => process.exit(0)).catch(() => process.exit(1));
