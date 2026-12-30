package com.simohypers.limusic.friends

enum class Phase {
    /** No profile here. */
    Off,
    Connecting,
    On,

    /** Not reached. What is shown is from before. */
    Offline,

    /** Reached, and it has no room or is switched off: later. */
    Full,

    /** This version is too old for the server. */
    Update,
}

/** Everything the screens draw. */
data class FriendsView(
    val phase: Phase = Phase.Off,
    val me: Me = Me(),
    /** By name. */
    val friends: List<Friend> = emptyList(),
    /** What waits for the user, newest first. */
    val items: List<Item> = emptyList(),
    /** Friends asked "can I listen with you", until when on the session's clock. */
    val asked: Map<String, Long> = emptyMap(),
    /** How many of [items] are new since the user last looked. */
    val unseen: Int = 0,
    /** This device was signed out from another one, or the profile is gone. */
    val signedOut: Boolean = false,
    /** And this phone knows the way back in ([FriendsSession.signInAgain]). */
    val canReturn: Boolean = false,
    /** There are friends to lose, and the user has not looked at the one way back to them. */
    val keepCode: Boolean = false,
    /** Who is listening, newest arrival first. A new song keeps their place. */
    val listening: List<String> = emptyList(),
    /** The pictures that are on this phone, by [Face.photo]. */
    val photos: Set<String> = emptySet(),
) {
    /** A profile is here. */
    val signedIn get() = phase != Phase.Off

    /** And it works: the menus offer what needs friends. */
    val on get() = signedIn && phase != Phase.Update

    fun friend(id: String) = friends.find { it.id == id }

    /** What friends sent or ask, newest first. A new friend waits for nothing. */
    val waiting get() = items.filter { it.kind == ItemKind.Song || it.kind == ItemKind.Room || it.kind == ItemKind.Knock }

    /** Something from [id] still waits: their face wears a bell. */
    fun wants(id: String) = waiting.any { it.from == id }

    /**
     * Whose face stands on Home: who is listening, who else is here, and who is not but left something.
     * A song coming in moves nobody.
     */
    fun faces(): List<Friend> {
        val here = friends.filter { it.status != Status.Off }
        val left = friends.filter { wants(it.id) }
        return (listening.mapNotNull(::friend) + here + left).distinctBy { it.id }
    }
}

internal fun inOrder(
    old: List<String>,
    friends: List<Friend>,
): List<String> {
    val on = friends.filter { it.now != null }.sortedByDescending { it.now?.at }.map { it.id }
    return on.filter { it !in old } + old.filter { it in on }
}

/** A friend as nobody knows more about them: no song and no status. */
internal fun Friend.atRest() = copy(now = null, last = null, status = Status.Off, note = "")
