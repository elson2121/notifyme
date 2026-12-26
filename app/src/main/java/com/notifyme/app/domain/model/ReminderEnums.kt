package com.notifyme.app.domain.model

/** Top-level kind of reminder. Stored by enum name; never rename an entry without a migration. */
enum class ReminderType {
    BILL,
    SUBSCRIPTION,
    PERSONAL_EVENT,
    COMMUNITY_MEETING,
    DUTY,
    APPOINTMENT,
    LEGAL,
}

/** Sub-kind for [ReminderType.BILL]. */
enum class BillKind { ELECTRICITY, WATER, INTERNET, RENT, OTHER }

/** Sub-kind for [ReminderType.LEGAL]. */
enum class LegalKind { HEARING, CLIENT_APPOINTMENT, FILING_DEADLINE, PREPARATION_TASK }

/**
 * How the wall-clock due time relates to time zones.
 * FLOATING: "9:00 wherever I am" (bills, chores). The effective zone is the device's current zone.
 * FIXED: tied to the stored zone (court hearings, appointments in a specific place).
 */
enum class ZonePolicy { FLOATING, FIXED }

enum class Priority { LOW, NORMAL, HIGH }

/** Unit of a recurrence rule. Quarterly = MONTH x 3, annual = YEAR x 1, custom = any unit/interval. */
enum class RecurrenceUnit { DAY, WEEK, MONTH, YEAR }
