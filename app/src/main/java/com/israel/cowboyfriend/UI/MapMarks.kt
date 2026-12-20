package com.israel.cowboyfriend.UI

import android.content.Context
import android.view.View
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.mapbox.geojson.Point
import com.mapbox.maps.MapView

/**
 * More marks on the map, that an app may have of its own (for example the places of the lambings). the app names its class in the text map_marks; the text is
 * empty in main, so an app that does not name one (the cattle app) has the map as it is
 */
interface MapMarks {

    /** opens [view] above a mark that was tapped: the place of the mark, how many pixels of its icon are above the place, and the size of the icon */
    fun interface Popup {
        fun open(view: View, point: Point, anchorHeight: Int, iconFactor: Double)
    }

    /** the map was made: called once, before [show] */
    fun attach(map: MapView, popup: Popup)

    /** the list of the animals changed: the marks are drawn again */
    fun show(animals: List<Cow>)

    /** the map was zoomed: the size of the icons, 1 at the usual zoom */
    fun scale(scale: Double)

    companion object {
        /** the marks of this app, or null when it has none */
        fun of(context: Context): MapMarks? {
            val name = context.getString(R.string.map_marks)
            return if (name.isEmpty()) null else Class.forName(name).getDeclaredConstructor().newInstance() as MapMarks
        }
    }
}
