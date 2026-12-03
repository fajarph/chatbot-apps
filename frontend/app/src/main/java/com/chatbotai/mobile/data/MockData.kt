package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.AppNotification
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.Conversation
import com.chatbotai.mobile.data.model.Material
import com.chatbotai.mobile.data.model.MaterialIcon
import com.chatbotai.mobile.data.model.MaterialSection
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.model.NotificationIcon
import com.chatbotai.mobile.data.model.SearchHit

/** Demo content for the UI. Replace with backend data once the API exists. */
object MockData {

    val suggestions = listOf(
        "Jelaskan model OSI dengan sederhana",
        "Apa beda TCP dan UDP?",
        "Bantu aku latihan subnetting",
    )

    private val tcpThread = listOf(
        ChatMessage(role = MessageRole.User, text = "Apa beda TCP dan UDP?"),
        ChatMessage(
            role = MessageRole.Assistant,
            text = """
                ## Keandalan atau kecepatan?
                Keduanya mengantar data antar aplikasi, tapi dengan kompromi yang berbeda.

                **TCP · andal dan berurutan**
                Membuka koneksi, mengulang data yang hilang, dan mengantar byte sesuai urutan. Dipakai untuk halaman web dan transfer file.

                **UDP · datagram ringan**
                Tidak ada jaminan pengiriman atau urutan bawaan. Cocok untuk panggilan langsung dan game yang butuh latensi rendah.

                Anggap TCP seperti kiriman paket yang dilacak; UDP seperti pengumuman langsung.
            """.trimIndent(),
        ),
    )

    val conversations = listOf(
        Conversation(
            title = "TCP vs UDP, dijelaskan",
            preview = "Keandalan atau kecepatan? Yuk bandingkan.",
            time = "10.24",
            group = "Hari ini",
            thread = tcpThread,
        ),
        Conversation(
            title = "Memahami subnetting",
            preview = "Sebuah /26 membagi /24 jadi empat subnet sama besar.",
            time = "09.12",
            group = "Hari ini",
            thread = listOf(
                ChatMessage(
                    role = MessageRole.User,
                    text = "Bisa bagi 192.168.1.0/24 jadi empat subnet sama besar?",
                ),
                ChatMessage(
                    role = MessageRole.Assistant,
                    text = """
                        ## Empat subnet sama besar
                        Pinjam dua bit host untuk membuat empat jaringan /26.

                        **192.168.1.0/26**
                        Host .1 sampai .62

                        **192.168.1.64/26**
                        Host .65 sampai .126

                        **192.168.1.128/26**
                        Host .129 sampai .190

                        **192.168.1.192/26**
                        Host .193 sampai .254
                    """.trimIndent(),
                ),
            ),
        ),
        Conversation(
            title = "Tujuh lapisan OSI",
            preview = "Dari sinyal fisik sampai aplikasi.",
            time = "16.32",
            group = "Kemarin",
        ),
        Conversation(
            title = "Apa fungsi router?",
            preview = "Meneruskan packet antar jaringan.",
            time = "14.08",
            group = "Kemarin",
        ),
        Conversation(
            title = "Kilas balik keamanan singkat",
            preview = "Mulai dari kerahasiaan, integritas, dan ketersediaan.",
            time = "11.40",
            group = "Kemarin",
        ),
    )

