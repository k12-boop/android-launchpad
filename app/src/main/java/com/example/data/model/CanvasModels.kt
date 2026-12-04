package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class CanvasItemCategory {
    ASSIGNMENT,
    CLASS_CONNECT,
    LESSON,
}

enum class PortalRoute(val label: String) {
    STUDENT("Launch Pad"),
    CALENDAR("Calendar"),
    RECORDINGS("Class Recordings"),
    COACH("Coach Portal"),
    TEACHER("Teacher Portal"),
    ADMIN("Admin Portal"),
    GUEST("Guest Lobby"),
}

@Serializable
data class CanvasUserRoles(
    val isStudent: Boolean = false,
    val isCoach: Boolean = false,
    val isTeacher: Boolean = false,
    val isAdmin: Boolean = false,
)

data class CanvasConfigStatus(
    val configured: Boolean,
    val hasOAuth: Boolean,
    val hasPersonalToken: Boolean,
    val authMode: String, // "oauth", "token", "unconfigured"
    val authenticated: Boolean,
    val activeSessionType: String, // "oauth", "token", "none"
    val canvasDomain: String?,
    val canvasBaseUrl: String?,
    val schoolName: String?,
    val redirectUri: String,
    val bbbConfigured: Boolean,
    val roles: CanvasUserRoles = CanvasUserRoles(),
)

@Serializable
data class CanvasProfile(
    val id: Long = 0,
    val name: String = "",
    val shortName: String = "",
    val avatarUrl: String? = null,
    val primaryEmail: String? = null,
)

@Serializable
data class CourseTeacher(
    val id: Long = 0,
    val name: String = "",
)

@Serializable
data class CourseNextActivity(
    val title: String,
    val dueAt: String? = null,
    val htmlUrl: String = "",
)

@Serializable
data class CanvasCourse(
    val id: Long,
    val name: String,
    val courseCode: String = "",
    val htmlUrl: String = "",
    val currentScore: Double? = null,
    val currentGrade: String? = null,
    val imageUrl: String? = null,
    val termName: String? = null,
    val totalStudents: Int? = null,
    val enrollmentRole: String? = null,
    val accountId: Long? = null,
    val accountName: String? = null,
    val teachers: List<CourseTeacher> = emptyList(),
    val lastAccessedAt: String? = null,
    val color: String = "#3A87B8",
    val nextActivity: CourseNextActivity? = null,
)

@Serializable
data class CanvasPlannerItem(
    val id: String,
    val title: String,
    val courseId: Long? = null,
    val courseName: String = "",
    val category: CanvasItemCategory = CanvasItemCategory.LESSON,
    val itemType: String = "planner_note",
    val dueAt: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val pointsPossible: Double? = null,
    val submitted: Boolean = false,
    val htmlUrl: String = "",
    val meetingType: String? = null, // "bbb", "link", "none"
    val meetingUrl: String? = null,
    val guestJoinUrl: String? = null,
    val hostName: String? = null,
    val contextCode: String? = null,
    val repeatSummary: String? = null,
    val seriesId: String? = null,
    val canvasEventId: String? = null,
)

data class CanvasDashboardData(
    val syncedAt: String,
    val canvasBaseUrl: String,
    val schoolName: String?,
    val profile: CanvasProfile,
    val roles: CanvasUserRoles,
    val courses: List<CanvasCourse>,
    val items: List<CanvasPlannerItem>,
)

@Serializable
data class ClassRecording(
    val id: String,
    val title: String,
    val courseId: Long? = null,
    val courseName: String = "All Classes",
    val recordingUrl: String,
    val recordedAt: String,
    val notes: String = "",
    val teacherName: String = "Instructor",
    val createdByUserId: Long = 0,
    val createdAt: String,
)

data class CreateClassRecordingPayload(
    val title: String,
    val courseId: Long?,
    val courseName: String,
    val recordingUrl: String,
    val recordedAt: String,
    val notes: String,
)

data class ObserveeStudent(
    val id: Long,
    val name: String,
    val shortName: String,
    val avatarUrl: String?,
    val courses: List<CanvasCourse>,
    val events: List<CanvasPlannerItem>,
)

