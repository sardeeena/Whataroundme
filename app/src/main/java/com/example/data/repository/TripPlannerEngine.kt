package com.example.data.repository

import com.example.core.common.DateUtils
import com.example.core.common.GeoUtils
import com.example.core.model.BudgetSummary
import com.example.core.model.ConflictSeverity
import com.example.core.model.ExpenseKind
import com.example.core.model.GeoPoint
import com.example.core.model.ItineraryConflict
import com.example.core.model.ItineraryItem
import com.example.core.model.ItineraryItemType
import com.example.core.model.Trip
import com.example.core.model.TripDay
import com.example.core.model.TripExpense
import kotlin.math.roundToInt

object BudgetCalculator {
    fun summarize(trip: Trip, expenses: List<TripExpense>, itineraryItems: List<ItineraryItem>): BudgetSummary {
        val explicitEstimated = expenses
            .filter { it.kind == ExpenseKind.ESTIMATED }
            .sumOf { it.amount }
        val itemEstimated = itineraryItems.sumOf { it.estimatedCost ?: 0.0 }
        // Avoid double counting if user logged itemized expenses separately; take explicit + item estimates when explicit is zero or sum cleanly
        val estimatedTotal = explicitEstimated + itemEstimated
        val confirmedTotal = expenses
            .filter { it.kind == ExpenseKind.CONFIRMED }
            .sumOf { it.amount }
        val actualTotal = expenses
            .filter { it.kind == ExpenseKind.ACTUAL }
            .sumOf { it.amount }

        val committedSpend = if (actualTotal > 0.0) actualTotal else confirmedTotal
        val remaining = trip.totalBudget - committedSpend
        val totalProjected = (confirmedTotal + estimatedTotal).coerceAtLeast(actualTotal)
        val perPerson = totalProjected / trip.totalTravelers.coerceAtLeast(1)

        return BudgetSummary(
            currency = trip.currency,
            totalBudget = trip.totalBudget,
            estimatedTotal = estimatedTotal,
            confirmedTotal = confirmedTotal,
            actualTotal = actualTotal,
            remainingBudget = remaining,
            perPersonEstimated = perPerson
        )
    }
}

object ItineraryConflictDetector {

