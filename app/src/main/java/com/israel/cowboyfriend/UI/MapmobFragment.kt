package com.israel.cowboyfriend.UI

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.MAP_ELEMENT_BONES
import com.israel.cowboyfriend.classes.MAP_ELEMENT_GATE
import com.israel.cowboyfriend.classes.MAP_ELEMENT_PEN
import com.israel.cowboyfriend.classes.MapElement
import com.israel.cowboyfriend.classes.Pasture
import com.israel.cowboyfriend.classes.PastureGeometry
import com.israel.cowboyfriend.classes.RanchStats
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.global.CURRENT_LATITUDE_PREF
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LATITUDE
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LONGITUDE
import com.israel.cowboyfriend.global.CURRENT_LONGTUDE_PREF
import com.israel.cowboyfriend.global.GET_CURRENT_SINGLE_LOCATION_KEY
import com.israel.cowboyfriend.global.getStringFromCalendar
import com.israel.cowboyfriend.global.setStringInPreference
import com.israel.cowboyfriend.services.ServiceFindSingleLocation
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import com.mapbox.bindgen.Value
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.extension.style.expressions.dsl.generated.rgba
import com.mapbox.maps.extension.style.layers.generated.HeatmapLayer
import com.mapbox.maps.extension.style.layers.generated.heatmapLayer
import com.mapbox.maps.extension.style.layers.getLayerAs
import com.mapbox.maps.extension.style.layers.properties.generated.Visibility
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.Style
import com.mapbox.maps.ScreenCoordinate
import com.mapbox.common.Cancelable
import com.mapbox.maps.extension.style.expressions.dsl.generated.interpolate
import com.mapbox.maps.extension.style.image.image
import com.mapbox.maps.extension.style.layers.generated.symbolLayer
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.extension.style.sources.generated.GeoJsonSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.extension.style.sources.getSourceAs
import com.mapbox.maps.extension.style.style
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotation
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.OnCircleAnnotationDragListener
import com.mapbox.maps.plugin.annotation.generated.OnCircleAnnotationLongClickListener
import com.mapbox.maps.plugin.annotation.generated.OnPolygonAnnotationClickListener
import com.mapbox.maps.plugin.annotation.generated.PolygonAnnotation
import com.mapbox.maps.plugin.annotation.generated.PolygonAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PolygonAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createCircleAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolygonAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationClickListener
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationDragListener
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationLongClickListener
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.gestures.addOnMapClickListener
import com.mapbox.maps.plugin.gestures.addOnMapLongClickListener
import com.mapbox.maps.plugin.animation.MapAnimationOptions
import com.mapbox.maps.plugin.animation.camera
import com.mapbox.maps.plugin.animation.easeTo
import java.util.Calendar
import java.util.UUID

/**
 * The map screen (Mapbox) in the style of the app: a map in a warm dusk light, my location as a cowboy on a horse,
 * a pin for every cow that has a location. the details of a cow are not drawn on the map, they appear in a
 * parchment popup only when its pin is tapped (and the popup closes when the map is tapped).
 */
class MapmobFragment : Fragment() {
    private var llLoadLocation: View? = null
    private var ivLoadLocation: ImageView? = null
    private var tvMapCount: TextView? = null
    private var fbRefresh: FloatingActionButton? = null
    private var mapView: MapView? = null
    private var myMapboxMap: MapboxMap? = null
    private var myViewModelSupbase: MyViewModelSupbase? = null
    private var pointAnnotationManager: PointAnnotationManager? = null

    //the plates under the pins (the number of the cow and two digits of its birth year): their own manager, created before the
    //pins so the pins are drawn above the plates. the plates are pictures (not map text), so they also show without a network
    private var labelsManager: PointAnnotationManager? = null
    //the picture of a plate by what is written on it (many cows share the same picture, so it is made once)
    private val labelBitmaps = HashMap<String, android.graphics.Bitmap>()

    //the style (with the layer of my location) is loaded once; a location that arrives earlier waits here
    private var styleRequested = false
    private var styleLoaded = false
    private var pendingMyLocation: Point? = null

    //the cow behind every pin (by the id of the annotation), so a tap on a pin can show the details of its cow
    private val cowsByAnnotation = HashMap<String, Cow>()
    //the popup that is open now (a child of the popup layer over the map), null when none, and the place of its pin
    private var currentPopup: View? = null
    private var popupPoint: Point? = null
    //how many pixels of the icon are above its point (the popup stands on top of them)
    private var popupAnchorHeight = 0
    //the size of the icon of the popup (relative to its picture) before the zoom scale: the popup follows the icon size
    private var popupIconFactor = 1.0
    //the scale of the icons that follows the zoom of the map (see zoomScale), 1.0 at the default zoom
    private var zoomScaleNow = 1.0

    //the map elements (gates, ...): their own pin manager, and the element behind every icon (by the id of the annotation)
    private var elementsManager: PointAnnotationManager? = null
    private val elementsByAnnotation = HashMap<String, MapElement>()
    private val gateBitmap by lazy { AppCompatResources.getDrawable(requireContext(), R.drawable.ic_map_gate)!!.toBitmap() }

    //result message (success / failure) of adding or removing an element; hides itself after a few seconds
    private var resultBanner: View? = null
    private var ivResultIcon: ImageView? = null
    private var tvResultText: TextView? = null
    private val resultHandler = Handler(Looper.getMainLooper())
    private val hideResultRunnable = Runnable { hideResult() }
    private var popupLayer: FrameLayout? = null
    //follows the camera so the popup stays above its pin while the map moves
    private var cameraSubscription: Cancelable? = null

    //the map type: false = the normal map (dusk), true = the satellite
    private var isSatellite = false
    private var fbMapType: FloatingActionButton? = null

    //the heat map: its button, the mode (MyViewModelSupbase.HEAT_*) and the cows it is made from
    private var fbHeat: FloatingActionButton? = null
    private var heatMode = MyViewModelSupbase.HEAT_OFF
    private var lastCows: List<Cow> = emptyList()
    //the camera has to be fitted to the heat points as soon as there are some
    private var heatFitPending = false

    //the pin images are made once from the drawables
    private val cowPinBitmap by lazy { AppCompatResources.getDrawable(requireContext(), R.drawable.ic_map_cow_pin)!!.toBitmap() }
    private val corpsePinBitmap by lazy { AppCompatResources.getDrawable(requireContext(), R.drawable.ic_map_corpse_pin)!!.toBitmap() }
    //the cow pin with a small badge on its top corner: a health problem (rust cross) / another reason to attend the cow (amber "!")
    private val healthPinBitmap by lazy { pinWithBadge(R.drawable.ic_map_badge_health) }
    private val attentionPinBitmap by lazy { pinWithBadge(R.drawable.ic_map_badge_attention) }

    //a copy of the cow pin with the badge [badgeRes] drawn on its top right corner (the size stays the same as the plain pin, so
    //the tip of the pin and the popup above it do not move)
    private fun pinWithBadge(badgeRes: Int): android.graphics.Bitmap {
        val pin = cowPinBitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
        val badge = AppCompatResources.getDrawable(requireContext(), badgeRes)!!
        val size = (pin.width * 0.4f).toInt()
        badge.setBounds(pin.width - size, 0, pin.width, size)
        badge.draw(android.graphics.Canvas(pin))
        return pin
    }