data class CoachPortalData(
    val syncedAt: String,
    val canvasBaseUrl: String,
    val coachName: String,
    val isObserverRole: Boolean,
    val observees: List<ObserveeStudent>,
)

data class TeacherPortalData(
    val syncedAt: String,
    val canvasBaseUrl: String,
    val teacherName: String,
    val isTeacherRole: Boolean,
    val bbbConfigured: Boolean,
    val courses: List<CanvasCourse>,
    val events: List<CanvasPlannerItem>,
)

@Serializable
data class CanvasSubAccount(
    val id: Long,
    val name: String,
    val parentAccountId: Long? = null,
    val rootAccountId: Long? = null,
    val workflowState: String = "active",
)

data class AdminTeacherCourseRef(
    val id: Long,
    val name: String,
    val courseCode: String,
    val accountId: Long?,
    val accountName: String?,
    val htmlUrl: String,
    val totalStudents: Int?,
)

data class AdminTeacherSummary(
    val id: Long,
    val name: String,
    val courseIds: List<Long>,
    val courseNames: List<String>,
    val courses: List<AdminTeacherCourseRef> = emptyList(),
)

data class AdminPortalData(
    val syncedAt: String,
    val canvasBaseUrl: String,
    val adminName: String,
    val isAdminRole: Boolean,
    val bbbConfigured: Boolean,
    val rootAccounts: List<CanvasSubAccount>,
    val subAccounts: List<CanvasSubAccount>,
    val courses: List<CanvasCourse>,
    val teachers: List<AdminTeacherSummary>,
    val events: List<CanvasPlannerItem>,
)

enum class EventRepeatFrequency(val label: String) {
    NONE("Does not repeat"),
    DAILY("Daily"),
    WEEKDAYS("Every Weekday (Mon–Fri)"),
    WEEKLY("Weekly"),
    BIWEEKLY("Every 2 Weeks"),
    MONTHLY("Monthly"),
}

data class EventOccurrence(
    val startAt: String,
    val endAt: String,
)

data class CreateClassConnectPayload(
    val portal: String, // "teacher" or "admin"
    val targetType: String, // "course", "account", "user"
    val targetId: String,
    val targetName: String,
    val title: String,
    val description: String,
    val startAt: String,
    val endAt: String,
    val meetingType: String, // "bbb", "link", "none"
    val meetingUrl: String? = null,
    val guestEnabled: Boolean = true,
    val bbbRecord: Boolean = false,
    val bbbGuestPolicy: String = "ALWAYS_ACCEPT",
    val repeatSummary: String? = null,
    val occurrences: List<EventOccurrence> = emptyList(),
)

data class CreatedClassConnectResponse(
    val event: CanvasPlannerItem,
    val events: List<CanvasPlannerItem>,
    val createdCount: Int,
    val repeatSummary: String?,
    val guestJoinUrl: String?,
    val moderatorJoinUrl: String?,
    val bbbCreated: Boolean,
    val bbbError: String?,
    val canvasSynced: Boolean,
    val canvasSyncNote: String?,
)

