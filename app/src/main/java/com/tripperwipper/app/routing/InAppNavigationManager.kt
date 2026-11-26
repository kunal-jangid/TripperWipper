package com.tripperwipper.app.routing

import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TripperIcon
import com.tripperwipper.app.service.SessionStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalTime

class InAppNavigationManager(
    private val scope: CoroutineScope
) {
    private var simulationJob: Job? = null
    private val _activeRoute = MutableStateFlow<NavigationRoute?>(null)
    val activeRoute: StateFlow<NavigationRoute?> = _activeRoute.asStateFlow()

    private val _isNavigating = MutableStateFlow(false)
    val isNavigating: StateFlow<Boolean> = _isNavigating.asStateFlow()

    fun startRoute(route: NavigationRoute) {
        stopRoute()
        _activeRoute.value = route
        _isNavigating.value = true

        simulationJob = scope.launch(Dispatchers.Default) {
            val steps = route.steps
            if (steps.isEmpty()) {
                SessionStateBus.updateNavState(NavState.Inactive)
                return@launch
            }

            for (i in steps.indices) {
                if (!isActive) break
                val currentStep = steps[i]
                val nextStep = if (i + 1 < steps.size) steps[i + 1] else null

                var distRemaining = currentStep.distanceMeters.coerceAtLeast(20)
                val totalRemaining = route.totalDistanceMeters - steps.take(i).sumOf { it.distanceMeters }

                while (distRemaining > 0 && isActive) {
                    val now = LocalTime.now()
                    val etaTime = now.plusSeconds((route.totalDurationSeconds * (distRemaining.toFloat() / currentStep.distanceMeters.coerceAtLeast(1))).toLong())

                    SessionStateBus.updateNavState(
                        NavState.Active(
                            primaryIcon = currentStep.icon,
                            distanceMeters = distRemaining,
                            etaHour24 = etaTime.hour,
                            etaMinute = etaTime.minute,
                            remainingMinutes = (totalRemaining / 600).coerceAtLeast(1),
                            totalDistanceMeters = totalRemaining,
                            rawInstruction = currentStep.instruction,
                            nextIcon = nextStep?.icon ?: TripperIcon.BLANK
                        )
                    )

                    delay(1500L)
                    distRemaining -= 35 // Simulates ~80 km/h progression
                }
            }

            SessionStateBus.updateNavState(
                NavState.Active(
                    primaryIcon = TripperIcon.DESTINATION,
                    distanceMeters = 0,
                    rawInstruction = "You have arrived at your destination!"
                )
            )
            delay(5000L)
            stopRoute()
        }
    }

    fun stopRoute() {
        simulationJob?.cancel()
        simulationJob = null
        _activeRoute.value = null
        _isNavigating.value = false
        SessionStateBus.updateNavState(NavState.Inactive)
    }
}