    /** Sample index for the conversation search screen. */
    val searchHits = listOf(
        SearchHit(
            id = "hit-subnetting",
            title = "Memahami subnetting",
            snippet = "Subnet /26 punya 64 alamat; biasanya 62 yang bisa dipakai sebagai alamat host.",
            meta = "Hari ini · 09.12",
            conversation = conversations[1],
        ),
        SearchHit(
            id = "hit-cidr",
            title = "Latihan CIDR",
            snippet = "Membagi /24 jadi empat subnet sama besar menghasilkan empat jaringan /26.",
            meta = "Senin · 15.18",
            conversation = Conversation(
                title = "Latihan CIDR",
                preview = "Membagi /24 jadi empat subnet sama besar menghasilkan empat jaringan /26.",
                time = "15.18",
                group = "Senin",
                thread = listOf(
                    ChatMessage(
                        role = MessageRole.User,
                        text = "Bisa latihan CIDR pakai /24?",
                    ),
                    ChatMessage(
                        role = MessageRole.Assistant,
                        text = """
                            ## Mulai dari ukuran blok
                            /24 menyisakan delapan bit host, jadi tiap subnet memuat 256 alamat.

                            **Pinjam dua bit**
                            Empat jaringan /26, masing-masing 64 alamat.

                            **Pinjam tiga bit**
                            Delapan jaringan /27, masing-masing 32 alamat.
                        """.trimIndent(),
                    ),
                ),
            ),
        ),
        SearchHit(
            id = "hit-ip-basics",
            title = "Dasar-dasar pengalamatan IP",
            snippet = "Subnet mask menandai bit mana yang menunjukkan jaringan.",
            meta = "Minggu lalu · 10.06",
            conversation = Conversation(
                title = "Dasar-dasar pengalamatan IP",
                preview = "Subnet mask menandai bit mana yang menunjukkan jaringan.",
                time = "10.06",
                group = "Minggu lalu",
                thread = listOf(
                    ChatMessage(
                        role = MessageRole.User,
                        text = "Sebenarnya subnet mask itu buat apa?",
                    ),
                    ChatMessage(
                        role = MessageRole.Assistant,
                        text = """
                            ## Memisahkan jaringan dari host
                            Mask adalah deretan angka satu diikuti nol. Angka satu menandai bit jaringan.

                            **/24 · 255.255.255.0**
                            Tiga oktet pertama menunjukkan jaringan.

                            **/26 · 255.255.255.192**
                            Dua bit tambahan membuat empat jaringan yang lebih kecil.
                        """.trimIndent(),
                    ),
                ),
            ),
        ),
    )

    private val osiSections = listOf(
        MaterialSection(7, "Aplikasi", "Layanan jaringan untuk aplikasi"),
        MaterialSection(6, "Presentasi", "Format data, encoding, dan enkripsi"),
        MaterialSection(5, "Sesi", "Membuka dan mengelola sesi"),
        MaterialSection(4, "Transport", "Pengiriman end-to-end dan port"),
        MaterialSection(3, "Jaringan", "Pengalamatan logis dan routing"),
        MaterialSection(2, "Data link", "Frame dan pengiriman di link lokal"),
        MaterialSection(1, "Fisik", "Bit sebagai sinyal listrik, optik, atau radio"),
    )

