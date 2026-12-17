// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

internal data class Printer(val brand: String, val model: String, val width: Int, val depth: Int) {
    val name get() = "$brand $model"
    val size get() = "$width × $depth mm"
    fun exceeded(bounds: Extent) = bounds.span(0) > width + .001f || bounds.span(1) > depth + .001f
}

// Nominal XY dimensions from the LayerTrace device catalog. No printer connection.
internal val printers = listOf(
    Printer("Bambu Lab", "A1 mini", 180, 180),
    Printer("Bambu Lab", "A1", 256, 256),
    Printer("Bambu Lab", "P1S", 256, 256),
    Printer("Bambu Lab", "P1P", 256, 256),
    Printer("Bambu Lab", "P2S", 256, 256),
    Printer("Bambu Lab", "X1 Carbon", 256, 256),
    Printer("Bambu Lab", "X1E", 256, 256),
    Printer("Bambu Lab", "X2D", 256, 256),
    Printer("Bambu Lab", "H2D", 325, 320),
    Printer("Bambu Lab", "H2S", 340, 320),
    Printer("Creality", "K1 Max", 300, 300),
    Printer("Creality", "K1 SE", 220, 220),
    Printer("Creality", "K1C", 220, 220),
    Printer("Creality", "K1", 220, 220),
    Printer("Creality", "K2 Plus", 350, 350),
    Printer("Creality", "K2 Pro", 300, 300),
    Printer("Creality", "K2", 260, 260),
    Printer("Creality", "Ender-3 V3 SE", 220, 220),
    Printer("Creality", "Ender-3 V3 KE", 220, 220),
    Printer("Creality", "Ender-3 V3 Plus", 300, 300),
    Printer("Creality", "Ender-3 V3", 220, 220),
    Printer("Creality", "Ender-3 V4 Combo", 220, 220),
    Printer("Creality", "Ender-3 V2", 220, 220),
    Printer("Creality", "Ender-3", 220, 220),
    Printer("Creality", "Ender-5 Max", 400, 400),
    Printer("Prusa", "MK4S", 250, 210),
    Printer("Prusa", "MK4", 250, 210),
    Printer("Prusa", "MK3S+", 250, 210),
    Printer("Prusa", "MK3S", 250, 210),
    Printer("Prusa", "MINI", 180, 180),
    Printer("Prusa", "XL", 360, 360),
    Printer("Prusa", "CORE One L+", 300, 300),
    Printer("Prusa", "CORE One L", 300, 300),
    Printer("Prusa", "CORE One+", 250, 220),
    Printer("Prusa", "CORE One", 250, 220),
    Printer("Anycubic", "Kobra 3 Max V2", 420, 420),
    Printer("Anycubic", "Kobra 3 Max", 420, 420),
    Printer("Anycubic", "Kobra 3 V2", 250, 250),
    Printer("Anycubic", "Kobra 3", 250, 250),
    Printer("Anycubic", "Kobra S1 Max", 350, 350),
    Printer("Anycubic", "Kobra S1", 250, 250),
    Printer("ELEGOO", "Neptune 4 Max", 420, 420),
    Printer("ELEGOO", "Neptune 4 Plus", 320, 320),
    Printer("ELEGOO", "Neptune 4 Pro", 225, 225),
    Printer("ELEGOO", "Neptune 4", 225, 225),
    Printer("ELEGOO", "Centauri Carbon", 256, 256),
    Printer("QIDI", "Q1 Pro", 245, 245),
    Printer("QIDI", "Plus4", 305, 305),
    Printer("QIDI", "X-Max 3", 325, 325),
    Printer("QIDI", "X-Plus 3", 280, 280),
    Printer("Flashforge", "Adventurer 5M Pro", 220, 220),
    Printer("Flashforge", "Adventurer 5M", 220, 220),
    Printer("Sovol", "SV06 Plus", 300, 300),
    Printer("Sovol", "SV06", 220, 220),
    Printer("Snapmaker", "J1s", 300, 200),
    Printer("Snapmaker", "A350T", 320, 350)
)

private fun normalized(value: String) = value.lowercase().replace("拓竹","bambu lab")
    .replace("创想三维","creality").replace("original prusa","prusa").replace("x1c","x1 carbon")
    .filter { it.isLetterOrDigit() || it == '+' }

// Use exact model names so that S1 Max never silently resolves to S1.
internal fun identifyPrinter(value: String?): Printer? {
    if (value.isNullOrBlank()) return null
    val key = normalized(value)
    return printers.singleOrNull { normalized(it.name) == key || normalized(it.model) == key }
}
