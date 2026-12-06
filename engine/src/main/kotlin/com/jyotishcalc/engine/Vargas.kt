package com.jyotishcalc.engine

/**
 * The 16 Shodasavarga divisional charts per Brihat Parashara Hora Shastra (BPHS),
 * matching the default "Parashara" mapping used by Jagannatha Hora.
 */
enum class Varga(val n: Int, val code: String, val title: String) {
    D1(1, "D1", "Rasi"),
    D2(2, "D2", "Hora · wealth"),
    D3(3, "D3", "Drekkana · siblings"),
    D4(4, "D4", "Chaturthamsa · property"),
    D7(7, "D7", "Saptamsa · children"),
    D9(9, "D9", "Navamsa · spouse, dharma"),
    D10(10, "D10", "Dasamsa · career"),
    D12(12, "D12", "Dwadasamsa · parents"),
    D16(16, "D16", "Shodasamsa · vehicles, comforts"),
    D20(20, "D20", "Vimsamsa · spirituality"),
    D24(24, "D24", "Chaturvimsamsa · education"),
    D27(27, "D27", "Bhamsa · strength"),
    D30(30, "D30", "Trimsamsa · misfortunes"),
    D40(40, "D40", "Khavedamsa · maternal legacy"),
    D45(45, "D45", "Akshavedamsa · paternal legacy"),
    D60(60, "D60", "Shashtiamsa · past karma");

    /** Sign occupied in this varga by a body at sidereal longitude [lon]. */
    fun signOf(lon: Double): Sign {
        val l = norm360(lon)
        val sign = Sign.ofLongitude(l)
        val deg = l - sign.ordinal * 30.0                 // 0 ≤ deg < 30
        val part = (deg * n / 30.0).toInt().coerceIn(0, n - 1)
        val s = sign.ordinal
        return when (this) {
            D1 -> sign
            D2 -> if (sign.isOdd == (part == 0)) Sign.LEO else Sign.CANCER
            D3 -> Sign.of(s + part * 4)                    // 1st, 5th, 9th
            D4 -> Sign.of(s + part * 3)                    // 1st, 4th, 7th, 10th
            D7 -> Sign.of(s + part + if (sign.isOdd) 0 else 6)
            D9 -> Sign.of(s * 9 + part)                    // Ar/Cp/Li/Cn starts for fire/earth/air/water
            D10 -> Sign.of(s + part + if (sign.isOdd) 0 else 8)
            D12 -> Sign.of(s + part)
            D16 -> Sign.of(part + when { sign.isMovable -> 0; sign.isFixed -> 4; else -> 8 })
            D20 -> Sign.of(part + when { sign.isMovable -> 0; sign.isFixed -> 8; else -> 4 })
            D24 -> Sign.of(part + if (sign.isOdd) 4 else 3)
            D27 -> Sign.of(s * 27 + part)                  // Ar/Cn/Li/Cp starts for fire/earth/air/water
            D30 -> trimsamsa(sign, deg)
            D40 -> Sign.of(part + if (sign.isOdd) 0 else 6)
            D45 -> Sign.of(part + when { sign.isMovable -> 0; sign.isFixed -> 4; else -> 8 })
            D60 -> Sign.of(s + part)
        }
    }

    private fun trimsamsa(sign: Sign, deg: Double): Sign =
        if (sign.isOdd) when {
            deg < 5 -> Sign.ARIES        // Mars
            deg < 10 -> Sign.AQUARIUS    // Saturn
            deg < 18 -> Sign.SAGITTARIUS // Jupiter
            deg < 25 -> Sign.GEMINI      // Mercury
            else -> Sign.LIBRA           // Venus
        } else when {
            deg < 5 -> Sign.TAURUS       // Venus
            deg < 12 -> Sign.VIRGO       // Mercury
            deg < 20 -> Sign.PISCES      // Jupiter
            deg < 25 -> Sign.CAPRICORN   // Saturn
            else -> Sign.SCORPIO         // Mars
        }
}
