package de.mm20.launcher2.ui.launcher.search.now

/**
 * Finds the video call link of a calendar event, wherever the organiser's calendar put it.
 */
object MeetingLinks {

    private val link = Regex(
        """https?://(?:[\w-]+\.)*(?:meet\.google\.com|zoom\.us|zoom\.com|teams\.microsoft\.com|teams\.live\.com|webex\.com)/[^\s<>"')\]]+""",
        RegexOption.IGNORE_CASE,
    )

    /** The first Meet, Zoom, Teams or Webex link in [texts], checked in order. */
    fun find(vararg texts: String?): String? {
        for (text in texts) {
            if (text.isNullOrBlank()) continue
            link.find(text)?.let { return it.value.trimEnd('.', ',', ';') }
        }
        return null
    }
}
