package com.identity.build.data

object Lists {
    val categories = listOf(
        "Electronics & chargers", "Personal care & hygiene", "Books & study", "Stationery & office supplies",
        "Folders, binders & storage", "Clothing & shoes", "Bedding & towels", "Sports & training",
        "Tools & repairs", "Cleaning supplies", "Furniture & decor", "Gifts & keepsakes", "Misc / unsorted",
    )
    val locations = listOf(
        "Desk", "Desk drawers", "Bookshelf", "Wardrobe", "Bed area", "Boxes and storage", "Floor (unsorted)", "Bag",
    )
    val itemStatuses = listOf("In use", "Spare", "Needs fixing", "Almost finished", "Gone")
    val itemDecisions = listOf("Keep", "Give away", "Sell", "Throw away")
    val removeDecisions = setOf("Give away", "Sell", "Throw away")

    val docTypes = listOf(
        "Identity & civil", "Education & certificates", "Work & employment", "Bank & finance", "Tax",
        "Insurance & policies", "Car & transport", "Property & housing", "Legal & contracts",
        "Receipts & warranties", "Health records", "Family", "Letters & official notices", "Misc / unsorted",
    )
    val formats = listOf("Original", "Copy", "Digital only")
    val scanStatuses = listOf("Scanned", "Needs scan", "No scan needed")
    val docDecisions = listOf("Keep", "Scan then shred", "Shred", "Hand over")
    val docLeaveDecisions = setOf("Scan then shred", "Shred", "Hand over")

    /** The combined rules of 03.12.2026, numbered as the person knows them. */
    val rules = listOf(
        "Recovery" to "If a day misses exactly one core task and the next day is fully Green, the earlier day counts as Green too.",
        "Coding debt" to "Extra coding time pays back earlier shortfalls, but only those from the last 7 days. Older coding debt is written off.",
        "Priority" to "Set the current day's priority first.",
        "Neutral days" to "A day can be marked Neutral, decided at the start of the day. Neutral days aren't scored and don't break the 5 AM streak.",
        "Non-PC days" to "On a day without a computer, do the tasks you can (German and English), split 30/70.",
        "Day colours" to "Every day has two anchors: waking between 5:00 and 5:35 (5:36 or later is a miss) and 15 minutes of sports. " +
            "Green = both anchors and all core tasks. Blue = both anchors. Red = an anchor missed. " +
            "A planned Rest day meets the sports anchor, up to 3 Rest days in any 7. A day too ill to train is entered as Sick and meets it too.",
        "Social time" to "Until the core tasks are done, socialising (going out, having fun) gets a 30-minute buffer on a timer. " +
            "When it runs out, go back and finish at least 1 hour of coding and 20 minutes of German; until then, no new social plans. " +
            "After that, social time is open. Time with R doesn't count as socialising.",
        "Morning phone" to "After waking, up to 10 minutes on the phone to shake off sleep. Longer counts as a breach and breaks the operation's phone detox objective.",
        "Winning an operation" to "At least 70% of objectives done (5 of 7) and at least 5 of 7 days non-Red.",
        "Bedtime" to "In bed by 20:20, unless work or a family matter needs you. Time with R takes priority over this rule. Missing it without such a reason is a breach.",
        "Phone detox" to "No Instagram, YouTube or other time-consuming apps. WhatsApp for information, and talking with R, are allowed.",
        "Breaches" to "A breach of rule 7, 8 or 10 turns the day Red, even if every task is done.",
    )
}
