package com.israel.cowboyfriend.species

import com.israel.cowboyfriend.classes.Pregnancy

/**
 * The numbers that depend on the kind of animal of the app. this is the file of the cattle app; the sheep app has its own file with the same names
 * (app/src/sheep). the code of the app (app/src/main) reads them from here, so the rules are written once
 */
object Species {

    //from this age (in years) a female is an adult: a heifer or a first-cow becomes a cow
    const val ADULT_AGE_YEARS = 3

    //the days of a pregnancy: the expected day of the calving is worked out from the mating day
    const val GESTATION_DAYS = Pregnancy.CATTLE_GESTATION_DAYS

    //a new calving that is closer than this (in days) to another calving of the same mother gets a warning; the settings can change it
    const val CALVING_GAP_DAYS = 300

    //the highest birth weight (in kg) of the windows of the cards
    const val MAX_BIRTH_KG = 100.0

    //the highest age (in years) that can be chosen for an animal whose birth day is not known
    const val MAX_AGE_YEARS = 25

    //the highest weight (in kg) that can be entered; the same number as the integer weight_max_kg of the resources
    const val MAX_WEIGHT_KG = 5000.0
}
