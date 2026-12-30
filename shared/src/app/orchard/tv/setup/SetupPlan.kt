package app.orchard.tv.setup

/**
 * The shell commands that make MOMOTV the home screen, for [SelfSetup]. The same grants Aerial's
 * install script gave from a computer, each for the reason beside it. Plain JVM code (SetupPlanTest).
 *
 * Only [Step.required] ones must succeed: the others name app ops that some Android versions and
 * brands do not have.
 */
object SetupPlan {
    class Step(val command: String, val required: Boolean = false)

    /** Packages and components go into a shell line; nothing but these characters may. */
    private val SAFE = Regex("[A-Za-z0-9_.$/]+")

    /**
     * [xiaomi]: PatchWall is installed. Xiaomi firmwares are never told to change the default Home:
     * most ignore it, and one Android 9 set that took it never went to sleep again (Aerial #848).
     * The guard takes over there. [declaresHome]: the standard build, which has a HOME filter.
     */
    fun steps(pkg: String, activity: String, listener: String, sdk: Int, xiaomi: Boolean, declaresHome: Boolean): List<Step> {
        require(listOf(pkg, activity, listener).all { SAFE.matches(it) }) { "unexpected component name" }
        fun op(name: String) = Step("appops set $pkg $name allow")
        return buildList {
            // Lets MOMOTV switch its guard on, and back on after standby has switched it off.
            add(Step("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS", required = true))
            add(op("SYSTEM_ALERT_WINDOW")) // open after power-on
            add(op("WRITE_SETTINGS")) // brightness
            add(op("REQUEST_INSTALL_PACKAGES")) // updates from Control Center
            // What is in front, where the stock launcher hides from accessibility (Xiaomi, Android 6).
            add(op(if (sdk < 23) "android:get_usage_stats" else "GET_USAGE_STATS"))
            // Android 13+: an app installed from a file may not have its accessibility service on.
            if (sdk >= 33) add(op("ACCESS_RESTRICTED_SETTINGS"))
            // TCL and FFALCON's own list of apps that may start by themselves.
            for (name in listOf("APP_AUTO_START", "APP_ASSOC_START", "AUTO_START", "ASSOC_START")) add(op(name))
            // Back after the firmware's clean-up. Android 7 and older: GuardSetup writes the setting itself.
            if (sdk >= 27) add(Step("cmd notification allow_listener $listener"))
            if (declaresHome && !xiaomi) {
                if (sdk >= 29) add(Step("cmd role add-role-holder --user 0 android.app.role.HOME $pkg"))
                else if (sdk >= 24) add(Step("cmd package set-home-activity --user 0 $activity"))
                else if (sdk >= 23) add(Step("pm set-home-activity $activity"))
            }
        }
    }
}
