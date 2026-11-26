package com.tripperwipper.app.routing

import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TripperIcon
import com.tripperwipper.app.protocol.TripperPacketAssembler
import com.tripperwipper.app.protocol.TripperPacketDecoder
import com.tripperwipper.app.protocol.VirtualPodState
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

    private val _activeDestinationName = MutableStateFlow<String?>(null)
    val activeDestinationName: StateFlow<String?> = _activeDestinationName.asStateFlow()

    private val _isNavigating = MutableStateFlow(false)
    val isNavigating: StateFlow<Boolean> = _isNavigating.asStateFlow()

    fun startRoute(destinationName: String, route: NavigationRoute) {
        stopRoute()
        _activeDestinationName.value = destinationName
        _activeRoute.value = route
        _isNavigating.value = true

        simulationJob = scope.launch(Dispatchers.Default) {
            val steps = route.steps
            if (steps.isEmpty()) {
                pushNavState(NavState.Inactive)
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
                    val etaTime = now.plusSeconds(
                        (route.totalDurationSeconds * (distRemaining.toFloat() / currentStep.distanceMeters.coerceAtLeast(1))).toLong()
                    )

                    val activeNav = NavState.Active(
                        primaryIcon = currentStep.icon,
                        distanceMeters = distRemaining,
                        etaHour24 = etaTime.hour,
                        etaMinute = etaTime.minute,
                        remainingMinutes = (totalRemaining / 600).coerceAtLeast(1),
                        totalDistanceMeters = totalRemaining,
                        rawInstruction = currentStep.instruction,
                        nextIcon = nextStep?.icon ?: TripperIcon.BLANK
                    )
                    pushNavState(activeNav)

                    delay(1500L)
                    distRemaining -= 35 // Simulates realistic ~70-80 km/h progression
                }
            }

            val arrivedNav = NavState.Active(
                primaryIcon = TripperIcon.DESTINATION,
                distanceMeters = 0,
                rawInstruction = "You have arrived at $destinationName!"
            )
            pushNavState(arrivedNav)
            delay(5000L)
            stopRoute()
        }
    }

    private fun pushNavState(state: NavState) {
        SessionStateBus.updateNavState(state)
        if (state is NavState.Active) {
            val packet = TripperPacketAssembler.navigationPacket(
                nav = state,
                prefs = SessionStateBus.displayPrefs.value,
                isNight = false
            )
            SessionStateBus.updateVirtualPodState(TripperPacketDecoder.decode(packet))
        } else {
            SessionStateBus.updateVirtualPodState(VirtualPodState())
        }
    }

    fun stopRoute() {
        simulationJob?.cancel()
        simulationJob = null
        _activeRoute.value = null
        _activeDestinationName.value = null
        _isNavigating.value = false
        pushNavState(NavState.Inactive)
    }
}
