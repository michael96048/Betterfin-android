package dev.jdtech.jellyfin.betterfin.session

object SetupNavReset {
    fun singleUsersStack(usersRoute: String = "UsersRoute"): List<String> = listOf(usersRoute)

    fun launchSingleTop(stack: List<String>, route: String): List<String> {
        if (stack.lastOrNull() == route) return stack
        val existing = stack.indexOf(route)
        return if (existing >= 0) stack.take(existing + 1) else stack + route
    }
}
