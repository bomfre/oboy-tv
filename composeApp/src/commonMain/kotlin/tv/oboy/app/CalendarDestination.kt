package tv.oboy.app

import androidx.compose.runtime.Composable
import tv.oboy.app.features.calendar.CalendarScreen
import tv.oboy.app.navigation.CalendarRoute
import tv.oboy.app.navigation.DetailRoute
import tv.oboy.app.navigation.OboyNavigator

@Composable
internal fun CalendarDestination(
    route: CalendarRoute,
    navController: OboyNavigator,
) {
    val onBack = rememberGuardedPopBackStack(navController, route)
    CalendarScreen(
        onBack = onBack,
        onOpenSeries = { entry ->
            navController.navigate(DetailRoute(type = entry.contentType, id = entry.contentId, title = entry.name))
        },
    )
}
