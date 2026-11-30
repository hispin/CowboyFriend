package com.israel.cowboyfriend.classes

/** one row of the table ranch_members: a user of a farm, the role there and since when (milliseconds) */
data class FarmMember(val ranchId: String, val email: String, val role: String, val joinedAt: Long?)

/**
 * The farm (a ranch of the server) that the user works in, and the role there. the owner and the coordinator see and manage all the animals of the farm.
 * a cowboy sees the animals that he added, and so does a user whose role is not known (before the first reading, or one who is a member of no farm).
 * the server has its own permissions (supabase/tours_schema.sql); this says which animals the app reads and shows
 */
data class FarmAccess(val ranchId: String, val role: String) {

    //true for the roles that see the whole herd of the farm
    val seesWholeHerd: Boolean get() = role == ROLE_OWNER || role == ROLE_COORDINATOR

    companion object {
        //the words of the column role of the table ranch_members (the third one is "cowboy")
        const val ROLE_OWNER = "owner"
        const val ROLE_COORDINATOR = "coordinator"

        /**
         * the farm of [email] among [members]: the same choice as the function my_ranch_id() of the server, which gives a new animal its farm (a farm
         * that the user owns first, then the one that was joined first). null when the user is in no farm
         */
        fun choose(members: List<FarmMember>, email: String): FarmAccess? =
            members.filter { it.email.equals(email, ignoreCase = true) }
                .sortedWith(compareBy<FarmMember> { it.role != ROLE_OWNER }.thenBy { it.joinedAt ?: Long.MAX_VALUE })
                .firstOrNull()?.let { FarmAccess(it.ranchId, it.role) }

        /**
         * true when the animal of a row with this farm ([ranchId]) and this user who added it ([userId]) is in the herd that [email] sees with [access].
         * an animal without a farm is seen only by the one who added it, as the server does
         */
        fun includes(access: FarmAccess?, ranchId: String?, userId: String?, email: String): Boolean {
            val own = email.equals(userId, ignoreCase = true)
            if (access?.seesWholeHerd != true) return own
            return if (ranchId == null) own else ranchId == access.ranchId
        }
    }
}
