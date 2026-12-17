package de.mm20.launcher2.ui.launcher.search

import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.launcher.jot.JotTask
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.command.ParsedCommand
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingEntry
import de.mm20.launcher2.ui.launcher.search.jots.JotCapture
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.rank.Certainty

/**
 * One row Search can show and act on, whatever its source. [id] is the id the row was ranked
 * under, so a hit can always be traced back to its score.
 */
sealed interface SearchHit {
    val id: String
    val kind: ResultKind

    data class Item(val searchable: SavableSearchable, override val kind: ResultKind) : SearchHit {
        override val id: String = idOf(searchable, kind)
    }

    data class Jot(val task: JotTask) : SearchHit {
        override val id: String = "jot:${task.id}"
        override val kind: ResultKind get() = ResultKind.Jot
    }

    data class Alert(val item: NotificationAlertItem) : SearchHit {
        override val id: String = "alert:${item.key}"
        override val kind: ResultKind get() = ResultKind.Alert
    }

    data class Setting(val entry: SystemSettingEntry) : SearchHit {
        override val id: String = "setting:${entry.id}"
        override val kind: ResultKind get() = ResultKind.Setting
    }

    /**
     * @param certainty how sure Search is that this is what the query means. Null for a command
     * that is found by its name, like any other result.
     */
    data class Command(
        val command: ParsedCommand,
        override val id: String = CommandId,
        val certainty: Certainty? = Certainty.Bare,
    ) : SearchHit {
        override val kind: ResultKind get() = ResultKind.Command
    }

    data class SaveJot(val capture: JotCapture) : SearchHit {
        override val id: String get() = SaveJotId
        override val kind: ResultKind get() = ResultKind.JotCapture
    }

    companion object {
        const val CommandId = "command"
        const val SaveJotId = "jot-capture"
        const val ToolId = "tool"

        fun idOf(searchable: SavableSearchable, kind: ResultKind): String =
            "${kind.name.lowercase()}:${searchable.key}"

        fun kindOf(searchable: SavableSearchable): ResultKind = when (searchable) {
            is Application -> ResultKind.App
            is AppShortcut -> ResultKind.Shortcut
            is Contact -> ResultKind.Contact
            is CalendarEvent -> ResultKind.Event
            is File -> ResultKind.File
            else -> ResultKind.Web
        }
    }
}

/** The meeting shown in the Now stack: under way, or starting within the hour. */
data class NowMeeting(
    val event: CalendarEvent,
    val joinUrl: String?,
)

/** Shown in the action strip right after a jot is saved from Search. */
data class JotSaved(
    val task: JotTask,
    val query: String,
    val timeLabel: String?,
)
