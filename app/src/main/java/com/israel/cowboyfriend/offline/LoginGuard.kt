package com.israel.cowboyfriend.offline

/**
 * When the login screen is shown to a user that already logged in on this phone once (its e-mail is kept, see [USER]).
 * such a user is never stopped without a network: the app keeps working from the phone and the changes wait in the outbox.
 * the login is asked only when there is a network and the server really refused the saved login (the library threw the saved login away,
 * for example after a change of the password). nothing is deleted then: the user, the animals and the changes that wait stay, and they
 * are sent after the same user logs in again. a phone where nobody logged in yet is not touched here (its first login needs a network).
 * [kvGet] and [kvSet] are the small table of the phone (LocalDb); [askLogin] shows the login screen
 */
class LoginGuard(
    private val kvGet: (String) -> String?,
    private val kvSet: (String, String?) -> Unit,
    private val askLogin: () -> Unit
) {

    /** the saved login is not valid any more: [signOut] when the user asked for it, [online] whether there is a network now */
    fun refused(signOut: Boolean, online: Boolean) {
        if (kvGet(USER) == null) return
        if (signOut) {
            //the user left on purpose: the next one logs in
            kvSet(USER, null)
            askLogin()
            return
        }
        //kept until the user logs in again, also when the app is closed in the meantime
        kvSet(REFUSED, "1")
        if (online) askLogin()
    }

    /** the network came back (or the app started with a network): a login that was refused without a network is asked now */
    fun online() {
        if (kvGet(USER) != null && kvGet(REFUSED) != null) askLogin()
    }

    /** the user is logged in again */
    fun loggedIn() = kvSet(REFUSED, null)

    companion object {
        //the e-mail of the user that logged in on this phone (it is also kept by the view model)
        const val USER = "user_email"
        //"1" while the server refused the saved login and the user did not log in again
        const val REFUSED = "login_refused"
    }
}
