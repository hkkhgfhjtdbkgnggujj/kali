package com.example.data.model

data class LinuxPackageInfo(
    val name: String,
    val version: String,
    val sizeKb: Int,
    val category: String,
    val descriptionAr: String,
    val descriptionEn: String,
    val isCore: Boolean = false
)

object LinuxPackageCatalog {
    val packages = listOf(
        LinuxPackageInfo(
            name = "bash",
            version = "5.2.21",
            sizeKb = 1840,
            category = "Shell",
            descriptionAr = "مفسر الأوامر القياسي GNU Bourne-Again Shell",
            descriptionEn = "GNU Bourne-Again Shell interpreter",
            isCore = true
        ),
        LinuxPackageInfo(
            name = "ash",
            version = "1.36.1",
            sizeKb = 320,
            category = "Shell",
            descriptionAr = "مفسر أوامر Almquist الخفيف المدمج في Alpine",
            descriptionEn = "Lightweight Almquist Shell for Alpine Linux",
            isCore = true
        ),
        LinuxPackageInfo(
            name = "busybox",
            version = "1.36.1",
            sizeKb = 840,
            category = "System",
            descriptionAr = "مجموعة أدوات يونكس المدمجة الخفيفة في ملف واحد",
            descriptionEn = "The Swiss Army Knife of Embedded Linux utilities",
            isCore = true
        ),
        LinuxPackageInfo(
            name = "coreutils",
            version = "9.4",
            sizeKb = 3200,
            category = "System",
            descriptionAr = "الأدوات الأساسية لإدارة الملفات والنصوص (ls, cp, mv, cat)",
            descriptionEn = "Essential file, shell, and text manipulation utilities",
            isCore = true
        ),
        LinuxPackageInfo(
            name = "nano",
            version = "7.2",
            sizeKb = 680,
            category = "Editor",
            descriptionAr = "محرر نصوص بسيط ومباشر داخل الطرفية",
            descriptionEn = "Friendly terminal text editor",
            isCore = false
        ),
        LinuxPackageInfo(
            name = "vim",
            version = "9.1",
            sizeKb = 4120,
            category = "Editor",
            descriptionAr = "محرر النصوص المتقدم للمبرمجين",
            descriptionEn = "Vi IMproved programmer's text editor"
        ),
        LinuxPackageInfo(
            name = "git",
            version = "2.44.0",
            sizeKb = 14800,
            category = "Dev",
            descriptionAr = "نظام إدارة النسخ والمستودعات البرمجية",
            descriptionEn = "Distributed version control system"
        ),
        LinuxPackageInfo(
            name = "curl",
            version = "8.7.1",
            sizeKb = 1120,
            category = "Network",
            descriptionAr = "أداة نقل البيانات وطلبات HTTP/HTTPS من سطر الأوامر",
            descriptionEn = "Command line tool for transferring data with URLs"
        ),
        LinuxPackageInfo(
            name = "python3",
            version = "3.12.3",
            sizeKb = 28500,
            category = "Dev",
            descriptionAr = "مفسر لغة بايثون وتشغيل السكربتات الحسابية",
            descriptionEn = "Interactive high-level Python 3 interpreter"
        ),
        LinuxPackageInfo(
            name = "nodejs",
            version = "20.14.0",
            sizeKb = 34200,
            category = "Dev",
            descriptionAr = "بيئة تشغيل JavaScript لسطر الأوامر والخوادم",
            descriptionEn = "JavaScript runtime built on V8 engine"
        ),
        LinuxPackageInfo(
            name = "htop",
            version = "3.3.0",
            sizeKb = 520,
            category = "Monitor",
            descriptionAr = "مراقب تفاعلي للعمليات واستهلاك المعالج والذاكرة",
            descriptionEn = "Interactive process & system resource viewer"
        ),
        LinuxPackageInfo(
            name = "tmux",
            version = "3.4",
            sizeKb = 890,
            category = "Shell",
            descriptionAr = "مقسم جلسات الطرفية لتشغيل مهام متعددة",
            descriptionEn = "Terminal multiplexer for managing multiple sessions"
        ),
        LinuxPackageInfo(
            name = "openssh",
            version = "9.7p1",
            sizeKb = 2940,
            category = "Network",
            descriptionAr = "عميل وخادم الاتصال الآمن SSH",
            descriptionEn = "Secure Shell client and daemon tools"
        ),
        LinuxPackageInfo(
            name = "sqlite3",
            version = "3.45.3",
            sizeKb = 1750,
            category = "Data",
            descriptionAr = "محرك قواعد بيانات SQLite خفيف لسطر الأوامر",
            descriptionEn = "Command-line interface for SQLite 3 databases"
        ),
        LinuxPackageInfo(
            name = "jq",
            version = "1.7.1",
            sizeKb = 640,
            category = "Data",
            descriptionAr = "معالج ومرشح نصوص JSON في الطرفية",
            descriptionEn = "Lightweight and flexible command-line JSON processor"
        ),
        LinuxPackageInfo(
            name = "nmap-ncat",
            version = "7.95",
            sizeKb = 2100,
            category = "Network",
            descriptionAr = "أدوات فحص الشبكات والمنافذ والاتصالات",
            descriptionEn = "Network discovery and port diagnostics utility"
        ),
        LinuxPackageInfo(
            name = "tree",
            version = "2.1.1",
            sizeKb = 210,
            category = "System",
            descriptionAr = "عرض بنية المجلدات والملفات بشكل شجري",
            descriptionEn = "Recursive directory listing in tree format"
        ),
        LinuxPackageInfo(
            name = "nginx",
            version = "1.26.0",
            sizeKb = 4600,
            category = "Server",
            descriptionAr = "خادم ويب وبروكسي عكسي عالي الأداء",
            descriptionEn = "High-performance HTTP web server & reverse proxy"
        )
    )

    fun findByName(name: String): LinuxPackageInfo? =
        packages.firstOrNull { it.name.equals(name, ignoreCase = true) }
}
