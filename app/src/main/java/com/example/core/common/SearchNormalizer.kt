package com.example.core.common

import com.example.core.model.Destination
import com.example.core.model.PlaceCategory
import java.util.Locale

data class NormalizedSearchIntent(
    val originalQuery: String,
    val normalizedQuery: String,
    val matchedCategory: PlaceCategory?,
    val matchedDestination: Destination?,
    val expandedTerms: List<String>
)

/**
 * Deterministic Arabic/English/transliteration search normalizer and synonym mapper.
 * Zero AI latency or API cost required for basic search.
 */
object SearchNormalizer {
    private val ARABIC_DIACRITICS_REGEX = Regex("[\u064B-\u065F\u0670\u0640]")

    fun normalizeText(input: String): String {
        val lower = input.trim().lowercase(Locale.ROOT)
        val noDiacritics = ARABIC_DIACRITICS_REGEX.replace(lower, "")
        return noDiacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private val categorySynonyms: Map<PlaceCategory, List<String>> = mapOf(
        PlaceCategory.CAFE to listOf(
            "cafe", "coffee", "coffee shop", "espresso", "latte", "ahwa", "qahwa",
            "كافيه", "كافيهات", "قهوه", "مقهي", "كوفي", "كوفي شوب"
        ),
        PlaceCategory.RESTAURANT to listOf(
            "restaurant", "restaurants", "food", "dining", "seafood", "koshary", "grill",
            "مطعم", "مطاعم", "اكل", "ماكولات", "مشويات", "اسماك", "كشري"
        ),
        PlaceCategory.BAKERY to listOf(
            "bakery", "bakeries", "pastry", "bread", "forn", "حلواني", "مخبز", "مخابز", "فرن"
        ),
        PlaceCategory.FAST_FOOD to listOf(
            "fast food", "burger", "pizza", "shawarma", "وجبات سريعه", "شاورما", "بيتزا", "برجر"
        ),
        PlaceCategory.SUPERMARKET to listOf(
            "supermarket", "supermarkets", "hypermarket", "carrefour", "spinneys",
            "سوبر ماركت", "سوبرماركت", "هايبر"
        ),
        PlaceCategory.GROCERY to listOf(
            "grocery", "groceries", "minimarket", "koshk", "بقاله", "سوق غذائي", "ميني ماركت"
        ),
        PlaceCategory.MALL to listOf(
            "mall", "shopping mall", "shopping center", "مول", "مولات", "مركز تسوق"
        ),
        PlaceCategory.PHARMACY to listOf(
            "pharmacy", "pharmacies", "chemist", "medicine", "drugstore", "صيدليه", "صيدليات", "ادويه"
        ),
        PlaceCategory.SOUVENIR to listOf(
            "souvenir", "souvenirs", "bazaar", "market", "khan", "بازار", "سوق", "هدايا", "تذكار"
        ),
        PlaceCategory.BEACH to listOf(
            "beach", "beaches", "coast", "sea", "شاطئ", "شواطئ", "بلاج", "بحر"
        ),
        PlaceCategory.PARK to listOf(
            "park", "parks", "garden", "حديقه", "حدائق", "منتزه"
        ),
        PlaceCategory.MUSEUM to listOf(
            "museum", "museums", "gem", "متحف", "متاحف"
        ),
        PlaceCategory.HISTORICAL to listOf(
            "historical", "history", "pyramid", "pyramids", "temple", "citadel", "monument",
            "اهرامات", "معبد", "قلعه", "اثار", "مواقع اثريه", "تاريخي"
        ),
        PlaceCategory.ATTRACTION to listOf(
            "attraction", "attractions", "landmark", "viewpoint", "corniche",
            "معلم", "معالم", "سياحه", "مزار", "كورنيش"
        ),
        PlaceCategory.MARINA to listOf(
            "marina", "harbor", "port", "yacht", "مرسي", "مارينا", "ميناء", "يخت"
        ),
        PlaceCategory.HOSPITAL to listOf(
            "hospital", "clinic", "doctor", "emergency", "medical", "مستشفي", "مستشفيات", "عياده", "طوارئ"
        ),
        PlaceCategory.ATM_BANK to listOf(
            "atm", "bank", "cash", "exchange", "صراف", "صراف الي", "ماكينه", "بنك", "بنوك", "صرافه"
        ),
        PlaceCategory.FUEL to listOf(
            "fuel", "gas", "petrol", "gas station", "benzin", "بنزين", "محطه وقود", "بنزينه"
        ),
        PlaceCategory.TRANSPORT to listOf(
            "transport", "bus", "station", "airport", "car rental", "taxi", "train",
            "مواصلات", "مطار", "محطه", "قطار", "اوتوبيس", "تاكسي", "تاجير سيارات"
        ),
        PlaceCategory.POLICE to listOf(
            "police", "tourist police", "شرطه", "قسم شرطه", "شرطه السياحه"
        ),
        PlaceCategory.HOTEL to listOf(
            "hotel", "hotels", "resort", "resorts", "hostel", "apartment", "villa", "stay",
            "فندق", "فنادق", "منتجع", "منتجعات", "شقق فندقيه", "شقه", "فيلا", "اقامه"
        ),
        PlaceCategory.EXCURSION to listOf(
            "excursion", "tour", "boat", "diving", "snorkeling", "safari", "desert",
            "رحلات", "رحله", "رحلات بحريه", "غوص", "سنوركلينج", "سفاري", "جوله"
        )
    )

    private val destinationSynonyms: Map<String, List<String>> = mapOf(
        "cairo" to listOf("cairo", "el qahira", "alqahira", "القاهره", "قاهره", "مصر الجديده", "الزمالك", "المعادي"),
        "giza" to listOf("giza", "gizah", "pyramids", "الجيزه", "جيزه", "الاهرامات", "6 اكتوبر"),
        "alexandria" to listOf("alexandria", "alex", "iskandariya", "الاسكندريه", "اسكندريه"),
        "hurghada" to listOf("hurghada", "hurgada", "ghardaqa", "الغردقه", "غردقه", "سهل حشيش", "مكادي"),
        "el_gouna" to listOf("el gouna", "elgouna", "gouna", "الجونه", "جونه"),
        "sharm" to listOf("sharm", "sharm el sheikh", "sharm el-sheikh", "شرم", "شرم الشيخ", "خليج نعمه"),
        "luxor" to listOf("luxor", "el uqsur", "الاقصر", "اقصر", "الكرنك"),
        "aswan" to listOf("aswan", "assuan", "اسوان", "فيله"),
        "marsa_alam" to listOf("marsa alam", "marsa", "مرسي علم")
    )

    fun analyze(query: String): NormalizedSearchIntent {
        val norm = normalizeText(query)
        val matchedCategory = categorySynonyms.entries.firstOrNull { (_, terms) ->
            terms.any { term ->
                val normTerm = normalizeText(term)
                norm == normTerm || norm.contains(normTerm)
            }
        }?.key

        val matchedDestId = destinationSynonyms.entries.firstOrNull { (_, terms) ->
            terms.any { term ->
                val normTerm = normalizeText(term)
                norm == normTerm || norm.contains(normTerm)
            }
        }?.key

        val destination = matchedDestId?.let { EgyptianDestinations.findById(it) }
        val expanded = buildList {
            if (norm.isNotBlank()) add(query.trim())
            if (matchedCategory != null) {
                add(matchedCategory.labelEn)
                add(matchedCategory.labelAr)
            }
            if (destination != null) {
                add(destination.nameEn)
            }
        }.distinct()

        return NormalizedSearchIntent(
            originalQuery = query,
            normalizedQuery = norm,
            matchedCategory = matchedCategory,
            matchedDestination = destination,
            expandedTerms = expanded
        )
    }
}