@Serializable
data class StoredClassConnectEvent(
    val id: String,
    val canvasEventId: String? = null,
    val title: String,
    val description: String = "",
    val courseId: Long? = null,
    val courseName: String = "",
    val contextCode: String = "",
    val hostName: String = "Instructor",
    val startAt: String,
    val endAt: String,
    val htmlUrl: String = "",
    val meetingType: String = "bbb",
    val meetingUrl: String? = null,
    val guestEnabled: Boolean = true,
    val guestToken: String? = null,
    val bbbMeetingId: String? = null,
    val bbbAttendeePw: String? = null,
    val bbbModeratorPw: String? = null,
    val bbbRecord: Boolean = false,
    val bbbGuestPolicy: String = "ALWAYS_ACCEPT",
    val repeatSummary: String? = null,
    val seriesId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

data class PublicGuestEventInfo(
    val token: String,
    val title: String,
    val description: String,
    val courseName: String,
    val hostName: String,
    val startAt: String,
    val endAt: String,
    val meetingType: String,
    val bbbConfigured: Boolean,
    val hasDirectLink: Boolean,
    val guestPolicy: String,
)

data class CanvasModuleItem(
    val id: Long,
    val title: String,
    val type: String,
    val htmlUrl: String,
)

data class CanvasModule(
    val id: Long,
    val name: String,
    val position: Int,
    val items: List<CanvasModuleItem>,
)

@Serializable
data class LocalWeather(
    val tempF: Double? = null,
    val tempC: Double? = null,
    val condition: String = "Clear",
    val weatherCode: Int = 0,
    val isDay: Boolean = true,
    val city: String = "Local Area",
)

@Serializable
enum class WidgetType {
    TODAYS_FOCUS,
    TIME_WEATHER,
    CLASS_CONNECT_BELL,
    UPCOMING_ASSIGNMENTS,
    UPCOMING_CLASS_CONNECT,
    UPCOMING_LESSONS,
    QUICK_INBOX,
    QUICK_CALENDAR,
    QUICK_GRADES,
    QUICK_LIBRARY,
}

@Serializable
data class WidgetInstance(
    val instanceId: String,
    val type: WidgetType,
)

data class WidgetCatalogEntry(
    val type: WidgetType,
    val title: String,
    val description: String,
    val spanColumns: Int = 1,
)

val WIDGET_CATALOG: List<WidgetCatalogEntry> = listOf(
    WidgetCatalogEntry(
        type = WidgetType.TODAYS_FOCUS,
        title = "Today's Focus",
        description = "Track your daily assignments, Live Lesson sessions, and scheduled lessons due today.",
        spanColumns = 2,
    ),
    WidgetCatalogEntry(
        type = WidgetType.TIME_WEATHER,
        title = "Local Time & Weather",
        description = "Check live local time, date, current weather, and temperature at a glance.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.CLASS_CONNECT_BELL,
        title = "Live Lesson Bell",
        description = "Counts down to upcoming live events within 8 hours with an optional gentle bell chime.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.UPCOMING_ASSIGNMENTS,
        title = "Upcoming Assignments",
        description = "Stay ahead of graded assignments and quizzes with course filtering and sorting.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.UPCOMING_CLASS_CONNECT,
        title = "Upcoming Live Lesson",
        description = "Browse scheduled live sessions, workshops, and Canvas calendar events.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.UPCOMING_LESSONS,
        title = "Upcoming Lessons",
        description = "Review upcoming Canvas modules, pages, discussions, and planner tasks.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.QUICK_INBOX,
        title = "Canvas Inbox",
        description = "Jump straight to teacher messages and conversations inside Canvas.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.QUICK_GRADES,
        title = "Grades Snapshot",
        description = "Quick glance at current course scores pulled from your Canvas enrollments.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.QUICK_CALENDAR,
        title = "Canvas Calendar",
        description = "Open your full monthly schedule and due-date calendar directly in Canvas.",
    ),
    WidgetCatalogEntry(
        type = WidgetType.QUICK_LIBRARY,
        title = "Course Files & Library",
        description = "Access shared Canvas files, syllabi, and reference materials.",
    ),
)

val DEFAULT_WIDGET_LAYOUT: List<WidgetInstance> = listOf(
    WidgetInstance("w-focus", WidgetType.TODAYS_FOCUS),
    WidgetInstance("w-upcoming-lessons", WidgetType.UPCOMING_LESSONS),
    WidgetInstance("w-bell", WidgetType.CLASS_CONNECT_BELL),
    WidgetInstance("w-quick-inbox", WidgetType.QUICK_INBOX),
    WidgetInstance("w-upcoming-class", WidgetType.UPCOMING_CLASS_CONNECT),
    WidgetInstance("w-upcoming-assignments", WidgetType.UPCOMING_ASSIGNMENTS),
    WidgetInstance("w-weather", WidgetType.TIME_WEATHER),
    WidgetInstance("w-quick-library", WidgetType.QUICK_LIBRARY),
)

fun getCatalogEntry(type: WidgetType): WidgetCatalogEntry =
    WIDGET_CATALOG.firstOrNull { it.type == type } ?: WIDGET_CATALOG.first()

fun WidgetType.isQuickLink(): Boolean =
    this == WidgetType.QUICK_INBOX ||
        this == WidgetType.QUICK_GRADES ||
        this == WidgetType.QUICK_CALENDAR ||
        this == WidgetType.QUICK_LIBRARY