    //the pin of a living cow: with the health badge when it has a health problem, with the attention badge when it needs
    //attention for another reason (a missing location is not counted: the cow is on the map), a plain pin otherwise
    private fun pinFor(cow: Cow): android.graphics.Bitmap {
        val issues = CowIssues.of(cow).filter { it != "no_location" }
        return when {
            "health_issue" in issues -> healthPinBitmap
            issues.isNotEmpty() -> attentionPinBitmap
            else -> cowPinBitmap
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        val view = inflater.inflate(R.layout.fragment_mapmob, container, false)
        init(view)
        initializeAnnotation()
        myViewModelSupbase = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        setObservers()
        getCowDetails()
        return view
    }

    /**
     * set observers
     */
    private fun setObservers() {
        myViewModelSupbase?._cowsDetails?.observe(viewLifecycleOwner) {
            if (it != null) {
                showMarkers(it)
            }
        }
        //the grazing areas are drawn again whenever the list changes
        myViewModelSupbase?.map?.pastures?.observe(viewLifecycleOwner) { showPastures(it) }
        //the elements of the user (gates, ...) are drawn again whenever the list changes
        myViewModelSupbase?.map?.mapElements?.observe(viewLifecycleOwner) {
            if (it != null) showElements(it)
        }
    }

    private fun init(view: View) {
        mapView = view.findViewById(R.id.mapView)
        tvMapCount = view.findViewById(R.id.tvMapCount)
        llLoadLocation = view.findViewById(R.id.llLoadLocation)
        ivLoadLocation = view.findViewById(R.id.ivLoadLocation)
        fbRefresh = view.findViewById(R.id.fbRefresh1)
        fbRefresh?.setOnClickListener {
            gotoMySingleLocation()
        }
        resultBanner = view.findViewById(R.id.resultBanner)
        ivResultIcon = view.findViewById(R.id.ivResultIcon)
        tvResultText = view.findViewById(R.id.tvResultText)
        resultBanner?.setOnClickListener { hideResult() }
        initDrawBar(view)
        popupLayer = view.findViewById(R.id.flPopupLayer)
        //the layer is positioned in screen coordinates (left to right) whatever the direction of the language
        popupLayer?.layoutDirection = View.LAYOUT_DIRECTION_LTR
        //the heat map button: off / all the cows / only the cows that need attention (see cycleHeatMode)
        fbHeat = view.findViewById(R.id.fbHeat)
        fbHeat?.setOnClickListener { cycleHeatMode() }
        fbMapType = view.findViewById(R.id.fbMapType)
        updateMapTypeButton()
        fbMapType?.setOnClickListener {
            isSatellite = !isSatellite
            updateMapTypeButton()
            applyMapStyle()
        }
    }

    //the toggle is brass for the normal map and turquoise while the satellite is shown
    private fun updateMapTypeButton() {
        val color = ContextCompat.getColor(requireContext(), if (isSatellite) R.color.ww_turquoise else R.color.ww_brass)
        fbMapType?.backgroundTintList = android.content.res.ColorStateList.valueOf(color)
    }

    private fun setFilter() {
        val filter = IntentFilter(GET_CURRENT_SINGLE_LOCATION_KEY)
        //ContextCompat registers the receiver as not exported on every version of Android
        ContextCompat.registerReceiver(requireActivity(), brdReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onDestroy() {
        super.onDestroy()
        activity?.unregisterReceiver(brdReceiver)
    }

    override fun onStart() {
        super.onStart()
        setFilter()
    }

    /**
     * the manager of the cow pins is created once, with one click listener: a tap on a pin opens the popup of its cow,
     * a tap on the empty map closes the popup
     */
    private fun initializeAnnotation() {
        //the grazing areas are drawn under everything else: the fill, the outline and the name of each area (their managers are created first)
        pastureFillManager = mapView?.annotations?.createPolygonAnnotationManager()
        pastureLineManager = mapView?.annotations?.createPolylineAnnotationManager()
        pastureLabelManager = mapView?.annotations?.createPointAnnotationManager()
        //a tap on an area opens its popup (while an area is drawn the tap goes to the map and adds a corner)
        pastureFillManager?.addClickListener(OnPolygonAnnotationClickListener { annotation ->
            if (drawing) {
                false
            } else {
                showPasturePopup(annotation)
                true
            }
        })
        //the plates have no click listener: a tap goes to the pin (or to the map), so the tap on a pin works as before
        labelsManager = mapView?.annotations?.createPointAnnotationManager()
        pointAnnotationManager = mapView?.annotations?.createPointAnnotationManager()
        pointAnnotationManager?.addClickListener(OnPointAnnotationClickListener { annotation ->
            showCowPopup(annotation)
            true
        })
        //a long press on a pin takes the place of its cow off the map (after a question; the cow itself is not deleted)
        pointAnnotationManager?.addLongClickListener(OnPointAnnotationLongClickListener { annotation ->
            askRemoveCowFromMap(annotation)
            true
        })
        //the elements (gates, bones, ...) have their own manager, created after the cows so they are drawn above them
        elementsManager = mapView?.annotations?.createPointAnnotationManager()
        elementsManager?.addClickListener(OnPointAnnotationClickListener { annotation ->
            showElementPopup(annotation)
            true
        })
        //a long press on an element (a gate, bones) asks whether to delete it, and a yes deletes it
        elementsManager?.addLongClickListener(OnPointAnnotationLongClickListener { annotation ->
            askDeleteElement(annotation)
            true
        })
        //an element can be dragged with a finger: its popup closes while it moves, and its new place is saved when the finger is lifted
        elementsManager?.addDragListener(object : OnPointAnnotationDragListener {
            override fun onAnnotationDragStarted(annotation: com.mapbox.maps.plugin.annotation.Annotation<*>) {
                closePopup()
            }

            override fun onAnnotationDrag(annotation: com.mapbox.maps.plugin.annotation.Annotation<*>) {}

            override fun onAnnotationDragFinished(annotation: com.mapbox.maps.plugin.annotation.Annotation<*>) {
                (annotation as? PointAnnotation)?.let { moveElementTo(it) }
            }
        })
        //the drawing of a grazing area is on top of everything: the preview of the area and its corners (a corner can be dragged and deleted)
        draftFillManager = mapView?.annotations?.createPolygonAnnotationManager()
        draftLineManager = mapView?.annotations?.createPolylineAnnotationManager()
        draftVertexManager = mapView?.annotations?.createCircleAnnotationManager()
        draftVertexManager?.addDragListener(object : OnCircleAnnotationDragListener {
            override fun onAnnotationDragStarted(annotation: com.mapbox.maps.plugin.annotation.Annotation<*>) {}

            override fun onAnnotationDrag(annotation: com.mapbox.maps.plugin.annotation.Annotation<*>) {
                (annotation as? CircleAnnotation)?.let { moveDraftCorner(it) }
            }

            override fun onAnnotationDragFinished(annotation: com.mapbox.maps.plugin.annotation.Annotation<*>) {
                (annotation as? CircleAnnotation)?.let { moveDraftCorner(it) }
            }
        })
        draftVertexManager?.addLongClickListener(OnCircleAnnotationLongClickListener { annotation ->
            removeDraftCorner(annotation)
            true
        })
        //the style has a dusk light that darkens the layers that have no emissive strength: the colors of the areas and of the corners must stay as they are
        pastureFillManager?.fillEmissiveStrength = 1.0
        pastureLineManager?.lineEmissiveStrength = 1.0
        draftFillManager?.fillEmissiveStrength = 1.0
        draftLineManager?.lineEmissiveStrength = 1.0
        draftVertexManager?.circleEmissiveStrength = 1.0
        //a tap on the empty map closes the popup, or adds a corner while an area is drawn
        mapView?.mapboxMap?.addOnMapClickListener { point ->
            if (drawing) {
                addDraftCorner(point)
                true
            } else {
                closePopup()
                false
            }
        }
        //a long press on the empty map opens the list of the elements that can be added there (nothing while an area is drawn)
        mapView?.mapboxMap?.addOnMapLongClickListener { point ->
            if (!drawing) {
                closePopup()
                showAddElementDialog(point)
            }
            true
        }
        //keep the popup above its pin while the map moves
        cameraSubscription = mapView?.mapboxMap?.subscribeCameraChanged {
            updateIconScale()
            positionPopup()
        }
    }

    override fun onDestroyView() {
        cameraSubscription?.cancel()
        cameraSubscription = null
        //the pictures of the plates are not needed when the screen is gone
        labelBitmaps.clear()
        resultHandler.removeCallbacks(hideResultRunnable)
        super.onDestroyView()
    }

    /**
     * show the loading plate (the spinning horseshoe with the message) and ask the service for the current location
     */
    private fun gotoMySingleLocation() {
        llLoadLocation?.visibility = View.VISIBLE
        (ivLoadLocation?.drawable as? android.graphics.drawable.Animatable)?.start()
        //the phone may not allow a foreground service at this moment (the app is resumed while the screen is still locked): that must
        //not close the app, the location is asked again the next time the map is shown or the locate button is tapped
        try {
            activity?.startForegroundService(Intent(context, ServiceFindSingleLocation::class.java))
        } catch (e: IllegalStateException) {
            android.util.Log.w("Map", "the location service could not start now", e)
            hideLoadLocation()
        }
    }

    private fun hideLoadLocation() {
        (ivLoadLocation?.drawable as? android.graphics.drawable.Animatable)?.stop()
        llLoadLocation?.visibility = View.GONE
    }

    /**
     * define broadcast receiver for getting current location
     */
    private val brdReceiver = object : BroadcastReceiver() {
        override fun onReceive(arg0: Context, inn: Intent) {
            if (inn.action == GET_CURRENT_SINGLE_LOCATION_KEY) {
                val latitude = inn.extras?.getDouble(CURRENT_LOCATION_LATITUDE)
                val longitude = inn.extras?.getDouble(CURRENT_LOCATION_LONGITUDE)

                if (latitude != null && longitude != null) {
                    //save locally the current location
                    setStringInPreference(activity, CURRENT_LATITUDE_PREF, latitude.toString())
                    setStringInPreference(activity, CURRENT_LONGTUDE_PREF, longitude.toString())
                    hideLoadLocation()
                    showMyLocation(Point.fromLngLat(longitude, latitude))
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (isAdded) {
            myMapboxMap = mapView?.mapboxMap
            loadMapStyle()
            //the ranch dashboard asked for a heat map: it is turned on (the style may still be loading: its callback fills it)
            val asked = myViewModelSupbase?.pendingHeatMode ?: MyViewModelSupbase.HEAT_OFF
            if (asked != MyViewModelSupbase.HEAT_OFF) {
                myViewModelSupbase?.pendingHeatMode = MyViewModelSupbase.HEAT_OFF
                heatMode = asked
                applyHeatMode(fitCamera = true)
            }
            gotoMySingleLocation()
        }
    }

    /**
     * loads the map style once: the Standard style in a warm dusk light (the Wild West colors), without the clutter of
     * the points of interest, and with the layer of my location (the cowboy on the horse), which is moved by [showMyLocation]
     */
    private fun loadMapStyle() {
        if (styleRequested) return
        styleRequested = true
        applyMapStyle()
    }

    /**
     * loads the style of the chosen map type (the normal map or the satellite) with the layer of my location; the cow
     * pins are annotations and stay on the map when the style is replaced
     */
    private fun applyMapStyle() {
        styleLoaded = false
        val riderBitmap = AppCompatResources.getDrawable(requireContext(), R.drawable.ic_rider_marker)!!.toBitmap()

        myMapboxMap?.loadStyle(
            style(if (isSatellite) Style.STANDARD_SATELLITE else Style.STANDARD) {
                //the heat map of the cows (hidden until the heat button / the ranch dashboard turns it on): the more cows
                //in a place, the warmer it is (dark turquoise, brass, orange, rust)
                +geoJsonSource(HEAT_SOURCE) { }
                +heatmapLayer(HEAT_LAYER, HEAT_SOURCE) {
                    visibility(Visibility.NONE)
                    heatmapRadius(
                        interpolate {
                            linear()
                            zoom()
                            stop { literal(10.0); literal(26.0) }
                            stop { literal(16.0); literal(60.0) }
                            stop { literal(19.0); literal(110.0) }
                        }
                    )
                    heatmapOpacity(0.85)
                    heatmapColor(
                        interpolate {
                            linear()
                            heatmapDensity()
                            stop { literal(0.0); rgba(63.0, 124.0, 116.0, 0.0) }
                            stop { literal(0.2); rgba(63.0, 124.0, 116.0, 0.55) }
                            stop { literal(0.45); rgba(228.0, 205.0, 134.0, 0.8) }
                            stop { literal(0.7); rgba(232.0, 146.0, 75.0, 0.9) }
                            stop { literal(1.0); rgba(181.0, 69.0, 29.0, 0.95) }
                        }
                    )
                }
                +image(RIDER_IMAGE, riderBitmap)
                +geoJsonSource(RIDER_SOURCE) { }
                +symbolLayer(layerId = RIDER_LAYER, sourceId = RIDER_SOURCE) {
                    iconImage(RIDER_IMAGE)
                    iconAnchor(IconAnchor.CENTER)
                    iconIgnorePlacement(true)
                    iconAllowOverlap(true)
                    //the cowboy is smaller than its picture and grows / shrinks with the zoom, like the other icons
                    iconSize(
                        interpolate {
                            linear()
                            zoom()
                            stop { literal(ZOOM_MIN); literal(RIDER_BASE_SCALE * zoomScale(ZOOM_MIN)) }
                            stop { literal(ZOOM_DEFAULT); literal(RIDER_BASE_SCALE) }
                            stop { literal(ZOOM_MAX); literal(RIDER_BASE_SCALE * zoomScale(ZOOM_MAX)) }
                        }
                    )
                }
            }
        ) { style ->
            //a warm light, and only the labels that help to find the way
            if (!isSatellite) style.setStyleImportConfigProperty("basemap", "lightPreset", Value.valueOf("dusk"))
            style.setStyleImportConfigProperty("basemap", "showPointOfInterestLabels", Value.valueOf(false))
            style.setStyleImportConfigProperty("basemap", "showTransitLabels", Value.valueOf(false))
            styleLoaded = true
            //the pin layers may have been created again with the style: set their size for the current zoom
            updateIconScale(force = true)
            pendingMyLocation?.let { updateMyLocationLayer(it) }
            updateHeatLayer()
        }
    }

    //the heat button cycles: off -> all the cows -> only the cows that need attention -> off
    private fun cycleHeatMode() {
        heatMode = (heatMode + 1) % 3
        applyHeatMode(fitCamera = heatMode != MyViewModelSupbase.HEAT_OFF)
    }

    /**
     * turns the heat map to [heatMode]: the layer and its points, the button color and a short message. when the heat map is
     * on, the camera shows all its points ([fitCamera]); my location does not move the camera while it is on
     */
    private fun applyHeatMode(fitCamera: Boolean) {
        val color = if (heatMode == MyViewModelSupbase.HEAT_OFF) R.color.ww_brass else R.color.ww_rust
        fbHeat?.backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), color))
        updateHeatLayer()
        showResult(
            when (heatMode) {
                MyViewModelSupbase.HEAT_ALL -> R.string.map_heat_all
                MyViewModelSupbase.HEAT_ATTENTION -> R.string.map_heat_attention
                else -> R.string.map_heat_off
            },
            true
        )
        //the cows may not be loaded yet: then the camera is fitted when they arrive (see showMarkers)
        heatFitPending = fitCamera
        if (fitCamera && heatPoints().isNotEmpty()) {
            fitCameraToHeatPoints()
            heatFitPending = false
        }
    }

    //the points of the heat map for the current mode (the living cows with a location, or only the ones that need attention)
    private fun heatPoints(): List<Point> {
        val stats = RanchStats(lastCows)
        val points = if (heatMode == MyViewModelSupbase.HEAT_ATTENTION) stats.attentionPoints else stats.allPoints
        return points.map { Point.fromLngLat(it.first, it.second) }
    }

    //fills the heat source with the points of the current mode and shows / hides the heat layer
    private fun updateHeatLayer() {
        if (!styleLoaded) return
        val on = heatMode != MyViewModelSupbase.HEAT_OFF
        val points = if (on) heatPoints() else emptyList()
        myMapboxMap?.getStyle { style ->
            style.getSourceAs<GeoJsonSource>(HEAT_SOURCE)
                ?.featureCollection(FeatureCollection.fromFeatures(points.map { Feature.fromGeometry(it) }))
            style.getLayerAs<HeatmapLayer>(HEAT_LAYER)?.visibility(if (on) Visibility.VISIBLE else Visibility.NONE)
        }
    }

    //moves the camera so that all the points of the heat map are on the screen
    private fun fitCameraToHeatPoints() {
        val points = heatPoints()
        if (points.isEmpty()) return
        val map = myMapboxMap ?: return
        val camera = map.cameraForCoordinates(points, CameraOptions.Builder().build(), EdgeInsets(120.0, 80.0, 120.0, 80.0), 17.0, null)
        map.setCamera(camera)
    }

    /**
     * the current location arrived: move the camera to it and put the cowboy on the horse there
     */
    private fun showMyLocation(point: Point) {
        //while the heat map is on the camera shows the whole herd: it does not jump to my location
        if (heatMode == MyViewModelSupbase.HEAT_OFF) {
            myMapboxMap?.setCamera(
                CameraOptions.Builder()
                    .zoom(15.0)
                    .center(point)
                    .build()
            )
        }
        pendingMyLocation = point
        if (styleLoaded) updateMyLocationLayer(point)
    }

    //moves the cowboy on the horse to the point (the style is already loaded)
    private fun updateMyLocationLayer(point: Point) {
        myMapboxMap?.getStyle { style ->
            style.getSourceAs<GeoJsonSource>(RIDER_SOURCE)?.feature(Feature.fromGeometry(point))
        }
    }

    /**
     * show all the cow pins (only the cows that have a location) and the counter of them
     */
    fun showMarkers(details: List<Cow>) {
        closePopup()
        pointAnnotationManager?.deleteAll()
        //the plates are drawn again together with the pins
        labelsManager?.deleteAll()
        cowsByAnnotation.clear()

        var count = 0
        for (item in details) {
            if (item.longitude != null && item.latitude != null) {
                addMarker(item)
                count++
            }
        }
        tvMapCount?.text = getString(R.string.map_cows_count, count)
        tvMapCount?.visibility = if (count > 0) View.VISIBLE else View.GONE
        //the heat map follows the cows
        lastCows = details
        updateHeatLayer()
        //the map around the cows is saved on the phone (once in a while), so it is there without a network
        context?.let { ctx ->
            com.israel.cowboyfriend.offline.OfflineMapRegion.ensureDownloaded(
                ctx, details.filter { it.latitude != null && it.longitude != null }.map { Point.fromLngLat(it.longitude!!, it.latitude!!) }
            )
        }
        if (heatFitPending && heatPoints().isNotEmpty()) {
            fitCameraToHeatPoints()
            heatFitPending = false
        }
    }

    /**
     * add the pin of one cow: a brass pin with a cow face, or a dark pin with a skull for a dead cow, with a small plate under
     * it that shows the number of the cow and two digits of its birth year. the other details wait for a tap on the pin
     */
    private fun addMarker(cow: Cow) {
        //if the fragment is not attached to activity
        activity ?: return

        val options = PointAnnotationOptions()
            .withPoint(Point.fromLngLat(cow.longitude!!, cow.latitude!!))
            .withIconImage(if (cow.isCorpse) corpsePinBitmap else pinFor(cow))
            //the tip of the pin is the place of the cow
            .withIconAnchor(IconAnchor.BOTTOM)
        pointAnnotationManager?.create(options)?.let { cowsByAnnotation[it.id] = cow }

        //the plate hangs under the tip of the pin (a cow without a number has no plate)
        labelBitmap(cow)?.let { plate ->
            labelsManager?.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(cow.longitude!!, cow.latitude!!))
                    .withIconImage(plate)
                    .withIconAnchor(IconAnchor.TOP)
                    //a little gap, so the plate does not cover the tip of the pin
                    .withIconOffset(listOf(0.0, 2.0))
            )
        }
    }

    /**
     * the plate of a cow, a picture of a small tag: the number (bold) and after it the last two digits of the birth year
     * (smaller). a living cow has a parchment plate, a dead cow a dark one like its pin. the picture is made once for every
     * text and reused (null when the cow has no number)
     */
    private fun labelBitmap(cow: Cow): android.graphics.Bitmap? {
        val (number, year) = CowLabels.pinLabelParts(cow.number, cow.created_at) ?: return null
        val dead = cow.isCorpse
        val key = (if (dead) "dead|" else "alive|") + number + "|" + year.orEmpty()
        labelBitmaps[key]?.let { return it }
        val ctx = context ?: return null

        val density = resources.displayMetrics.density
        val boldFont = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.heebo_bold) ?: android.graphics.Typeface.DEFAULT_BOLD
        val fill = ContextCompat.getColor(ctx, if (dead) R.color.ww_iron else R.color.ww_parchment)
        val border = ContextCompat.getColor(ctx, if (dead) R.color.ww_brass else R.color.ww_saddle_dark)
        val numberPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = 13 * density
            color = ContextCompat.getColor(ctx, if (dead) R.color.ww_brass_light else R.color.ww_ink)
        }
        //the year is smaller and brown, like the year next to the number in the head of the cow card
        val yearPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = 10 * density
            color = ContextCompat.getColor(ctx, if (dead) R.color.ww_brass else R.color.ww_saddle)
        }

        val padX = 6 * density
        val padY = 2.5f * density
        val gap = 3 * density
        val stroke = 1.2f * density
        val numberWidth = numberPaint.measureText(number)
        val yearWidth = if (year != null) yearPaint.measureText(year) else 0f
        val metrics = numberPaint.fontMetrics
        val width = Math.ceil((padX * 2 + numberWidth + (if (year != null) gap + yearWidth else 0f)).toDouble()).toInt()
        val height = Math.ceil((padY * 2 + metrics.descent - metrics.ascent).toDouble()).toInt()

        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val plate = android.graphics.RectF(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2)
        val radius = 5 * density
        canvas.drawRoundRect(plate, radius, radius, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            color = fill
        })
        canvas.drawRoundRect(plate, radius, radius, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
            color = border
        })
        //the number and the year stand on the same line
        val baseline = padY - metrics.ascent
        canvas.drawText(number, padX, baseline, numberPaint)
        if (year != null) canvas.drawText(year, padX + numberWidth + gap, baseline, yearPaint)

        labelBitmaps[key] = bitmap
        return bitmap
    }

    /**
     * the popup of the tapped pin: the cow number with the two digits of the birth year, the cow type and the status
     * chips, as a parchment card standing on the pin
     */
    private fun showCowPopup(annotation: PointAnnotation) {
        val cow = cowsByAnnotation[annotation.id] ?: return
        val mapView = mapView ?: return
        closePopup()

        val popup = LayoutInflater.from(requireContext()).inflate(R.layout.popup_marker, mapView, false)
        popup.findViewById<TextView>(R.id.tvPopupNumber).text =
            getString(R.string.card_cow_number, cow.number?.toString() ?: "-")

        //the birth year as two digits next to the number
        val yearView = popup.findViewById<TextView>(R.id.tvPopupYear)
        val created = cow.created_at
        if (created != null) {
            val year = Calendar.getInstance().apply { timeInMillis = created }.get(Calendar.YEAR)
            yearView.text = String.format(java.util.Locale.US, "%02d", year % 100)
            yearView.visibility = View.VISIBLE
        } else {
            yearView.visibility = View.GONE
        }

        val typeView = popup.findViewById<TextView>(R.id.tvPopupType)
        //the cow type is saved in Hebrew: it is shown in the language of the app
        typeView.text = CowLabels.typeLabel(requireContext(), cow.cowType)
        typeView.visibility = if (cow.cowType.isNullOrBlank()) View.GONE else View.VISIBLE

        //alive (green) or corpse (dark stamp with the skull); a corpse is not "seen"
        val statusView = popup.findViewById<TextView>(R.id.tvPopupStatus)
        val seenView = popup.findViewById<TextView>(R.id.tvPopupSeen)
        if (cow.isCorpse) {
            styleChip(statusView, R.drawable.shape_ww_chip_dead_bg, R.drawable.ic_chip_skull, R.color.ww_brass_light)
            statusView.setText(R.string.corpse)
            seenView.visibility = View.GONE
        } else {
            styleChip(statusView, R.drawable.shape_ww_chip_ok_bg, R.drawable.ic_chip_check, R.color.ww_turquoise_dark)
            statusView.setText(R.string.map_status_alive)
            showSeenChip(cow, seenView)
        }

        attachPopup(popup, annotation.point, cowPinBitmap.height, COW_BASE_SCALE)
    }

    /**
     * the popup of the tapped element (gate, ...): its name and a delete button, above the icon of the element
     */
    private fun showElementPopup(annotation: PointAnnotation) {
        val element = elementsByAnnotation[annotation.id] ?: return
        val mapView = mapView ?: return
        closePopup()

        val popup = LayoutInflater.from(requireContext()).inflate(R.layout.popup_map_element, mapView, false)
        popup.findViewById<TextView>(R.id.tvElementName).setText(elementNameRes(element.type))
        popup.findViewById<View>(R.id.btnElementDelete).setOnClickListener {
            closePopup()
            deleteElement(element)
        }
        //the icon of an element is centered on its place, so the popup stands above the upper half of the icon
        attachPopup(popup, annotation.point, elementBitmap(element.type).height / 2, ELEMENT_BASE_SCALE)
    }

    /**
     * adds the popup to the layer over the map and places it above the point; [anchorHeight] is how many pixels of the
     * icon are above the point (the whole pin, or the upper half of a centered icon)
     */
    @android.annotation.SuppressLint("RtlHardcoded")
    private fun attachPopup(popup: View, point: Point, anchorHeight: Int, iconFactor: Double) {
        //the popup is added hidden to the layer over the map; it is shown (above the icon) when its size is known
        val layer = popupLayer ?: return
        popupAnchorHeight = anchorHeight
        popupIconFactor = iconFactor
        popup.visibility = View.INVISIBLE
        popup.setOnClickListener { closePopup() }
        layer.addView(
            popup,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                //the popup is placed with pixel margins from the left edge of the map, so it must stay LEFT also in a right to left language
                Gravity.TOP or Gravity.LEFT
            )
        )
        currentPopup = popup
        popupPoint = point
        popup.post { positionPopup(true) }
    }

    /**
     * puts the popup above its pin, centered on it and kept inside the screen. when the pin is too high for the popup
     * ([panIfNeeded]) the map is moved down a little so the whole popup is visible
     */
    private fun positionPopup(panIfNeeded: Boolean = false) {
        val popup = currentPopup ?: return
        val point = popupPoint ?: return
        val layer = popupLayer ?: return
        val map = mapView?.mapboxMap ?: return
        if (popup.width == 0 || layer.width == 0) return

        val density = resources.displayMetrics.density
        val margin = 8 * density
        val pin = map.pixelForCoordinate(point)
        val x = (pin.x.toFloat() - popup.width / 2f)
            .coerceIn(margin, maxOf(margin, layer.width - popup.width - margin))
        //the bottom of the popup touches the top of the pin image (the tip of the pin is the cow)
        //the icon is drawn smaller / bigger than its picture (base size and zoom), so the popup stands on the drawn icon
        val drawnAnchor = popupAnchorHeight * popupIconFactor * zoomScaleNow
        val y = pin.y.toFloat() - drawnAnchor.toFloat() - popup.height - 4 * density
        popup.translationX = x
        //the popup never goes above the counter chip and the scale bar at the top of the map
        val topLimit = 64 * density
        popup.translationY = maxOf(y, topLimit)
        popup.visibility = View.VISIBLE

        if (panIfNeeded && y < topLimit) {
            //move the camera up so the content (and the popup) moves down by the missing space
            val shift = topLimit - y + 8 * density
            val center = map.coordinateForPixel(
                ScreenCoordinate(layer.width / 2.0, layer.height / 2.0 - shift)
            )
            mapView?.camera?.easeTo(
                CameraOptions.Builder().center(center).build(),
                MapAnimationOptions.mapAnimationOptions { duration(300) }
            )
        }
    }

    //the seen chip of the popup: green when seen today, amber with a warning and the date of the last visit otherwise
    private fun showSeenChip(cow: Cow, seenView: TextView) {
        val last = cow.last_seen_at
        var seenToday = false
        var dateText: String? = null
        if (last != null) {
            val seen = Calendar.getInstance().apply { timeInMillis = last }
            val today = Calendar.getInstance()
            seenToday = seen.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                    && seen.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
            dateText = getStringFromCalendar(seen, "dd/MM/yy", requireContext())
        }
        if (seenToday) {
            styleChip(seenView, R.drawable.shape_ww_chip_ok_bg, R.drawable.ic_chip_check, R.color.ww_turquoise_dark)
            seenView.setText(R.string.status_seen_today)
        } else {
            styleChip(seenView, R.drawable.shape_ww_chip_warn_bg, R.drawable.ic_chip_warning, R.color.ww_saddle_dark)
            seenView.text = if (dateText != null) getString(R.string.status_not_seen_since, dateText) else getString(R.string.last_not_seen)
        }
        seenView.visibility = View.VISIBLE
    }

    //a chip like the ones of the cow card: the background, the icon in front and the color of the text and the icon
    private fun styleChip(chip: TextView, backgroundRes: Int, iconRes: Int, colorRes: Int) {
        val color = ContextCompat.getColor(requireContext(), colorRes)
        chip.setBackgroundResource(backgroundRes)
        chip.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        TextViewCompat.setCompoundDrawableTintList(chip, android.content.res.ColorStateList.valueOf(color))
        chip.setTextColor(color)
    }

    //closes the open popup, if any
    private fun closePopup() {
        currentPopup?.let { popupLayer?.removeView(it) }
        currentPopup = null
        popupPoint = null
    }

    /**
     * get details of all cows (and the elements the user added to the map)
     */
    private fun getCowDetails() {
        myViewModelSupbase?.dbGetCowsDetails()
        myViewModelSupbase?.map?.dbGetMapElements()
        myViewModelSupbase?.map?.dbGetPastures()
    }

    private val bonesBitmap by lazy { AppCompatResources.getDrawable(requireContext(), R.drawable.ic_map_bones)!!.toBitmap() }
    private val penBitmap by lazy { AppCompatResources.getDrawable(requireContext(), R.drawable.ic_map_pen)!!.toBitmap() }

    //the icon of an element by its type (unknown types, for example from a newer version of the app, show as a gate)
    private fun elementBitmap(type: String) = when (type) {
        MAP_ELEMENT_GATE -> gateBitmap
        MAP_ELEMENT_BONES -> bonesBitmap
        MAP_ELEMENT_PEN -> penBitmap
        else -> gateBitmap
    }

    //the name of an element by its type
    private fun elementNameRes(type: String) = when (type) {
        MAP_ELEMENT_GATE -> R.string.map_element_gate
        MAP_ELEMENT_BONES -> R.string.map_element_bones
        MAP_ELEMENT_PEN -> R.string.map_element_pen
        else -> R.string.map_element_gate
    }

    /**
     * a long press on the pin of a cow: asks whether to take its place off the map. a yes clears the place of the cow (the cow is not deleted, it just has no
     * pin any more), a no changes nothing
     */
    private fun askRemoveCowFromMap(annotation: PointAnnotation) {
        val cow = cowsByAnnotation[annotation.id] ?: return
        val ctx = context ?: return
        closePopup()
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).setText(R.string.map_cow_remove_title)
        content.findViewById<TextView>(R.id.tvConfirmMessage).text = getString(R.string.map_cow_remove_message, CowLabels.cowIdLabel(cow))
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.map_cow_remove_yes)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val dialog = android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            DialogSizing.apply(this, 0.9f)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            dialog.dismiss()
            myViewModelSupbase?.dbClearCowLocation(cow) { ok ->
                if (isAdded) showResult(if (ok) R.string.map_cow_removed else R.string.map_element_failed, ok)
            }
        }
        dialog.show()
    }

    /**
     * a long press on a gate or on bones: asks "delete?" and a yes deletes the element (the same deletion as the button of its popup). it asks because a finger
     * that rests on an element for a moment before dragging it is also a long press, and must not delete it
     */
    private fun askDeleteElement(annotation: PointAnnotation) {
        val element = elementsByAnnotation[annotation.id] ?: return
        val ctx = context ?: return
        closePopup()
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).text = getString(R.string.map_element_remove_title, getString(elementNameRes(element.type)))
        content.findViewById<TextView>(R.id.tvConfirmMessage).setText(R.string.map_element_remove_message)
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.map_element_delete)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val dialog = android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            DialogSizing.apply(this, 0.9f)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            dialog.dismiss()
            deleteElement(element)
        }
        dialog.show()
    }

    /**
     * the finger was lifted after dragging an element: its new place is saved (the list of the elements is saved as one value, like for an addition or a
     * deletion). the icons are drawn again from the saved list
     */
    private fun moveElementTo(annotation: PointAnnotation) {
        val element = elementsByAnnotation[annotation.id] ?: return
        val point = annotation.point
        myViewModelSupbase?.map?.dbChangeMapElements({ list ->
            list.map { if (it.id == element.id) it.copy(lat = point.latitude(), lng = point.longitude()) else it }
        }) { ok ->
            if (isAdded && !ok) showResult(R.string.map_element_failed, false)
        }
    }

    /**
     * draws all the map elements: the old icons are removed and one icon, centered on its place, is added for each element
     */
    private fun showElements(elements: List<MapElement>) {
        closePopup()
        elementsManager?.deleteAll()
        elementsByAnnotation.clear()
        for (element in elements) {
            val options = PointAnnotationOptions()
                .withPoint(Point.fromLngLat(element.lng, element.lat))
                .withIconImage(elementBitmap(element.type))
                .withIconAnchor(IconAnchor.CENTER)
                //a finger can drag it to another place (see the drag listener)
                .withDraggable(true)
            elementsManager?.create(options)?.let { elementsByAnnotation[it.id] = element }
        }
    }

    /**
     * the window of a long press: the elements that can be added at [point]. choosing one saves it in the database
     */
    private fun showAddElementDialog(point: Point) {
        val ctx = context ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_map_add_element, null, false)
        val dialog = android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            DialogSizing.apply(this, 0.86f)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.llAddGate).setOnClickListener {
            dialog.dismiss()
            addElement(MAP_ELEMENT_GATE, point)
        }
        content.findViewById<View>(R.id.llAddBones).setOnClickListener {
            dialog.dismiss()
            addElement(MAP_ELEMENT_BONES, point)
        }
        content.findViewById<View>(R.id.llAddPen).setOnClickListener {
            dialog.dismiss()
            addElement(MAP_ELEMENT_PEN, point)
        }
        content.findViewById<View>(R.id.llAddPasture).setOnClickListener {
            dialog.dismiss()
            startDrawing(null)
        }
        content.findViewById<View>(R.id.btnAddCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    //adds an element of the type at the point: saved in the database, drawn when the saved list comes back, then a message
    private fun addElement(type: String, point: Point) {
        val element = MapElement(UUID.randomUUID().toString(), type, point.latitude(), point.longitude())
        myViewModelSupbase?.map?.dbChangeMapElements({ it + element }) { ok ->
            if (isAdded) showResult(if (ok) R.string.map_element_added else R.string.map_element_failed, ok)
        }
    }

    //removes the element from the database (and so from the map), then shows a message
    private fun deleteElement(element: MapElement) {
        myViewModelSupbase?.map?.dbChangeMapElements({ list -> list.filter { it.id != element.id } }) { ok ->
            if (isAdded) showResult(if (ok) R.string.map_element_deleted else R.string.map_element_failed, ok)
        }
    }

    /**
     * message at the bottom of the map: slides in and hides itself after a few seconds, or when tapped
     */
    private fun showResult(messageRes: Int, success: Boolean) = showResultText(getString(messageRes), success)

    //the same message with a text that was made by the code (for example with the name of an area)
    private fun showResultText(message: String, success: Boolean) {
        val banner = resultBanner ?: return
        ivResultIcon?.setImageResource(if (success) R.drawable.ic_banner_success else R.drawable.ic_banner_fail)
        tvResultText?.text = message
        resultHandler.removeCallbacks(hideResultRunnable)
        banner.visibility = View.VISIBLE
        banner.alpha = 0f
        banner.translationY = 80 * resources.displayMetrics.density
        banner.animate().alpha(1f).translationY(0f).setDuration(220).start()
        resultHandler.postDelayed(hideResultRunnable, 3200L)
    }

    private fun hideResult() {
        resultHandler.removeCallbacks(hideResultRunnable)
        val banner = resultBanner ?: return
        banner.animate().alpha(0f).translationY(80 * resources.displayMetrics.density).setDuration(200)
            .withEndAction { banner.visibility = View.GONE }.start()
    }

    /**
     * the icons (the cows, the elements) grow when the map is zoomed in and shrink when it is zoomed out. the pins have
     * their own base size, so the cowboy, the pins and the gates look balanced. [force] sets the size even when the
     * zoom did not change (a new style was loaded)
     */
    private fun updateIconScale(force: Boolean = false) {
        val zoom = mapView?.mapboxMap?.cameraState?.zoom ?: return
        val scale = zoomScale(zoom)
        if (!force && Math.abs(scale - zoomScaleNow) < 0.01) return
        zoomScaleNow = scale
        pointAnnotationManager?.iconSize = COW_BASE_SCALE * scale
        //the plates under the pins grow and shrink together with the pins
        labelsManager?.iconSize = LABEL_BASE_SCALE * scale
        elementsManager?.iconSize = ELEMENT_BASE_SCALE * scale
        //the names of the grazing areas grow and shrink with the map too
        pastureLabelManager?.iconSize = LABEL_BASE_SCALE * scale
    }

    // ----- the grazing areas (pastures) -----

    //the managers of the areas: the fill, the outline and the name (under the cows) and the drawing of an area that is being made or edited (on top)
    private var pastureFillManager: PolygonAnnotationManager? = null
    private var pastureLineManager: PolylineAnnotationManager? = null
    private var pastureLabelManager: PointAnnotationManager? = null
    private var draftFillManager: PolygonAnnotationManager? = null
    private var draftLineManager: PolylineAnnotationManager? = null
    private var draftVertexManager: CircleAnnotationManager? = null
    //the area behind every fill (by the id of the annotation), so a tap on an area can show its popup
    private val pasturesByAnnotation = HashMap<String, Pasture>()
    private var pastures: List<Pasture> = emptyList()
    private val pastureBitmaps = HashMap<String, android.graphics.Bitmap>()

    //the drawing: true while an area is drawn or edited; the corners so far (in order); the area that is edited (null for a new one); and the corner
    //behind every circle of the drawing (by the id of the annotation)
    private var drawing = false
    private var draftPasture: Pasture? = null
    private val draft = ArrayList<PastureGeometry.Pt>()
    private val draftCornerIndex = HashMap<String, Int>()
    private var llDrawBar: View? = null

    private fun colorOf(text: String): Int = try {
        android.graphics.Color.parseColor(text)
    } catch (e: IllegalArgumentException) {
        android.graphics.Color.parseColor(Pasture.DEFAULT_COLOR)
    }

    //the buttons of the bar of the drawing
    private fun initDrawBar(view: View) {
        llDrawBar = view.findViewById(R.id.llDrawBar)
        view.findViewById<View>(R.id.btnDrawDone).setOnClickListener { finishDrawing() }
        view.findViewById<View>(R.id.btnDrawUndo).setOnClickListener { undoDraftCorner() }
        view.findViewById<View>(R.id.btnDrawCancel).setOnClickListener { stopDrawing() }
    }

    /** draws all the areas (the fill, the outline and the name on its middle); the area that is being edited is not drawn here, the drawing shows it */
    private fun showPastures(list: List<Pasture>) {
        pastures = list
        drawPastures()
    }

    private fun drawPastures() {
        pastureFillManager?.deleteAll()
        pastureLineManager?.deleteAll()
        pastureLabelManager?.deleteAll()
        pasturesByAnnotation.clear()
        for (pasture in pastures) {
            if (drawing && pasture.id == draftPasture?.id) continue
            val corners = pasture.corners()
            if (corners.size < 3) continue
            val color = colorOf(pasture.color)
            val ring = corners.map { Point.fromLngLat(it.lng, it.lat) }
            val closed = ring + ring.first()
            pastureFillManager?.create(PolygonAnnotationOptions().withPoints(listOf(closed)).withFillColor(color).withFillOpacity(0.28))
                ?.let { pasturesByAnnotation[it.id] = pasture }
            pastureLineManager?.create(PolylineAnnotationOptions().withPoints(closed).withLineColor(color).withLineWidth(3.0))
            val center = PastureGeometry.centerOf(corners)
            pastureLabelManager?.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(center.lng, center.lat))
                    .withIconImage(pastureLabelBitmap(pasture.name, color))
                    .withIconAnchor(IconAnchor.CENTER)
            )
        }
    }

    //the name of an area as a small plate (a picture, so it also shows without a network): parchment with a border in the color of the area
    private fun pastureLabelBitmap(name: String, color: Int): android.graphics.Bitmap {
        val key = "$color|$name"
        pastureBitmaps[key]?.let { return it }
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val font = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.heebo_bold) ?: android.graphics.Typeface.DEFAULT_BOLD
        val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = 13 * density
            this.color = ContextCompat.getColor(ctx, R.color.ww_ink)
        }
        val padX = 8 * density
        val padY = 3 * density
        val stroke = 2 * density
        val metrics = textPaint.fontMetrics
        val width = Math.ceil((padX * 2 + textPaint.measureText(name)).toDouble()).toInt()
        val height = Math.ceil((padY * 2 + metrics.descent - metrics.ascent).toDouble()).toInt()
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val plate = android.graphics.RectF(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2)
        val radius = 6 * density
        canvas.drawRoundRect(plate, radius, radius, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            this.color = ContextCompat.getColor(ctx, R.color.ww_parchment)
        })
        canvas.drawRoundRect(plate, radius, radius, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
            this.color = color
        })
        canvas.drawText(name, padX, padY - metrics.ascent, textPaint)
        pastureBitmaps[key] = bitmap
        return bitmap
    }

    //the size of an area as text: dunams in Hebrew, hectares in English (the divisor and the unit are in the strings)
    private fun pastureAreaText(pasture: Pasture): String {
        val divisor = getString(R.string.map_pasture_area_divisor).toDouble()
        val value = String.format(java.util.Locale.US, "%.1f", PastureGeometry.areaSquareMeters(pasture.corners()) / divisor)
        return getString(R.string.map_pasture_area, value)
    }

    //the popup of a tapped area: its name, its size, and the buttons edit and delete
    private fun showPasturePopup(annotation: PolygonAnnotation) {
        val pasture = pasturesByAnnotation[annotation.id] ?: return
        val mapView = mapView ?: return
        closePopup()
        val popup = LayoutInflater.from(requireContext()).inflate(R.layout.popup_pasture, mapView, false)
        popup.findViewById<TextView>(R.id.tvPastureName).text = pasture.name
        popup.findViewById<TextView>(R.id.tvPastureArea).text = pastureAreaText(pasture)
        popup.findViewById<View>(R.id.btnPastureEdit).setOnClickListener {
            closePopup()
            startDrawing(pasture)
        }
        popup.findViewById<View>(R.id.btnPastureDelete).setOnClickListener {
            closePopup()
            askDeletePasture(pasture)
        }
        val center = PastureGeometry.centerOf(pasture.corners())
        attachPopup(popup, Point.fromLngLat(center.lng, center.lat), 0, 1.0)
    }

    //asks before deleting an area; a yes deletes it (from the phone at once and from the server when there is a network)
    private fun askDeletePasture(pasture: Pasture) {
        val ctx = context ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).text = getString(R.string.map_pasture_delete_title, pasture.name)
        content.findViewById<TextView>(R.id.tvConfirmMessage).setText(R.string.map_pasture_delete_message)
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.map_element_delete)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val dialog = android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            DialogSizing.apply(this, 0.9f)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            dialog.dismiss()
            myViewModelSupbase?.map?.dbDeletePasture(pasture.id) { ok ->
                if (isAdded) showResult(if (ok) R.string.map_pasture_deleted else R.string.map_element_failed, ok)
            }
        }
        dialog.show()
    }

    /**
     * starts drawing a grazing area: a new one ([existing] null) or the editing of [existing]. a tap on the map adds a corner (a new area: after the last one;
     * an area that is edited: between the two corners that the tap is closest to), a corner is dragged with a finger and deleted with a long press, and the bar at
     * the bottom has the buttons done, undo and cancel
     */
    private fun startDrawing(existing: Pasture?) {
        closePopup()
        drawing = true
        draftPasture = existing
        draft.clear()
        existing?.let { draft.addAll(it.corners()) }
        llDrawBar?.visibility = View.VISIBLE
        //the area that is edited is shown by the drawing, not by the list
        drawPastures()
        redrawDraft(withCorners = true)
    }

    private fun stopDrawing() {
        drawing = false
        draftPasture = null
        draft.clear()
        draftCornerIndex.clear()
        draftFillManager?.deleteAll()
        draftLineManager?.deleteAll()
        draftVertexManager?.deleteAll()
        llDrawBar?.visibility = View.GONE
        drawPastures()
    }

    //draws the preview of the area from the corners; [withCorners] draws the circles of the corners again (not while a corner is dragged: it would stop the drag)
    private fun redrawDraft(withCorners: Boolean) {
        draftFillManager?.deleteAll()
        draftLineManager?.deleteAll()
        val color = colorOf(draftPasture?.color ?: Pasture.DEFAULT_COLOR)
        val ring = draft.map { Point.fromLngLat(it.lng, it.lat) }
        if (ring.size >= 3) {
            draftFillManager?.create(PolygonAnnotationOptions().withPoints(listOf(ring + ring.first())).withFillColor(color).withFillOpacity(0.3))
        }
        if (ring.size >= 2) {
            draftLineManager?.create(
                PolylineAnnotationOptions().withPoints(if (ring.size >= 3) ring + ring.first() else ring).withLineColor(color).withLineWidth(4.0)
            )
        }
        if (withCorners) {
            draftVertexManager?.deleteAll()
            draftCornerIndex.clear()
            val parchment = ContextCompat.getColor(requireContext(), R.color.ww_parchment)
            val iron = ContextCompat.getColor(requireContext(), R.color.ww_iron)
            ring.forEachIndexed { index, point ->
                draftVertexManager?.create(
                    CircleAnnotationOptions().withPoint(point).withCircleRadius(11.0).withCircleColor(parchment)
                        .withCircleStrokeColor(iron).withCircleStrokeWidth(3.0).withDraggable(true)
                )?.let { draftCornerIndex[it.id] = index }
            }
        }
    }

    //a tap on the map while drawing: a corner is added
    private fun addDraftCorner(point: Point) {
        val corner = PastureGeometry.Pt(point.latitude(), point.longitude())
        //a new area grows corner after corner; an area that is edited gets the corner between the two closest ones
        if (draftPasture == null || draft.size < 3) draft.add(corner) else draft.add(PastureGeometry.nearestEdgeIndex(draft, corner) + 1, corner)
        redrawDraft(withCorners = true)
    }

    //a corner is being dragged (or the finger was lifted): its place is changed in the list and the preview follows
    private fun moveDraftCorner(circle: CircleAnnotation) {
        val index = draftCornerIndex[circle.id] ?: return
        if (index !in draft.indices) return
        draft[index] = PastureGeometry.Pt(circle.point.latitude(), circle.point.longitude())
        redrawDraft(withCorners = false)
    }

    //a long press on a corner deletes it (an area keeps at least 3 corners)
    private fun removeDraftCorner(circle: CircleAnnotation) {
        val index = draftCornerIndex[circle.id] ?: return
        if (draft.size <= 3) {
            showResult(R.string.map_draw_need_three, false)
            return
        }
        draft.removeAt(index)
        redrawDraft(withCorners = true)
    }

    //the button undo: the last corner is taken away (an area that is edited keeps its 3 corners)
    private fun undoDraftCorner() {
        if (draft.isEmpty()) return
        if (draftPasture != null && draft.size <= 3) {
            showResult(R.string.map_draw_need_three, false)
            return
        }
        draft.removeAt(draft.size - 1)
        redrawDraft(withCorners = true)
    }

    //the button done: the area is checked (3 corners, no crossing lines, no overlap with another area) and then its name and color are asked
    private fun finishDrawing() {
        if (draft.size < 3) {
            showResult(R.string.map_draw_need_three, false)
            return
        }
        if (PastureGeometry.crossesItself(draft)) {
            showResult(R.string.map_draw_crosses, false)
            return
        }
        val clash = pastures.firstOrNull { it.id != draftPasture?.id && PastureGeometry.overlap(draft, it.corners()) }
        if (clash != null) {
            showResultText(getString(R.string.map_draw_overlap, clash.name), false)
            return
        }
        showPastureNameDialog()
    }

    //the window of the name and the color of the area that was drawn; save puts the area in the list (and sends it), cancel goes back to the drawing
    private fun showPastureNameDialog() {
        val ctx = context ?: return
        val existing = draftPasture
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_pasture_name, null, false)
        val etName = content.findViewById<android.widget.EditText>(R.id.etPastureName)
        etName.setText(existing?.name.orEmpty())
        etName.setSelection(etName.text.length)
        var chosen = existing?.color ?: Pasture.COLORS.first()

        //the swatches: a round dot of each color, the chosen one with a dark ring
        val swatches = content.findViewById<LinearLayout>(R.id.llPastureColors)
        val dots = ArrayList<Pair<String, View>>()
        val size = (34 * resources.displayMetrics.density).toInt()
        val gap = (3 * resources.displayMetrics.density).toInt()
        fun showChosen() {
            dots.forEach { (color, dot) ->
                dot.background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(colorOf(color))
                    setStroke(
                        (if (color == chosen) 4 else 2) * resources.displayMetrics.density.toInt(),
                        ContextCompat.getColor(ctx, if (color == chosen) R.color.ww_iron else R.color.ww_parchment_3)
                    )
                }
            }
        }
        for (color in Pasture.COLORS) {
            val dot = View(ctx)
            dot.layoutParams = LinearLayout.LayoutParams(size, size).apply { setMargins(gap, 0, gap, 0) }
            dot.setOnClickListener {
                chosen = color
                showChosen()
            }
            dots.add(color to dot)
            swatches.addView(dot)
        }
        showChosen()

        val dialog = android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            DialogSizing.apply(this, 0.9f)
            window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnPastureNameCancel).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnPastureSave).setOnClickListener {
            val name = etName.text.toString().trim()
            if (name.isEmpty()) {
                etName.error = getString(R.string.map_pasture_name_missing)
                return@setOnClickListener
            }
            dialog.dismiss()
            val pasture = Pasture(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = name,
                color = chosen,
                points = Pasture.pointsOf(draft),
                notes = existing?.notes
            )
            myViewModelSupbase?.map?.dbSavePasture(pasture) { ok ->
                if (!isAdded) return@dbSavePasture
                stopDrawing()
                showResult(if (ok) R.string.map_pasture_saved else R.string.map_element_failed, ok)
            }
        }
        dialog.show()
    }

    private companion object {
        //icon scales: the size of an icon at the default zoom, relative to its picture
        const val RIDER_BASE_SCALE = 0.72
        const val ELEMENT_BASE_SCALE = 0.72
        const val COW_BASE_SCALE = 1.0
        //the plate under a pin is drawn at its real size at the default zoom
        const val LABEL_BASE_SCALE = 1.0

        //the zoom range of the icon scale: smallest, the default zoom of the map (scale 1) and biggest
        const val ZOOM_MIN = 10.0
        const val ZOOM_DEFAULT = 15.0
        const val ZOOM_MAX = 19.0

        /**
         * the scale of the icons for a zoom: 1.0 at the default zoom, smaller when zoomed out (down to 0.35) and bigger
         * when zoomed in (up to about 1.5). linear between the stops, like the interpolation of the cowboy layer
         */
        fun zoomScale(zoom: Double): Double {
            val z = zoom.coerceIn(ZOOM_MIN, ZOOM_MAX)
            return if (z <= ZOOM_DEFAULT) 0.35 + (z - ZOOM_MIN) / (ZOOM_DEFAULT - ZOOM_MIN) * 0.65
            else 1.0 + (z - ZOOM_DEFAULT) / (ZOOM_MAX - ZOOM_DEFAULT) * 0.5
        }

        //names of the image, source and layer of my location in the map style
        const val RIDER_IMAGE = "rider-image"
        const val RIDER_SOURCE = "rider-source"
        const val RIDER_LAYER = "rider-layer"
        //names of the source and the layer of the heat map in the map style
        const val HEAT_SOURCE = "heat-source"
        const val HEAT_LAYER = "heat-layer"
    }
}
