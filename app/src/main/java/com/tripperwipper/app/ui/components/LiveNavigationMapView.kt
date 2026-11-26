package com.tripperwipper.app.ui.components

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tripperwipper.app.routing.NavigationRoute
import com.tripperwipper.app.ui.theme.HunterColors
import com.tripperwipper.app.ui.theme.OneUiShapes
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

private const val OPENFREEMAP_FIORD_STYLE_URL = "https://tiles.openfreemap.org/styles/fiord"
private const val OPENFREEMAP_POSITRON_STYLE_URL = "https://tiles.openfreemap.org/styles/positron"

@SuppressLint("ClickableViewAccessibility")
@Composable
fun LiveNavigationMapView(
    currentLat: Double?,
    currentLng: Double?,
    route: NavigationRoute?,
    destinationName: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDarkTheme = isSystemInDarkTheme()
    val mapStyleUrl = if (isDarkTheme) OPENFREEMAP_FIORD_STYLE_URL else OPENFREEMAP_POSITRON_STYLE_URL

    var activeMap by remember { mutableStateOf<MapLibreMap?>(null) }

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
            // Disallow parent scroll container from intercepting map pan/zoom gestures
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    Box(
        modifier = modifier
            .clip(OneUiShapes.CardShape)
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.getMapAsync { map ->
                    activeMap = map
                    map.setStyle(mapStyleUrl) {
                        map.clear()

                        if (route != null && route.polyline.isNotEmpty()) {
                            val latLngs = route.polyline.map { LatLng(it.lat, it.lng) }
                            map.addPolyline(
                                PolylineOptions()
                                    .addAll(latLngs)
                                    .color(0xFF387AFF.toInt()) // Vibrant Hunter/OneUi Blue
                                    .width(6.5f)
                            )

                            // Start marker
                            map.addMarker(
                                MarkerOptions()
                                    .position(latLngs.first())
                                    .title("Start")
                            )

                            // Destination marker
                            map.addMarker(
                                MarkerOptions()
                                    .position(latLngs.last())
                                    .title(destinationName ?: "Destination")
                            )

                            // Zoom and center camera to encompass the full route
                            val boundsBuilder = LatLngBounds.Builder()
                            latLngs.forEach { boundsBuilder.include(it) }
                            runCatching {
                                map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 100))
                            }
                        } else if (currentLat != null && currentLng != null) {
                            val userPos = LatLng(currentLat, currentLng)
                            map.addMarker(
                                MarkerOptions()
                                    .position(userPos)
                                    .title("You are here")
                            )
                            map.animateCamera(
                                CameraUpdateFactory.newCameraPosition(
                                    CameraPosition.Builder()
                                        .target(userPos)
                                        .zoom(14.5)
                                        .build()
                                )
                            )
                        }
                    }
                }
            }
        )

        // Floating "Re-center on My Location" action button
        if (currentLat != null && currentLng != null) {
            FloatingActionButton(
                onClick = {
                    activeMap?.animateCamera(
                        CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder()
                                .target(LatLng(currentLat, currentLng))
                                .zoom(15.0)
                                .build()
                        )
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .size(42.dp),
                shape = CircleShape,
                containerColor = HunterColors.OneUiElevated,
                contentColor = HunterColors.OneUiBlue
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Center Location",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
