package com.israel.cowboyfriend.viewmodel

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowStages
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.TYPE_COW

/**
 * moves the animals of the list to the stages that the data says (the document "טבלת המעברים"; it was inside the view model). the rules are in
 * [CowStages.derive]; this class goes over the list and saves every move as a change of the type of the animal, through [update]
 * (the view model's save of a change: on the phone at once, and sent like every change)
 */
class CowStageMover(private val update: (cow: Cow, type: Int) -> Unit) {

    //true after the events of the animals were read from the server in this run: only then is "not pregnant" known, and a first-cow may go back to a heifer
    @Volatile var eventsKnown = false

    //the moving of the animals to their stages is not entered again while it runs (every move is a change of an animal that publishes the list)
    private var moving = false

    /**
     * moves every animal of [list] to the stage that [CowStages.derive] says (a weaned calf to a heifer or a breeding calf, a heifer that is pregnant or
     * nursing to a first-cow, a first-cow that is neither back to a heifer, a heifer or a first-cow of 3 years to a cow). a move is a change of the type of
     * the animal: saved on the phone and sent like every change. gives back true when an animal moved
     */
    fun apply(list: List<Cow>?): Boolean {
        if (list == null || moving) return false
        moving = true
        try {
            val nursing = Mom.nursingMotherIds(list)
            val now = System.currentTimeMillis()
            var moved = false
            for (cow in ArrayList(list)) {
                if (cow.id == null) continue
                val target = CowStages.derive(cow, cow.id in nursing, eventsKnown, now) ?: continue
                val stored = CowLabels.storedType(target) ?: continue
                update(cow.convertTo(stored), TYPE_COW)
                moved = true
            }
            return moved
        } finally {
            moving = false
        }
    }
}
