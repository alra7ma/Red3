package com.example.vip

object ReferenceRepository {

    val specialUnits: List<ReferenceUnit> = listOf(
        ReferenceUnit("010", ReferenceUnitCategory.SPECIAL, "بادئة 010 القياسية"),
        ReferenceUnit("0100", ReferenceUnitCategory.SPECIAL, "بادئة 0100 المميزة"),
        ReferenceUnit("01000", ReferenceUnitCategory.SPECIAL, "بادئة 01000 المميزة"),
    )

    val singleUnits: List<ReferenceUnit> = (0..9).map { d ->
        ReferenceUnit(
            code = d.toString(),
            category = ReferenceUnitCategory.SINGLE,
            description = "خانة مفردة $d",
        )
    }

    // 27 DOUBLE units:
    // - 10 identical pairs: 00, 11, ..., 99
    // - 9 round tens: 10, 20, ..., 90
    // - 8 two-digit teens: 12, 13, 14, 15, 16, 17, 18, 19
    val doubleUnits: List<ReferenceUnit> = buildList {
        for (d in 0..9) {
            add(
                ReferenceUnit(
                    code = "$d$d",
                    category = ReferenceUnitCategory.DOUBLE,
                    description = "زوج مكرر $d$d",
                )
            )
        }
        for (d in 1..9) {
            add(
                ReferenceUnit(
                    code = "${d}0",
                    category = ReferenceUnitCategory.DOUBLE,
                    description = "عشرات كاملة ${d}0",
                )
            )
        }
        for (d in 12..19) {
            add(
                ReferenceUnit(
                    code = d.toString(),
                    category = ReferenceUnitCategory.DOUBLE,
                    description = "وحدة ثنائية $d",
                )
            )
        }
    }

    // 19 TRIPLE units: 000, 111..999 (10) + 100..900 (9)
    val tripleUnits: List<ReferenceUnit> = buildList {
        for (d in 0..9) {
            add(
                ReferenceUnit(
                    code = "$d$d$d",
                    category = ReferenceUnitCategory.TRIPLE,
                    description = "ثلاثية مكررة $d$d$d",
                )
            )
        }
        for (d in 1..9) {
            add(
                ReferenceUnit(
                    code = "${d}00",
                    category = ReferenceUnitCategory.TRIPLE,
                    description = "مئات كاملة ${d}00",
                )
            )
        }
    }

    // 19 QUAD units: 0000, 1111..9999 (10) + 1000..9000 (9)
    val quadUnits: List<ReferenceUnit> = buildList {
        for (d in 0..9) {
            add(
                ReferenceUnit(
                    code = "$d$d$d$d",
                    category = ReferenceUnitCategory.QUAD,
                    description = "رباعية مكررة $d$d$d$d",
                )
            )
        }
        for (d in 1..9) {
            add(
                ReferenceUnit(
                    code = "${d}000",
                    category = ReferenceUnitCategory.QUAD,
                    description = "آلاف كاملة ${d}000",
                )
            )
        }
    }

    // 10 QUINT units: 00000..99999
    val quintUnits: List<ReferenceUnit> = (0..9).map { d ->
        val code = d.toString().repeat(5)
        ReferenceUnit(
            code = code,
            category = ReferenceUnitCategory.QUINT,
            description = "خماسية مكررة $code",
        )
    }

    // 10 SEXTUPLE units: 000000..999999
    val sextupleUnits: List<ReferenceUnit> = (0..9).map { d ->
        val code = d.toString().repeat(6)
        ReferenceUnit(
            code = code,
            category = ReferenceUnitCategory.SEXTUPLE,
            description = "سداسية مكررة $code",
        )
    }

    val allUnits: List<ReferenceUnit> = buildList {
        addAll(specialUnits)
        addAll(singleUnits)
        addAll(doubleUnits)
        addAll(tripleUnits)
        addAll(quadUnits)
        addAll(quintUnits)
        addAll(sextupleUnits)
    }

    val unitByCode: Map<String, ReferenceUnit> = allUnits.associateBy { it.code }

    // Sorted longest-first for deterministic fast prefix scanning during DFS
    val unitsByFirstChar: Map<Char, List<ReferenceUnit>> = allUnits
        .groupBy { it.code.first() }
        .mapValues { (_, list) -> list.sortedByDescending { it.code.length } }

    // O(1) ASCII digit ('0'..'9') array table to eliminate HashMap boxing inside partition DFS
    internal val unitsByDigitArray: Array<Array<ReferenceUnit>> = Array(10) { digit ->
        val ch = ('0'.code + digit).toChar()
        unitsByFirstChar[ch].orEmpty().toTypedArray()
    }
}
