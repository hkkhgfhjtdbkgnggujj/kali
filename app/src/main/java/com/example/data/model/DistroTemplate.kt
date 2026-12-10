package com.example.data.model

import androidx.compose.ui.graphics.Color

data class DistroTemplate(
    val id: String,
    val name: String,
    val version: String,
    val codename: String,
    val packageManager: String,
    val defaultHostname: String,
    val defaultUsername: String,
    val recommendedRamMb: Int,
    val minStorageMb: Int,
    val badgeCode: String,
    val accentColorHex: Long,
    val descriptionAr: String,
    val descriptionEn: String,
    val defaultPackages: List<String>,
    val categoryAr: String,
    val categoryEn: String
) {
    val accentColor: Color get() = Color(accentColorHex)
}

object DistroCatalog {
    val templates = listOf(
        DistroTemplate(
            id = "ubuntu-24.04",
            name = "Ubuntu",
            version = "24.04 LTS",
            codename = "Noble Numbat",
            packageManager = "apt",
            defaultHostname = "ubuntu-mobile",
            defaultUsername = "ubuntu",
            recommendedRamMb = 1024,
            minStorageMb = 2048,
            badgeCode = "UBU",
            accentColorHex = 0xFFE95420,
            descriptionAr = "أشهر توزيعة لينكس مستقرة للمطورين والمبتدئين مع مدير حزم APT ومستودعات شاملة.",
            descriptionEn = "Popular LTS distribution ideal for development, scripting, and everyday Linux workflows.",
            defaultPackages = listOf("bash", "coreutils", "nano", "curl", "python3"),
            categoryAr = "تطوير وعام",
            categoryEn = "General & Dev"
        ),
        DistroTemplate(
            id = "debian-12",
            name = "Debian",
            version = "12.8",
            codename = "Bookworm",
            packageManager = "apt",
            defaultHostname = "debian-box",
            defaultUsername = "debian",
            recommendedRamMb = 768,
            minStorageMb = 1536,
            badgeCode = "DEB",
            accentColorHex = 0xFFD70A53,
            descriptionAr = "العمود الفقري لكثير من الخوادم؛ توفر استقراراً عالياً وبنية نظيفة مع حزم APT.",
            descriptionEn = "Universal rock-solid Linux known for unmatched stability and clean APT packaging.",
            defaultPackages = listOf("bash", "coreutils", "nano", "git"),
            categoryAr = "خوادم واستقرار",
            categoryEn = "Server & Stable"
        ),
        DistroTemplate(
            id = "alpine-3.20",
            name = "Alpine Linux",
            version = "3.20",
            codename = "Edge-Stable",
            packageManager = "apk",
            defaultHostname = "alpine-sh",
            defaultUsername = "root",
            recommendedRamMb = 256,
            minStorageMb = 512,
            badgeCode = "ALP",
            accentColorHex = 0xFF38BDF8,
            descriptionAr = "توزيعة خفيفة جداً وسريعة الإقلاع تعتمد على musl و BusyBox مع مدير الحزم APK.",
            descriptionEn = "Ultra-lightweight container Linux built around musl libc, BusyBox, and fast APK packages.",
            defaultPackages = listOf("ash", "busybox", "nano", "curl"),
            categoryAr = "خفيفة وسريعة",
            categoryEn = "Lightweight"
        ),
        DistroTemplate(
            id = "kali-2024",
            name = "Kali Linux",
            version = "2024.4",
            codename = "Rolling",
            packageManager = "apt",
            defaultHostname = "kali-arm",
            defaultUsername = "kali",
            recommendedRamMb = 1536,
            minStorageMb = 3072,
            badgeCode = "KAL",
            accentColorHex = 0xFF367BF0,
            descriptionAr = "بيئة متخصصة في أمن الشبكات وفحص الأنظمة وتحليل الحزم عبر الطرفية.",
            descriptionEn = "Security auditing and network diagnostics distribution tailored for ARM devices.",
            defaultPackages = listOf("bash", "coreutils", "nano", "curl", "python3", "nmap-ncat"),
            categoryAr = "أمن وشبكات",
            categoryEn = "Security"
        ),
        DistroTemplate(
            id = "arch-arm",
            name = "Arch Linux ARM",
            version = "Rolling",
            codename = "Pacman",
            packageManager = "pacman",
            defaultHostname = "archphone",
            defaultUsername = "arch",
            recommendedRamMb = 1024,
            minStorageMb = 2048,
            badgeCode = "ARC",
            accentColorHex = 0xFF1793D1,
            descriptionAr = "توزيعة متجددة دائماً تمنحك تحكماً كاملاً بالنظام مع سرعة Pacman الفائقة.",
            descriptionEn = "Simple, rolling-release Linux giving you full control with the Pacman package manager.",
            defaultPackages = listOf("bash", "coreutils", "vim", "git"),
            categoryAr = "متقدم ومتجدد",
            categoryEn = "Rolling Release"
        ),
        DistroTemplate(
            id = "fedora-41",
            name = "Fedora",
            version = "41",
            codename = "Workstation",
            packageManager = "dnf",
            defaultHostname = "fedora-arm",
            defaultUsername = "fedora",
            recommendedRamMb = 1024,
            minStorageMb = 2560,
            badgeCode = "FED",
            accentColorHex = 0xFF51A2DA,
            descriptionAr = "توزيعة حديثة من مجتمع Red Hat تضم أحدث أدوات المطورين ومدير الحزم DNF.",
            descriptionEn = "Modern developer workstation Linux featuring DNF packaging and up-to-date toolchains.",
            defaultPackages = listOf("bash", "coreutils", "nano", "python3", "git"),
            categoryAr = "حديثة للمطورين",
            categoryEn = "Modern Dev"
        )
    )

    fun findById(id: String): DistroTemplate =
        templates.firstOrNull { it.id == id } ?: templates.first()
}
