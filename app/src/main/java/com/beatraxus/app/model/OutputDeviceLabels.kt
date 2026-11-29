package com.beatraxus.app.model

/**
 * Builds the name shown for the current output.
 *
 * Android only reports the route itself (the USB DAC, the Bluetooth headset, the wired jack). It cannot see
 * the IEM or headphones plugged into a DAC, so the user pairs them once and this joins the two:
 * "FiiO KA3 → Moondrop Aria".
 */
object OutputDeviceLabels {
    const val ARROW = "→"

    fun compose(routeName: String, transducer: String?): String {
        val route = routeName.trim()
        val paired = transducer?.trim().orEmpty()
        return when {
            paired.isEmpty() -> route
            route.isEmpty() -> paired
            route.equals(paired, ignoreCase = true) -> route
            else -> "$route $ARROW $paired"
        }
    }
}
