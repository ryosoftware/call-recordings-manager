package com.ryosoftware.call_recordings_manager.domain.model

/**
 * User-configurable description of how recording file names are built.
 *
 * @property regex regular expression with the named groups [GROUP_DATE], [GROUP_TIME] and
 *   [GROUP_PHONE]. It is applied to the file name without its extension.
 * @property dateFormat `java.time` pattern for the text captured by the date group.
 * @property timeFormat `java.time` pattern for the text captured by the time group.
 */
data class FileNamePatternConfig(
    val regex: String,
    val dateFormat: String,
    val timeFormat: String,
) {
    companion object {
        const val GROUP_DATE = "date"
        const val GROUP_TIME = "time"
        const val GROUP_PHONE = "phone"

        val REQUIRED_GROUPS = setOf(GROUP_DATE, GROUP_TIME, GROUP_PHONE)

        /** Matches the current recorder's names, e.g. `CallRecord_20261216-181652_684523524`. */
        val DEFAULT = FileNamePatternConfig(
            regex = """^CallRecord_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$""",
            dateFormat = "yyyyMMdd",
            timeFormat = "HHmmss",
        )
    }
}
