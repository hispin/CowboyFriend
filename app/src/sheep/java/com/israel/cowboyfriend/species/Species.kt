package com.israel.cowboyfriend.species

import com.israel.cowboyfriend.classes.Pregnancy

/**
 * The numbers that depend on the kind of animal of the app. this is the file of the sheep app (the document "טבלת מעברים כבשים"); the cattle app has
 * its own file with the same names (app/src/cattle). the code of the app (app/src/main) reads them from here, so the rules are written once
 */
object Species {

    //from this age (in years) a female is an adult: a young ewe or a first-lamber becomes a ewe (a proposal, open question 1 of the document)
    const val ADULT_AGE_YEARS = 2

    //the days of a pregnancy: the expected day of the lambing is worked out from the mating day
    const val GESTATION_DAYS = Pregnancy.SHEEP_GESTATION_DAYS

    //the highest age (in years) that can be chosen for an animal whose birth day is not known
    const val MAX_AGE_YEARS = 15

    //the highest weight (in kg) that can be entered; the same number as the integer weight_max_kg of the resources
    const val MAX_WEIGHT_KG = 250.0

    //a new lambing that is closer than this (in days) to another lambing of the same ewe gets a warning; the settings can change it
    const val CALVING_GAP_DAYS = 130

    //the highest birth weight (in kg) of the windows of the cards
    const val MAX_BIRTH_KG = 15.0
}
