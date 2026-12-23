package tv.oboy.app.core.format

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

/** A skeleton such as "EEEdMMMy" as a pattern: weekday, then day and month in the locale's usual order, then year. */
private fun skeletonToPattern(skeleton: String, locale: Locale): String {
    val runs = Regex("(.)\\1*").findAll(skeleton).map { it.value }.toList()
    val weekday = runs.firstOrNull { it[0] == 'E' }
    val day = runs.firstOrNull { it[0] == 'd' }
    val month = runs.firstOrNull { it[0] == 'M' || it[0] == 'L' }?.replace('L', 'M')
    val year = runs.firstOrNull { it[0] == 'y' }?.let { if (it.length == 2) "yy" else "y" }
    val monthFirst = locale.country in setOf("US", "CA", "PH") || (locale.language == "en" && locale.country.isEmpty())
    val dm = listOfNotNull(day, month).let { if (monthFirst) it.reversed() else it }.joinToString(" ")
    return buildString {
        if (weekday != null) append(weekday).append(if (dm.isNotEmpty()) ", " else "")
        append(dm)
        if (year != null) append(if (monthFirst && dm.isNotEmpty()) ", " else " ").append(year)
    }.trim().ifEmpty { "d MMM y" }
}

internal actual fun formatDateSkeleton(isoDate: String, localeTag: String, skeleton: String): String {
    val locale = Locale.forLanguageTag(localeTag)
    return DateTimeFormatter.ofPattern(skeletonToPattern(skeleton, locale), locale).format(LocalDate.parse(isoDate))
}

internal actual fun firstDayOfWeek(): Int = WeekFields.of(Locale.getDefault()).firstDayOfWeek.value

internal actual fun formatCalendarDate(
    isoDate: String,
    localeTag: String,
    includeYear: Boolean,
    abbreviatedMonth: Boolean,
): String = formatDateSkeleton(isoDate, localeTag, calendarDateSkeleton(includeYear, abbreviatedMonth))
