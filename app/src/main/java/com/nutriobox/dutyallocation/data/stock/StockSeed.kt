package com.nutriobox.dutyallocation.data.stock

/** Seed data for the Stock Issue module (mirrors app/src/stock-seed.ts). Keyed off today so
 *  the FIFO / near-expiry demo stays realistic whenever the app runs. */
object StockSeed {

    fun pmrs(today: String): List<StockPmr> {
        val ddmmyyyy = today.split("-").reversed().joinToString("-")
        val dal = listOf(
            StockPmrItem("RM0012", "Black Urad Dal", "KG", 8.0),
            StockPmrItem("RM0031", "Rajma", "KG", 1.5),
            StockPmrItem("RM0104", "Butter (Amul)", "KG", 2.0),
            StockPmrItem("RM0220", "Fresh Cream", "KG", 1.2),
            StockPmrItem("RM0450", "Dal Makhni Masala", "KG", 0.6),
        )
        val paneer = listOf(
            StockPmrItem("RM0600", "Paneer Cubes", "KG", 10.0),
            StockPmrItem("RM0104", "Butter (Amul)", "KG", 1.5),
            StockPmrItem("RM0460", "Makhani Gravy Masala", "KG", 0.8),
        )
        fun make(bomCode: String, bomName: String, items: List<StockPmrItem>, batches: Int, startSeq: Int) =
            (1..batches).map { i ->
                StockPmr("26-27/${startSeq + i}", "$bomName $ddmmyyyy ${batches}BATCH", bomCode, bomName, i, today, items)
            }
        return make("BOM000210", "DAL MAKHNI (1 KG)", dal, 4, 9720) +
            make("BOM000311", "PANEER BUTTER MASALA (1 KG)", paneer, 2, 9731)
    }

    fun batchCodes(today: String): List<BatchCode> {
        fun d(n: Int) = StockCore.addDays(today, n)
        return listOf(
            // Urad: oldest received (2411) expires LATEST → FIFO picks 2411, FEFO would pick 2312.
            BatchCode("RM0012", "URAD-2411", d(-90), d(120), 50.0, "KG"),
            BatchCode("RM0012", "URAD-2312", d(-10), d(15), 20.0, "KG"),
            BatchCode("RM0012", "URAD-2210", d(-200), d(-3), 12.0, "KG"), // expired
            BatchCode("RM0031", "RAJ-2402", d(-40), d(90), 25.0, "KG"),
            BatchCode("RM0031", "RAJ-2401", d(-60), d(1), 10.0, "KG"),
            BatchCode("RM0104", "BUT-A17", d(-20), d(45), 30.0, "KG"),
            BatchCode("RM0104", "BUT-A09", d(-50), d(0), 8.0, "KG"),  // near-expiry
            BatchCode("RM0220", "CRM-551", d(-5), d(10), 18.0, "KG"),
            BatchCode("RM0450", "DMM-77", d(-15), d(200), 15.0, "KG"),
            BatchCode("RM0600", "PNR-901", d(-2), d(7), 60.0, "KG"),
            BatchCode("RM0600", "PNR-880", d(-6), d(-1), 20.0, "KG"), // expired
            BatchCode("RM0460", "MGM-33", d(-30), d(150), 12.0, "KG"),
        )
    }

    fun wipBatches(today: String): List<WipBatch> {
        val ddmmyyyy = today.split("-").reversed().joinToString("-")
        fun make(bomCode: String, bomName: String, batches: Int, ideal: Double, lot: String) =
            (1..batches).map { i ->
                WipBatch("$bomName $ddmmyyyy ${batches}BATCH", bomCode, bomName, i, "$lot-%02d".format(i), today, ideal, 0.0, "KG")
            }
        return make("BOM000210", "DAL MAKHNI (1 KG)", 4, 96.0, "WIP-DM") +
            make("BOM000311", "PANEER BUTTER MASALA (1 KG)", 2, 80.0, "WIP-PBM")
    }
}
