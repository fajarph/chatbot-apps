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
        "Explain the OSI model simply",
        "How does TCP differ from UDP?",
        "Help me practice subnetting",
    )

    private val tcpThread = listOf(
        ChatMessage(role = MessageRole.User, text = "How does TCP differ from UDP?"),
        ChatMessage(
            role = MessageRole.Assistant,
            text = """
                ## Reliability or speed?
                Both carry data between applications, but they make different trade-offs.

                **TCP · reliable and ordered**
                Establishes a connection, retries lost data and delivers bytes in order. Used for web pages and file transfers.

                **UDP · lightweight datagrams**
                No built-in delivery or ordering guarantees. Useful for live calls and games where low latency matters.

                Think of TCP as tracked delivery; UDP as a live announcement.
            """.trimIndent(),
        ),
    )

    val conversations = listOf(
        Conversation(
            title = "TCP vs UDP, explained",
            preview = "Reliability or speed? Let's compare.",
            time = "10:24 AM",
            group = "Today",
            thread = tcpThread,
        ),
        Conversation(
            title = "Making sense of subnetting",
            preview = "A /26 splits a /24 into four equal subnets.",
            time = "9:12 AM",
            group = "Today",
            thread = listOf(
                ChatMessage(
                    role = MessageRole.User,
                    text = "Can you split 192.168.1.0/24 into four equal subnets?",
                ),
                ChatMessage(
                    role = MessageRole.Assistant,
                    text = """
                        ## Four equal subnets
                        Borrow two host bits to create four /26 networks.

                        **192.168.1.0/26**
                        Hosts .1 to .62

                        **192.168.1.64/26**
                        Hosts .65 to .126

                        **192.168.1.128/26**
                        Hosts .129 to .190

                        **192.168.1.192/26**
                        Hosts .193 to .254
                    """.trimIndent(),
                ),
            ),
        ),
        Conversation(
            title = "The seven OSI layers",
            preview = "From physical signals to applications.",
            time = "4:32 PM",
            group = "Yesterday",
        ),
        Conversation(
            title = "What does a router do?",
            preview = "Forwarding packets between networks.",
            time = "2:08 PM",
            group = "Yesterday",
        ),
        Conversation(
            title = "A quick security refresher",
            preview = "Start with confidentiality, integrity and availability.",
            time = "11:40 AM",
            group = "Yesterday",
        ),
    )

    /** Sample index for the conversation search screen. */
    val searchHits = listOf(
        SearchHit(
            id = "hit-subnetting",
            title = "Making sense of subnetting",
            snippet = "A /26 subnet has 64 addresses; 62 are usually usable host addresses.",
            meta = "Today · 9:12 AM",
            conversation = conversations[1],
        ),
        SearchHit(
            id = "hit-cidr",
            title = "Practice with CIDR",
            snippet = "Splitting a /24 into four equal subnets gives four /26 networks.",
            meta = "Monday · 3:18 PM",
            conversation = Conversation(
                title = "Practice with CIDR",
                preview = "Splitting a /24 into four equal subnets gives four /26 networks.",
                time = "3:18 PM",
                group = "Monday",
                thread = listOf(
                    ChatMessage(
                        role = MessageRole.User,
                        text = "Can we practice CIDR with a /24?",
                    ),
                    ChatMessage(
                        role = MessageRole.Assistant,
                        text = """
                            ## Start with the block size
                            A /24 leaves eight host bits, so each subnet holds 256 addresses.

                            **Borrow two bits**
                            Four /26 networks, 64 addresses each.

                            **Borrow three bits**
                            Eight /27 networks, 32 addresses each.
                        """.trimIndent(),
                    ),
                ),
            ),
        ),
        SearchHit(
            id = "hit-ip-basics",
            title = "IP addressing basics",
            snippet = "The subnet mask marks which bits identify the network.",
            meta = "Last week · 10:06 AM",
            conversation = Conversation(
                title = "IP addressing basics",
                preview = "The subnet mask marks which bits identify the network.",
                time = "10:06 AM",
                group = "Last week",
                thread = listOf(
                    ChatMessage(
                        role = MessageRole.User,
                        text = "What does a subnet mask actually do?",
                    ),
                    ChatMessage(
                        role = MessageRole.Assistant,
                        text = """
                            ## Splitting network from host
                            The mask is a run of ones followed by zeros. The ones mark the network bits.

                            **/24 · 255.255.255.0**
                            The first three octets identify the network.

                            **/26 · 255.255.255.192**
                            Two extra bits create four smaller networks.
                        """.trimIndent(),
                    ),
                ),
            ),
        ),
    )

    private val osiSections = listOf(
        MaterialSection(7, "Application", "Network services for applications"),
        MaterialSection(6, "Presentation", "Data formats, encoding and encryption"),
        MaterialSection(5, "Session", "Establishes and manages sessions"),
        MaterialSection(4, "Transport", "End-to-end delivery and ports"),
        MaterialSection(3, "Network", "Logical addressing and routing"),
        MaterialSection(2, "Data link", "Frames and local-link delivery"),
        MaterialSection(1, "Physical", "Bits as electrical, optical or radio signals"),
    )

    val materials = listOf(
        Material(
            id = "osi-model",
            title = "OSI Model",
            subtitle = "7 layers · 6 min read",
            summary = "Seven layers. One useful way to understand how data moves through a network.",
            intro = "The OSI model is a conceptual framework. Each layer has a different job, from signals on a cable to services an app uses.",
            icon = MaterialIcon.Layers,
            sections = osiSections,
            readMinutes = 6,
        ),
        Material(
            id = "tcp-ip",
            title = "TCP/IP",
            subtitle = "Protocols & transport · 5 min read",
            summary = "The practical stack the internet actually runs on.",
            intro = "TCP/IP groups protocols into four layers and is the model behind most real traffic today.",
            icon = MaterialIcon.Network,
            sections = listOf(
                MaterialSection(4, "Application", "HTTP, DNS, SMTP and friends"),
                MaterialSection(3, "Transport", "TCP and UDP delivery"),
                MaterialSection(2, "Internet", "IP addressing and routing"),
                MaterialSection(1, "Network access", "Frames on the local link"),
            ),
            readMinutes = 5,
        ),
        Material(
            id = "ip-addressing",
            title = "IP Addressing",
            subtitle = "IPv4 & IPv6 · 7 min read",
            summary = "How devices get an identity on a network.",
            intro = "An IP address identifies an interface on a network. IPv4 uses 32 bits; IPv6 uses 128.",
            icon = MaterialIcon.MapPin,
            sections = listOf(
                MaterialSection(3, "Network and host", "The mask splits the address"),
                MaterialSection(2, "Private ranges", "10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16"),
                MaterialSection(1, "IPv6", "Eight groups of four hex digits"),
            ),
            readMinutes = 7,
        ),
        Material(
            id = "subnetting",
            title = "Subnetting",
            subtitle = "Masks & CIDR · 8 min read",
            summary = "Splitting one network into smaller, deliberate ones.",
            intro = "Subnetting borrows host bits to create more networks with fewer hosts each.",
            icon = MaterialIcon.Subnetting,
            sections = listOf(
                MaterialSection(3, "CIDR notation", "/26 means 26 network bits"),
                MaterialSection(2, "Usable hosts", "2^host bits minus two"),
                MaterialSection(1, "Practice", "Split a /24 into four /26 networks"),
            ),
            readMinutes = 8,
        ),
        Material(
            id = "routing",
            title = "Routing",
            subtitle = "Paths & forwarding · 6 min read",
            summary = "How packets find their way between networks.",
            intro = "Routers forward packets using a routing table built from connected, static and dynamic routes.",
            icon = MaterialIcon.Route,
            sections = listOf(
                MaterialSection(3, "Longest prefix", "The most specific route wins"),
                MaterialSection(2, "Metrics", "Hops, bandwidth, delay"),
                MaterialSection(1, "Default route", "0.0.0.0/0 catches the rest"),
            ),
            readMinutes = 6,
        ),
        Material(
            id = "network-security",
            title = "Network Security",
            subtitle = "Threats & defenses · 7 min read",
            summary = "Confidentiality, integrity and availability in practice.",
            intro = "Security starts with knowing what you are protecting and who can reach it.",
            icon = MaterialIcon.Security,
            sections = listOf(
                MaterialSection(3, "Segmentation", "Limit what can talk to what"),
                MaterialSection(2, "Encryption", "Protect data in transit"),
                MaterialSection(1, "Monitoring", "Notice changes early"),
            ),
            readMinutes = 7,
        ),
    )

    val notifications = listOf(
        AppNotification(
            id = "n1",
            title = "Add your learning plan",
            body = "No RPS uploaded. Connect your plan when you're ready for course-specific context.",
            time = "Just now",
            unread = true,
            icon = NotificationIcon.FilePlus,
        ),
        AppNotification(
            id = "n2",
            title = "A little practice goes a long way",
            body = "Try explaining a subnet mask in your own words. NETBOT can help you work through it.",
            time = "Today · 9:00 AM",
            unread = true,
            icon = NotificationIcon.Sparkles,
        ),
        AppNotification(
            id = "n3",
            title = "Your space for questions",
            body = "Explore the general networking guides or start your first conversation.",
            time = "Yesterday · 4:30 PM",
            unread = false,
            icon = NotificationIcon.MessageSquare,
        ),
    )
}
