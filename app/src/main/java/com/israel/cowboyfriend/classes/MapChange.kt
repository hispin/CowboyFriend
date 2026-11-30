package com.israel.cowboyfriend.classes

/**
 * What was changed on the phone in the items of the map (gates, pens, bones) and was not sent yet: the ids of the items that were added or moved
 * ([changed]) and of the items that were removed ([removed]). a list that several users of a farm share gets only these changes, so what another user
 * added or removed stays
 */
data class MapChange(val changed: Set<String>, val removed: Set<String>) {

    /** this change and the one that was made after it, as one */
    fun then(next: MapChange) = MapChange(
        changed = (changed - next.removed) + next.changed,
        removed = (removed - next.changed) + next.removed
    )

    /** the list of the server ([server]) with this change of the phone; [phone] is the list of the phone */
    fun applyTo(server: List<MapElement>, phone: List<MapElement>): List<MapElement> {
        val mine = phone.filter { it.id in changed }
        val replaced = removed + mine.map { it.id }
        return server.filter { it.id !in replaced } + mine
    }

    companion object {
        /** the change that turns the list [before] into the list [after] */
        fun between(before: List<MapElement>, after: List<MapElement>): MapChange {
            val old = before.associateBy { it.id }
            val new = after.map { it.id }.toSet()
            return MapChange(
                changed = after.filter { old[it.id] != it }.map { it.id }.toSet(),
                removed = old.keys - new
            )
        }
    }
}
