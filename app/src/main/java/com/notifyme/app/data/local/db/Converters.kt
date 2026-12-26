package com.notifyme.app.data.local.db

import androidx.room.TypeConverter
import com.notifyme.app.domain.model.BillKind
import com.notifyme.app.domain.model.LegalKind
import com.notifyme.app.domain.model.Priority
import com.notifyme.app.domain.model.RecurrenceUnit
import com.notifyme.app.domain.model.ReminderType
import com.notifyme.app.domain.model.ZonePolicy
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Stable storage representations:
 * - Enums: stored as their NAME (text). Unknown names (e.g. after an app downgrade) fall back to a
 *   safe default instead of crashing, so the user's data stays readable.
 * - LocalDateTime / LocalDate: ISO-8601 text (yyyy-MM-ddTHH:mm:ss / yyyy-MM-dd).
 * - Instants are stored as plain epoch-millisecond Longs in the entities (no converter needed).
 * Converters are non-null; Room adds the null handling for nullable columns.
 */
class Converters {

    @TypeConverter fun fromLocalDateTime(value: LocalDateTime): String =
        value.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    @TypeConverter fun toLocalDateTime(value: String): LocalDateTime =
        LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    @TypeConverter fun fromLocalDate(value: LocalDate): String =
        value.format(DateTimeFormatter.ISO_LOCAL_DATE)

    @TypeConverter fun toLocalDate(value: String): LocalDate =
        LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE)

    @TypeConverter fun fromReminderType(value: ReminderType): String = value.name
    @TypeConverter fun toReminderType(value: String): ReminderType =
        parse<ReminderType>(value) ?: ReminderType.PERSONAL_EVENT

    @TypeConverter fun fromBillKind(value: BillKind): String = value.name
    @TypeConverter fun toBillKind(value: String): BillKind = parse<BillKind>(value) ?: BillKind.OTHER

    @TypeConverter fun fromLegalKind(value: LegalKind): String = value.name
    @TypeConverter fun toLegalKind(value: String): LegalKind =
        parse<LegalKind>(value) ?: LegalKind.PREPARATION_TASK

    @TypeConverter fun fromZonePolicy(value: ZonePolicy): String = value.name
    @TypeConverter fun toZonePolicy(value: String): ZonePolicy = parse<ZonePolicy>(value) ?: ZonePolicy.FIXED

    @TypeConverter fun fromPriority(value: Priority): String = value.name
    @TypeConverter fun toPriority(value: String): Priority = parse<Priority>(value) ?: Priority.NORMAL

    @TypeConverter fun fromRecurrenceUnit(value: RecurrenceUnit): String = value.name
    @TypeConverter fun toRecurrenceUnit(value: String): RecurrenceUnit =
        parse<RecurrenceUnit>(value) ?: RecurrenceUnit.MONTH

    private inline fun <reified E : Enum<E>> parse(name: String): E? =
        enumValues<E>().firstOrNull { it.name == name }
}
