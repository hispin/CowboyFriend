package com.israel.cowboyfriend.UI.ewe

import android.view.LayoutInflater
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.toBitmap
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.MapMarks
import com.israel.cowboyfriend.UI.events.WeighingRows
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.mapbox.geojson.Point
import com.mapbox.maps.MapView
import com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationClickListener
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager

/** The places of the lambings of the last [DAYS] days on the map, each with the mark of a lamb. a tap on one says which ewe lambed there, when and how many */
class LambingMarks : MapMarks {

    /** a lambing that is on the map, and its ewe */
    class Mark(val ewe: Mom, val calving: Calving)

    private var map: MapView? = null
    private var manager: PointAnnotationManager? = null
    private val byAnnotation = HashMap<String, Mark>()
    private val icon by lazy { AppCompatResources.getDrawable(map!!.context, R.drawable.ic_map_lambing)!!.toBitmap() }

    override fun attach(map: MapView, popup: MapMarks.Popup) {
        this.map = map
        manager = map.annotations.createPointAnnotationManager().also { created ->
            created.addClickListener(OnPointAnnotationClickListener { tapped ->
                byAnnotation[tapped.id]?.let { popup.open(viewOf(map, it), tapped.point, icon.height, BASE_SCALE) }
                true
            })
        }
    }

    override fun show(animals: List<Cow>) {
        val manager = manager ?: return
        manager.deleteAll()
        byAnnotation.clear()
        for (mark in recent(animals, System.currentTimeMillis())) {
            val options = PointAnnotationOptions()
                .withPoint(Point.fromLngLat(mark.calving.longitude ?: continue, mark.calving.latitude ?: continue))
                .withIconImage(icon)
                //beside its place: the pin of the ewe stands above the same place and her number hangs below it, so nothing is hidden
                .withIconAnchor(IconAnchor.BOTTOM_LEFT)
                .withIconOffset(listOf(SIDE_OFFSET, 0.0))
            byAnnotation[manager.create(options).id] = mark
        }
    }

    override fun scale(scale: Double) {
        manager?.iconSize = BASE_SCALE * scale
    }

    private fun viewOf(map: MapView, mark: Mark) = LayoutInflater.from(map.context).inflate(R.layout.popup_map_lambing, map, false).apply {
        findViewById<TextView>(R.id.tvMapLambingTitle).text = context.getString(R.string.lambing_card_title, WeighingRows.day(mark.calving.calvedAt))
        findViewById<TextView>(R.id.tvMapLambingEwe).text = EweName.title(context, mark.ewe)
        val born = maxOf(mark.calving.litterSize, mark.calving.calfIds.size, 1)
        findViewById<TextView>(R.id.tvMapLambingBorn).text = listOfNotNull(
            resources.getQuantityString(R.plurals.map_lambing_born, born, born),
            context.getString(R.string.ewe_born_dead).takeIf { mark.calving.outcome == CalvingOutcome.DEAD }
        ).joinToString(" · ")
    }

    companion object {
        //older lambings would fill the map season after season
        const val DAYS = 60
        private const val DAY_MILLIS = 86_400_000L
        private const val BASE_SCALE = 0.8

        //half the width of the pin of a ewe
        private const val SIDE_OFFSET = 27.0

        /** the lambings of [animals] that have a place and are of the last [DAYS] days at [now]; an abortion is not a lambing */
        fun recent(animals: List<Cow>, now: Long): List<Mark> = animals.filterIsInstance<Mom>().flatMap { ewe ->
            ewe.calvings.filter {
                it.outcome != CalvingOutcome.ABORTED && it.latitude != null && it.longitude != null && now - it.calvedAt <= DAYS * DAY_MILLIS
            }.map { Mark(ewe, it) }
        }
    }
}
