package org.umn.booth.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

private class MapTarget(var latitude: Double, var longitude: Double, var hasFocus: Boolean = false)

/** OpenStreetMap (osmdroid) preview with a single pin; taps optionally move the pin. */
@Composable
fun OsmMapView(
    latitude: Double,
    longitude: Double,
    modifier: Modifier = Modifier,
    title: String? = null,
    onTap: ((Double, Double) -> Unit)? = null
) {
    val context = LocalContext.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentTitle by rememberUpdatedState(title)

    val mapView = remember {
        val config = Configuration.getInstance()
        config.load(context, context.getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE))
        config.userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(16.0)
        }
    }
    val marker = remember {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            mapView.overlays.add(this)
        }
    }
    val tapOverlay = remember {
        MapEventsOverlay(context, object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                val tap = currentOnTap ?: return false
                if (p != null) tap(p.latitude, p.longitude)
                return p != null
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
    }
    remember { mapView.overlays.add(tapOverlay) }
    val applied = remember { MapTarget(latitude, longitude) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(mapView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { view ->
            val nextTitle = currentTitle ?: ""
            if (marker.title != nextTitle) marker.title = nextTitle
            val targetMoved = !applied.hasFocus || applied.latitude != latitude || applied.longitude != longitude
            if (targetMoved) {
                val point = GeoPoint(latitude, longitude)
                marker.position = point
                marker.title = nextTitle
                view.controller.setCenter(point)
                applied.latitude = latitude
                applied.longitude = longitude
                applied.hasFocus = true
            }
            view.invalidate()
        }
    )
}
