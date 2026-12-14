package com.secq.app.security

/**
 * Decides whether a Settings or package installer screen is one that could turn SecQ off or
 * remove it: SecQ's App info (uninstall, force stop, clear storage), its accessibility service
 * page, its device admin deactivation page, or the "uninstall SecQ?" dialog.
 *
 * Plain Kotlin so it can be unit tested; the accessibility service turns the on-screen views into
 * [Node]s.
 */
object TamperGuard {

    /** Packages that host those screens on common phones, besides the ones found at runtime. */
    val KNOWN_PACKAGES = setOf(
        "com.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.samsung.accessibility",
        "com.miui.securitycenter",
    )

    /**
     * One piece of text on screen.
     * @param insideControl true if the text or any parent is tappable or editable: a row in a
     *   list of apps, a search box, a switch. Those just mention SecQ and stay open.
     */
    data class Node(val text: CharSequence?, val insideControl: Boolean)

    /**
     * SecQ's own pages show its name as a plain heading or label (the App info header, the
     * accessibility page's title and description, the deactivate and uninstall dialogs). In lists
     * (all apps, battery, accessibility services) the name sits inside a tappable row, so those
     * lists, which people use for other apps too, stay open.
     */
    fun isSecQScreen(nodes: Iterable<Node>, names: Collection<String>): Boolean {
        val needles = names.map { it.trim() }.filter { it.length >= 3 }
        if (needles.isEmpty()) return false
        return nodes.any { node ->
            !node.insideControl && node.text?.let { text -> needles.any { text.contains(it, ignoreCase = true) } } == true
        }
    }

    /**
     * Whether a window from [pkg] should be checked at all.
     * @param unlockedPackage an app the user has just unlocked with SecQ's lock; unlocking it
     *   counts here too, so locking Settings itself doesn't ask twice.
     * @param guardUnlocked the user already entered the lock for these screens and hasn't left
     *   them since.
     */
    fun shouldCheck(
        pkg: String,
        enabled: Boolean,
        guardedPackages: Set<String>,
        unlockedPackage: String?,
        guardUnlocked: Boolean,
    ): Boolean = enabled && pkg in guardedPackages && !guardUnlocked && pkg != unlockedPackage
}