    fun detect(
        trip: Trip,
        days: List<TripDay>,
        items: List<ItineraryItem>
    ): List<ItineraryConflict> {
        val conflicts = mutableListOf<ItineraryConflict>()

        // 1. Conflicting trip dates
        if (DateUtils.isBefore(trip.endDateIso, trip.startDateIso)) {
            conflicts.add(
                ItineraryConflict(
                    id = "trip_date_order",
                    dayNumber = 1,
                    severity = ConflictSeverity.CRITICAL,
                    titleEn = "End date precedes start date",
                    titleAr = "تاريخ النهاية يسبق تاريخ البداية",
                    detailEn = "${trip.endDateIso} is earlier than ${trip.startDateIso}.",
                    detailAr = "تاريخ النهاية (${trip.endDateIso}) أقدم من البداية (${trip.startDateIso})."
                )
            )
        }

        val itemsByDay = items.groupBy { it.dayId }
        for (day in days.sortedBy { it.dayNumber }) {
            val dayItems = itemsByDay[day.id].orEmpty().sortedWith(
                compareBy<ItineraryItem> { it.startTimeMinutes ?: Int.MAX_VALUE }.thenBy { it.sortOrder }
            )

            // 2. Missing meeting points on excursions/activities
            dayItems.filter {
                it.type in setOf(ItineraryItemType.EXCURSION, ItineraryItemType.ACTIVITY) &&
                    it.meetingPoint.isNullOrBlank()
            }.forEach { item ->
                conflicts.add(
                    ItineraryConflict(
                        id = "missing_meeting_${item.id}",
                        dayNumber = day.dayNumber,
                        severity = ConflictSeverity.WARNING,
                        titleEn = "Missing meeting point: ${item.title}",
                        titleAr = "نقطة التجمع غير محددة: ${item.title}",
                        detailEn = "Confirm pickup or meeting coordinates with the operator before departure.",
                        detailAr = "يرجى تأكيد نقطة التجمع أو التحرك مع المنظم قبل الموعد."
                    )
                )
            }

            // 3. Activities outside simple parsed opening hours (e.g. "09:00-17:00")
            dayItems.forEach { item ->
                val startMin = item.startTimeMinutes
                val hoursStr = item.openingHours
                if (startMin != null && !hoursStr.isNullOrBlank()) {
                    parseSimpleHourRange(hoursStr)?.let { (openMin, closeMin) ->
                        if (startMin < openMin || startMin >= closeMin) {
                            conflicts.add(
                                ItineraryConflict(
                                    id = "hours_${item.id}",
                                    dayNumber = day.dayNumber,
                                    severity = ConflictSeverity.WARNING,
                                    titleEn = "Outside opening hours: ${item.title}",
                                    titleAr = "خارج ساعات العمل: ${item.title}",
                                    detailEn = "Planned at ${formatMinutes(startMin)}, verified hours: $hoursStr.",
                                    detailAr = "الموعد المخطط ${formatMinutes(startMin)} وساعات العمل المسجلة: $hoursStr."
                                )
                            )
                        }
                    }
                }
            }

            // 4. Overlapping scheduled times & unrealistic travel transitions
            for (i in 0 until dayItems.lastIndex) {
                val curr = dayItems[i]
                val next = dayItems[i + 1]
                val currStart = curr.startTimeMinutes
                val currEnd = curr.endTimeMinutes ?: currStart?.plus(60)
                val nextStart = next.startTimeMinutes

                if (currStart != null && currEnd != null && nextStart != null) {
                    if (nextStart < currEnd) {
                        conflicts.add(
                            ItineraryConflict(
                                id = "overlap_${curr.id}_${next.id}",
                                dayNumber = day.dayNumber,
                                severity = ConflictSeverity.CRITICAL,
                                titleEn = "Overlapping activities on Day ${day.dayNumber}",
                                titleAr = "تعارض في التوقيت باليوم ${day.dayNumber}",
                                detailEn = "${curr.title} (ends ${formatMinutes(currEnd)}) overlaps ${next.title} (starts ${formatMinutes(nextStart)}).",
                                detailAr = "${curr.title} (ينتهي ${formatMinutes(currEnd)}) يتداخل مع ${next.title} (يبدأ ${formatMinutes(nextStart)})."
                            )
                        )
                    } else if (curr.latitude != null && curr.longitude != null &&
                        next.latitude != null && next.longitude != null
                    ) {
                        val gapMinutes = (nextStart - currEnd).coerceAtLeast(0)
                        val distMeters = GeoUtils.distanceMeters(
                            GeoPoint(curr.latitude, curr.longitude),
                            GeoPoint(next.latitude, next.longitude)
                        )
                        // Realistic travel check: assume max ~45 km/h urban/regional + 10 min buffer
                        val requiredMinutes = ((distMeters / 1000.0) / 45.0 * 60.0).roundToInt() + 10
                        if (distMeters > 3_000 && gapMinutes < requiredMinutes) {
                            conflicts.add(
                                ItineraryConflict(
                                    id = "travel_time_${curr.id}_${next.id}",
                                    dayNumber = day.dayNumber,
                                    severity = ConflictSeverity.WARNING,
                                    titleEn = "Tight transfer on Day ${day.dayNumber}",
                                    titleAr = "وقت انتقال ضيق في اليوم ${day.dayNumber}",
                                    detailEn = "${String.format(java.util.Locale.US, "%.1f", distMeters / 1000.0)} km from ${curr.title} to ${next.title} with only $gapMinutes min gap (est. ~$requiredMinutes min needed).",
                                    detailAr = "المسافة ${String.format(java.util.Locale.US, "%.1f", distMeters / 1000.0)} كم بين ${curr.title} و${next.title} بفاصل $gapMinutes دقيقة فقط."
                                )
                            )
                        }
                    }
                }
            }
        }
        return conflicts
    }

    internal fun parseSimpleHourRange(raw: String): Pair<Int, Int>? {
        val match = Regex("(\\d{1,2}):(\\d{2})\\s*[-–]\\s*(\\d{1,2}):(\\d{2})").find(raw) ?: return null
        val (h1, m1, h2, m2) = match.destructured
        val start = h1.toIntOrNull()?.times(60)?.plus(m1.toIntOrNull() ?: 0) ?: return null
        val end = h2.toIntOrNull()?.times(60)?.plus(m2.toIntOrNull() ?: 0) ?: return null
        if (end <= start) return null
        return start to end
    }

    fun formatMinutes(minutes: Int): String {
        val clamped = minutes.coerceIn(0, 1439)
        val h = clamped / 60
        val m = clamped % 60
        return String.format(java.util.Locale.US, "%02d:%02d", h, m)
    }
}
