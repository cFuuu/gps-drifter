package io.github.cfuuu.gpsdrifter.data.settings

import io.github.cfuuu.gpsdrifter.data.net.RoutingProfile

/** How multi-point routes are drawn between the user's points. */
enum class RoutePlanning(val profile: RoutingProfile?) {
    FOOT(RoutingProfile.FOOT),
    BIKE(RoutingProfile.BIKE),
    CAR(RoutingProfile.CAR),

    /** Straight lines between the points, no road lookup. */
    STRAIGHT(null),
}