    val materials = listOf(
        Material(
            id = "osi-model",
            title = "Model OSI",
            subtitle = "7 lapisan · baca 6 menit",
            summary = "Tujuh lapisan. Satu cara berguna untuk memahami bagaimana data bergerak di jaringan.",
            intro = "Model OSI adalah kerangka konseptual. Tiap lapisan punya tugas berbeda, mulai dari sinyal di kabel sampai layanan yang dipakai aplikasi.",
            icon = MaterialIcon.Layers,
            sections = osiSections,
            readMinutes = 6,
        ),
        Material(
            id = "tcp-ip",
            title = "TCP/IP",
            subtitle = "Protokol & transport · baca 5 menit",
            summary = "Tumpukan praktis yang sebenarnya menjalankan internet.",
            intro = "TCP/IP mengelompokkan protokol ke dalam empat lapisan dan jadi model di balik sebagian besar trafik nyata saat ini.",
            icon = MaterialIcon.Network,
            sections = listOf(
                MaterialSection(4, "Aplikasi", "HTTP, DNS, SMTP, dan kawan-kawan"),
                MaterialSection(3, "Transport", "Pengiriman TCP dan UDP"),
                MaterialSection(2, "Internet", "Pengalamatan IP dan routing"),
                MaterialSection(1, "Akses jaringan", "Frame di link lokal"),
            ),
            readMinutes = 5,
        ),
        Material(
            id = "ip-addressing",
            title = "Pengalamatan IP",
            subtitle = "IPv4 & IPv6 · baca 7 menit",
            summary = "Bagaimana perangkat mendapat identitas di jaringan.",
            intro = "Alamat IP mengidentifikasi satu antarmuka di jaringan. IPv4 memakai 32 bit; IPv6 memakai 128.",
            icon = MaterialIcon.MapPin,
            sections = listOf(
                MaterialSection(3, "Jaringan dan host", "Mask memisahkan bagian alamat"),
                MaterialSection(2, "Rentang privat", "10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16"),
                MaterialSection(1, "IPv6", "Delapan grup berisi empat digit hex"),
            ),
            readMinutes = 7,
        ),
        Material(
            id = "subnetting",
            title = "Subnetting",
            subtitle = "Mask & CIDR · baca 8 menit",
            summary = "Membagi satu jaringan jadi jaringan lebih kecil yang terencana.",
            intro = "Subnetting meminjam bit host untuk membuat lebih banyak jaringan dengan host yang lebih sedikit per jaringan.",
            icon = MaterialIcon.Subnetting,
            sections = listOf(
                MaterialSection(3, "Notasi CIDR", "/26 artinya 26 bit jaringan"),
                MaterialSection(2, "Host yang bisa dipakai", "2^bit host dikurangi dua"),
                MaterialSection(1, "Latihan", "Bagi /24 jadi empat jaringan /26"),
            ),
            readMinutes = 8,
        ),
        Material(
            id = "routing",
            title = "Perutean",
            subtitle = "Rute & penerusan · baca 6 menit",
            summary = "Bagaimana packet menemukan jalannya antar jaringan.",
            intro = "Router meneruskan packet memakai tabel routing yang dibangun dari rute terhubung, statis, dan dinamis.",
            icon = MaterialIcon.Route,
            sections = listOf(
                MaterialSection(3, "Prefix terpanjang", "Rute paling spesifik yang menang"),
                MaterialSection(2, "Metrik", "Hop, bandwidth, delay"),
                MaterialSection(1, "Rute default", "0.0.0.0/0 menangkap sisanya"),
            ),
            readMinutes = 6,
        ),
        Material(
            id = "network-security",
            title = "Keamanan Jaringan",
            subtitle = "Ancaman & pertahanan · baca 7 menit",
            summary = "Kerahasiaan, integritas, dan ketersediaan dalam praktik.",
            intro = "Keamanan dimulai dari tahu apa yang kamu lindungi dan siapa yang bisa mengaksesnya.",
            icon = MaterialIcon.Security,
            sections = listOf(
                MaterialSection(3, "Segmentasi", "Batasi apa yang boleh bicara dengan apa"),
                MaterialSection(2, "Enkripsi", "Lindungi data saat transit"),
                MaterialSection(1, "Pemantauan", "Kenali perubahan lebih awal"),
            ),
            readMinutes = 7,
        ),
    )

    val notifications = listOf(
        AppNotification(
            id = "n1",
            title = "Tambahkan rencana belajarmu",
            body = "RPS belum diunggah. Hubungkan rencanamu saat siap untuk konteks khusus mata kuliah.",
            time = "Baru saja",
            unread = true,
            icon = NotificationIcon.FilePlus,
        ),
        AppNotification(
            id = "n2",
            title = "Sedikit latihan, hasil besar",
            body = "Coba jelaskan subnet mask dengan kata-katamu sendiri. SiRPS bisa bantu menuntaskan.",
            time = "Hari ini · 09.00",
            unread = true,
            icon = NotificationIcon.Sparkles,
        ),
        AppNotification(
            id = "n3",
            title = "Ruangmu untuk bertanya",
            body = "Jelajahi panduan jaringan umum atau mulai percakapan pertamamu.",
            time = "Kemarin · 16.30",
            unread = false,
            icon = NotificationIcon.MessageSquare,
        ),
    )
}
