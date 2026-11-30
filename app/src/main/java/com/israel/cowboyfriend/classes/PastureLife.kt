package com.israel.cowboyfriend.classes

/**
 * Who grazes in one grazing area now (the map shows it): the groups that are stationed in it, each with the number of its animals that are there, and the
 * animals that are there by themselves (they have no group, their group is somewhere else or has no area). an animal grazes where [GroupRules.pastureOf]
 * says; a dead animal is not counted
 */
class PastureLife(val groups: List<Pair<CowGroup, Int>>, val alone: List<Cow>) {

    companion object {
        fun of(areaId: String, cows: List<Cow>, groups: List<CowGroup>): PastureLife {
            val inUse = groups.filter { !it.archived }
            val byId = inUse.associateBy { it.id }
            val here = cows.filter { !it.isCorpse && GroupRules.pastureOf(it, byId[it.groupId]) == areaId }
            val stationed = inUse.filter { it.pastureId == areaId }.sortedBy { it.name }
            return PastureLife(
                stationed.map { group -> group to here.count { it.groupId == group.id } },
                here.filter { cow -> stationed.none { it.id == cow.groupId } }
            )
        }
    }
}
