package com.israel.cowboyfriend.classes

/**
 * What is known about an animal that was bought and did not come to the herd by being born in it: from whom, when and for how much.
 * the fields of the screen "add an existing or a bought cow" in the list of fields for Ofer: "from whom it was bought and the day of
 * the purchase", "the price of the purchase". an animal that was not bought has no PurchaseInfo ([Cow.purchase] is null), and every
 * field is optional, because a bought animal is often entered with only some of them
 */
data class PurchaseInfo(
    //from whom it was bought (a person or a farm)
    var seller: String? = null,
    //the day of the purchase, milliseconds
    var purchaseDate: Long? = null,
    //the price of the purchase
    var price: Double? = null
)
