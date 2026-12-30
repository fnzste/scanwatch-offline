package space.stecher.scanwatch.ancs

/**
 * Phone state → watch notifications, like the Withings app (`PhoneCallReceiver`):
 * RINGING → "incoming call" (ANCS category 1); answered (OFFHOOK after RINGING) or hung up → removed;
 * RINGING → IDLE without answering → removed and replaced by "missed call" (category 2).
 * Outgoing calls (IDLE → OFFHOOK) are ignored.
 */
class CallTracker {
    enum class State { IDLE, RINGING, OFFHOOK }

    sealed interface Action {
        data class Post(val key: String, val category: Int, val caller: String) : Action
        data class Remove(val key: String) : Action
    }

    companion object {
        const val RINGING_KEY = "call-ringing"
        const val CATEGORY_INCOMING = 1
        const val CATEGORY_MISSED = 2
        fun missedKey(n: Int) = "call-missed-$n"
    }

    private var last = State.IDLE
    private var caller: String? = null
    private var missed = 0

    /** [who] is the contact name or number if known (READ_CALL_LOG / READ_CONTACTS), else null. */
    fun onState(state: State, who: String?): List<Action> {
        // The broadcast arrives twice on Android 9+ (with and without the number); keep the better one.
        val changed = who != null && who != caller
        if (who != null) caller = who
        val name = caller ?: "Unbekannter Anrufer"
        val prev = last
        last = state
        return when {
            state == State.RINGING && prev != State.RINGING -> listOf(Action.Post(RINGING_KEY, CATEGORY_INCOMING, name))
            state == State.RINGING && changed -> listOf(Action.Post(RINGING_KEY, CATEGORY_INCOMING, name)) // number arrived late
            state == State.OFFHOOK && prev == State.RINGING -> listOf(Action.Remove(RINGING_KEY)).also { caller = null }
            state == State.IDLE && prev == State.RINGING ->
                listOf(Action.Remove(RINGING_KEY), Action.Post(missedKey(++missed), CATEGORY_MISSED, name)).also { caller = null }
            state == State.IDLE -> emptyList<Action>().also { caller = null }
            else -> emptyList()
        }
    }
}
