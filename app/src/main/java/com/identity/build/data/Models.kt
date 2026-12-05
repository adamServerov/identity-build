package com.identity.build.data

import kotlinx.serialization.Serializable

@Serializable
enum class DayType { NORMAL, NEUTRAL, NON_PC }

@Serializable
enum class Sports { Y, N, REST, SICK }

@Serializable
enum class BreachMode { RED, CAP_AT_BLUE, COUNT_ONLY }

/** One row of the Day log. Dates are ISO strings (yyyy-MM-dd). */
@Serializable
data class DayEntry(
    val date: String,
    val dayType: DayType = DayType.NORMAL,
    /** Woke inside 5:00–5:35. null = not entered yet (the day is not opened). */
    val woke: Boolean? = null,
    val sports: Sports? = null,
    val codeCore: Boolean = false,
    val leetCode: Boolean = false,
    val project: Boolean = false,
    val germanRead: Boolean = false,
    val germanWords: Boolean = false,
    val englishRead: Boolean = false,
    val codingMin: Int = 0,
    val socialMin: Int = 0,
    val phoneMin: Int = 0,
    /** A breach the minutes can't show, e.g. bedtime (rule 10). */
    val manualBreach: Boolean = false,
    val note: String = "",
)

@Serializable
data class Objective(
    val id: String,
    val text: String,
    val done: Boolean = false,
    val doneDate: String? = null,
)

/** An operation. [end] is the closing day: the first day after the operation. */
@Serializable
data class Operation(
    val id: String,
    val name: String,
    val motto: String = "",
    val start: String,
    val end: String,
    val objectives: List<Objective> = emptyList(),
    /** For past operations recorded only as counts (no objective texts). */
    val doneOverride: Int? = null,
    val totalOverride: Int? = null,
    val notes: String = "",
)

@Serializable
data class Item(
    val id: String,
    val name: String,
    val details: String = "",
    val category: String = "",
    val location: String = "",
    val quantity: Int = 1,
    val status: String = "In use",
    val decision: String = "",
    val expires: String? = null,
    val goesWith: String = "",
    /** Relative to the app's files folder, e.g. photos/<id>.jpg */
    val photoPath: String? = null,
    val notes: String = "",
)

@Serializable
data class Doc(
    val id: String,
    val name: String,
    val docType: String = "",
    val issuer: String = "",
    val docDate: String? = null,
    val expires: String? = null,
    val reference: String = "",
    val format: String = "Original",
    val keptIn: String = "",
    val folder: String = "",
    val scanStatus: String = "Needs scan",
    /** Relative to the app's files folder, e.g. scans/passport.pdf */
    val scanPath: String? = null,
    val relatedItem: String = "",
    val decision: String = "",
    val keyInfo: String = "",
)

@Serializable
data class Settings(
    val trackStart: String = "2026-11-04",
    val codingPlanMin: Int = 120,
    val socialLimit: Int = 30,
    val phoneLimit: Int = 10,
    val breachMode: BreachMode = BreachMode.RED,
    /** Share of an operation's days that must be non-Red (rule 9): 5 of 7. */
    val daysThreshold: Double = 5.0 / 7.0,
    /** Share of objectives that must be done (rule 9). */
    val objectivesThreshold: Double = 0.7,
    val restCap: Int = 3,
    val restCapFrom: String = "2026-12-03",
    val debtWindow: Int = 7,
    val streakGoal: Int = 40,
    val nicotineFreeSince: String? = "2026-10-24",
    val itemWarnDays: Int = 30,
    val docWarnDays: Int = 60,
)

@Serializable
data class AppData(
    val version: Int = 1,
    val days: List<DayEntry> = emptyList(),
    val operations: List<Operation> = emptyList(),
    val items: List<Item> = emptyList(),
    val docs: List<Doc> = emptyList(),
    val settings: Settings = Settings(),
)
