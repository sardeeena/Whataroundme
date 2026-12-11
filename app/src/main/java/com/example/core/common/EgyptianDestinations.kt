package com.example.core.common

import com.example.core.model.Destination
import com.example.core.model.GeoBoundingBox
import com.example.core.model.GeoPoint

object EgyptianDestinations {
    val all: List<Destination> = listOf(
        Destination(
            id = "cairo",
            nameEn = "Cairo",
            nameAr = "القاهرة",
            countryCode = "EG",
            regionEn = "Greater Cairo",
            regionAr = "القاهرة الكبرى",
            center = GeoPoint(30.0444, 31.2357),
            boundingBox = GeoBoundingBox(29.92, 31.12, 30.16, 31.42),
            defaultZoom = 12.0,
            descriptionEn = "Historic capital on the Nile, home to Islamic Cairo, museums, and Zamalek dining.",
            descriptionAr = "العاصمة التاريخية على ضفاف النيل، تضم القاهرة الإسلامية والمتاحف والزمالك."
        ),
        Destination(
            id = "giza",
            nameEn = "Giza",
            nameAr = "الجيزة",
            countryCode = "EG",
            regionEn = "Greater Cairo",
            regionAr = "القاهرة الكبرى",
            center = GeoPoint(29.9792, 31.1342),
            boundingBox = GeoBoundingBox(29.92, 31.05, 30.05, 31.23),
            defaultZoom = 12.2,
            descriptionEn = "Home to the Great Pyramids, the Sphinx, and the Grand Egyptian Museum.",
            descriptionAr = "موطن أهرامات الجيزة وأبو الهول والمتحف المصري الكبير."
        ),
        Destination(
            id = "alexandria",
            nameEn = "Alexandria",
            nameAr = "الإسكندرية",
            countryCode = "EG",
            regionEn = "Mediterranean Coast",
            regionAr = "ساحل البحر المتوسط",
            center = GeoPoint(31.2001, 29.9187),
            boundingBox = GeoBoundingBox(31.14, 29.82, 31.30, 30.06),
            defaultZoom = 12.0,
            descriptionEn = "Mediterranean port city famed for the Corniche, Bibliotheca Alexandrina, and Qaitbay Citadel.",
            descriptionAr = "عروس البحر المتوسط الشهيرة بالكورنيش ومكتبة الإسكندرية وقلعة قايتباي."
        ),
        Destination(
            id = "hurghada",
            nameEn = "Hurghada",
            nameAr = "الغردقة",
            countryCode = "EG",
            regionEn = "Red Sea",
            regionAr = "البحر الأحمر",
            center = GeoPoint(27.2579, 33.8116),
            boundingBox = GeoBoundingBox(27.08, 33.72, 27.35, 33.90),
            defaultZoom = 11.8,
            descriptionEn = "Red Sea resort hub for Giftun Island boat trips, coral reefs, and desert safaris.",
            descriptionAr = "مركز البحر الأحمر لرحلات الجفتون البحرية والشعاب المرجانية وسفاري الصحراء."
        ),
        Destination(
            id = "el_gouna",
            nameEn = "El Gouna",
            nameAr = "الجونة",
            countryCode = "EG",
            regionEn = "Red Sea",
            regionAr = "البحر الأحمر",
            center = GeoPoint(27.3948, 33.6782),
            boundingBox = GeoBoundingBox(27.34, 33.62, 27.44, 33.73),
            defaultZoom = 12.8,
            descriptionEn = "Lagoon town north of Hurghada known for Abu Tig Marina, kitesurfing, and resorts.",
            descriptionAr = "مدينة البحيرات شمال الغردقة الشهيرة بمارينا أبو تيج ورياضة الكايت سيرف."
        ),
        Destination(
            id = "sharm",
            nameEn = "Sharm El Sheikh",
            nameAr = "شرم الشيخ",
            countryCode = "EG",
            regionEn = "South Sinai",
            regionAr = "جنوب سيناء",
            center = GeoPoint(27.9158, 34.3299),
            boundingBox = GeoBoundingBox(27.82, 34.23, 28.02, 34.43),
            defaultZoom = 11.8,
            descriptionEn = "Sinai coastal destination offering Ras Mohammed diving, Naama Bay, and SOHO Square.",
            descriptionAr = "وجهة جنوب سيناء للغوص في رأس محمد وخليج نعمة وسوهو سكوير."
        ),
        Destination(
            id = "luxor",
            nameEn = "Luxor",
            nameAr = "الأقصر",
            countryCode = "EG",
            regionEn = "Upper Egypt",
            regionAr = "صعيد مصر",
            center = GeoPoint(25.6872, 32.6396),
            boundingBox = GeoBoundingBox(25.64, 32.56, 25.75, 32.69),
            defaultZoom = 12.2,
            descriptionEn = "Ancient Thebes: Karnak Temple, Luxor Temple, and the Valley of the Kings.",
            descriptionAr = "طيبة القديمة: معبد الكرنك ومعبد الأقصر ووادي الملوك."
        ),
        Destination(
            id = "aswan",
            nameEn = "Aswan",
            nameAr = "أسوان",
            countryCode = "EG",
            regionEn = "Upper Egypt",
            regionAr = "صعيد مصر",
            center = GeoPoint(24.0889, 32.8998),
            boundingBox = GeoBoundingBox(24.01, 32.84, 24.14, 32.95),
            defaultZoom = 12.2,
            descriptionEn = "Serene Nile cataracts, Nubian villages, Philae Temple, and Elephantine Island.",
            descriptionAr = "هدوء النيل والقرى النوبية ومعبد فيلة وجزيرة الفنتين."
        ),
        Destination(
            id = "marsa_alam",
            nameEn = "Marsa Alam",
            nameAr = "مرسى علم",
            countryCode = "EG",
            regionEn = "Red Sea",
            regionAr = "البحر الأحمر",
            center = GeoPoint(25.0676, 34.8790),
            boundingBox = GeoBoundingBox(24.98, 34.80, 25.15, 34.96),
            defaultZoom = 12.0,
            descriptionEn = "Pristine southern Red Sea diving spots including Sataya Dolphin Reef and Abu Dabbab.",
            descriptionAr = "أجمل مواقع الغوص بجنوب البحر الأحمر مثل شعاب صمداي وأبو دباب."
        )
    )

    fun findById(id: String): Destination? = all.firstOrNull { it.id == id }

    fun defaultLaunchDestination(): Destination = all.first { it.id == "hurghada" }
}
