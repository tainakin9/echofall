package com.tainakin.echofall

class Level(val index: Int, val title: String, val subtitle: String, val theme: Int) {
    val solids = ArrayList<Solid>()
    val items = ArrayList<Item>()
    val hazards = ArrayList<Hazard>()
    val objectives = ArrayList<Pair<Float, String>>()
    val safeZones = ArrayList<FloatArray>()
    val triggers = ArrayList<Trigger>()
    val puzzles = HashMap<Int, IntArray>()
    val puzzleState = HashMap<Int, IntArray>()
    var speedMult = 1f
    var learnThreshold = 3
    var endX = 7000f
    fun firstCheckpoint(): Float = items.firstOrNull { it.type == IT.CHECKPOINT }?.x ?: 200f
}

object Levels {
    const val COUNT = 5
    const val G = 600f
    val titles = arrayOf("THE FACILITY", "THE WOODS", "LINE 9", "ASHGROVE HOUSE", "LAB ZERO")
    val subtitles = arrayOf(
        "An abandoned research facility",
        "A dark forest",
        "An abandoned underground station",
        "An old isolated house",
        "The underground laboratory"
    )
    val roman = arrayOf("I", "II", "III", "IV", "V")

    private class B(val lv: Level) {
        fun f(v: Int) = v.toFloat()
        fun floor(x1: Int, x2: Int, y: Int = 600) { lv.solids.add(Solid(K.FLOOR, f(x1), f(y), f(x2 - x1), 1400f - y)) }
        fun crate(x: Int, w: Int = 70, h: Int = 60) { lv.solids.add(Solid(K.CRATE, f(x), G - h, f(w), f(h))) }
        fun pipe(x: Int, w: Int = 180) { lv.solids.add(Solid(K.PIPE, f(x), -600f, f(w), G - 70f + 600f)) }
        fun wall(x: Int, w: Int = 60) { lv.solids.add(Solid(K.WALL, f(x), -600f, f(w), G + 600f)) }
        fun plat(x: Int, y: Int, w: Int) { lv.solids.add(Solid(K.PLATFORM, f(x), f(y), f(w), 18f)) }
        fun crumble(x1: Int, x2: Int, y: Int = 600) {
            var x = x1
            while (x < x2) { val w = minOf(90, x2 - x); lv.solids.add(Solid(K.CRUMBLE, f(x), f(y), f(w), 22f)); x += 90 }
        }
        fun door(x: Int, key: Int) { lv.solids.add(Solid(K.DOOR, f(x), -600f, 50f, G + 600f, key)) }
        fun gate(x: Int, id: Int) { lv.solids.add(Solid(K.GATE, f(x), -600f, 40f, G + 600f, id)) }
        fun vdoor(x: Int, id: Int, code: IntArray) {
            lv.solids.add(Solid(K.VDOOR, f(x), -600f, 60f, G + 600f, id))
            lv.puzzles[id] = code; lv.puzzleState[id] = IntArray(code.size)
        }
        fun item(type: Int, x: Int, y: Int = 600, id: Int = 0, text: String = "") { lv.items.add(Item(type, f(x), f(y), id, text)) }
        fun locker(x: Int) = item(IT.LOCKER, x)
        fun bottle(x: Int, y: Int = 600) = item(IT.BOTTLE, x, y)
        fun key(x: Int, y: Int, id: Int) = item(IT.KEY, x, y, id)
        fun switch(x: Int, id: Int) = item(IT.SWITCH, x, 600, id)
        fun panel(x: Int, id: Int) = item(IT.PANEL, x, 600, id)
        fun note(x: Int, text: String) = item(IT.NOTE, x, 600, 0, text)
        fun glyph(x: Int, y: Int, id: Int) = item(IT.GLYPH, x, y, id)
        fun checkpoint(x: Int) { item(IT.CHECKPOINT, x); lv.safeZones.add(floatArrayOf(f(x - 220), f(x + 260))) }
        fun exit(x: Int) { item(IT.EXIT, x); lv.endX = f(x) }
        fun cans(x: Int) = item(IT.CANS, x)
        fun lamp(x: Int, y: Int = 110) = item(IT.LAMP, x, y)
        fun scare(x: Int, kind: Int) = item(IT.SCARE, x, 600, kind)
        fun steam(x: Int, period: Float, on: Float, off: Float) { lv.hazards.add(Hazard(HZ.STEAM, f(x - 28), G - 270f, 56f, 270f, period, on, off)) }
        fun spark(x1: Int, x2: Int, period: Float, on: Float, off: Float) { lv.hazards.add(Hazard(HZ.SPARK, f(x1), G - 24f, f(x2 - x1), 24f, period, on, off)) }
        fun branches(x1: Int, x2: Int) { lv.hazards.add(Hazard(HZ.BRANCHES, f(x1), G - 20f, f(x2 - x1), 20f)) }
        fun obj(x: Int, t: String) { lv.objectives.add(Pair(f(x), t)) }
        fun trig(x: Int, spawn: Int, st: Int) { lv.triggers.add(Trigger(f(x), f(spawn), st)) }
    }

    fun build(i: Int): Level {
        val idx = i.coerceIn(0, COUNT - 1)
        val lv = Level(idx, titles[idx], subtitles[idx], idx)
        val b = B(lv)
        when (idx) {
            0 -> facility(b); 1 -> woods(b); 2 -> subway(b); 3 -> house(b); else -> lab(b)
        }
        lv.objectives.sortBy { it.first }
        return lv
    }

    private fun facility(b: B) = with(b) {
        floor(-300, 6900); wall(-120); wall(6880)
        checkpoint(260)
        note(470, "DAY 41 - Subject ECHO no longer reacts to light. It reacts to SOUND. If you hear it breathing... stop moving. Crouch. Stay in the dark.")
        obj(0, "Find a way out of the facility.")
        obj(700, "Jump over the debris.")
        crate(900, 80, 60)
        lamp(1100)
        obj(1150, "Low pipes ahead - CROUCH or SLIDE under them.")
        pipe(1300, 220)
        bottle(1620)
        obj(1560, "A bottle. THROW it to make noise somewhere else.")
        obj(1780, "Loose cans - jump over them. Noise draws IT to you.")
        cans(1900)
        lamp(1980)
        scare(2100, 0)
        obj(2250, "Something is awake. HIDE in lockers when IT comes near.")
        locker(2400)
        trig(2560, 1500, Creature.INVESTIGATE)
        obj(2560, "Find the RED keycard. Walk gently or crouch - running is loud.")
        crate(2850, 80, 70)
        plat(2950, 480, 600)
        key(3420, 480, 1)
        locker(3150)
        lamp(3300)
        pipe(3700, 200)
        crate(3980, 70, 50)
        locker(4080)
        door(4250, 1)
        checkpoint(4560)
        note(4740, "RELAY LOG - The east gate only opens when the relay switch is pulled. It patrols the cold room. Don't run in there.")
        obj(4400, "Pull the relay switch to open the east gate.")
        trig(4900, 3900, Creature.PATROL)
        bottle(4950)
        pipe(5100, 160)
        cans(5320)
        crate(5460, 70, 70)
        locker(5620)
        switch(5780, 1)
        lamp(5800)
        gate(6000, 1)
        obj(6050, "Reach the service elevator.")
        lamp(6300)
        exit(6560)
    }

    private fun woods(b: B) = with(b) {
        floor(-300, 1600); floor(1720, 4900); floor(5050, 5400); floor(5520, 7900); wall(-120); wall(7880)
        checkpoint(260)
        note(470, "Carved into the cabin door: THE TREES REMEMBER FOOTSTEPS. Dry branches will give you away. Crouch through them.")
        obj(0, "Cross the woods to the old subway entrance.")
        obj(760, "Dry branches crack loudly unless you CROUCH.")
        branches(900, 1350)
        obj(1420, "Jump the gap. Wide gaps need a running jump.")
        bottle(1800); bottle(1960)
        trig(2050, 3300, Creature.PATROL)
        scare(2060, 1)
        obj(2060, "IT is somewhere ahead. Lure it with a THROWN bottle, or hide in a hollow trunk.")
        locker(2350)
        crate(2600, 90, 60)
        branches(2780, 3300)
        plat(2760, 470, 240); plat(3060, 420, 230); plat(3350, 470, 260)
        locker(3650)
        bottle(3760)
        crate(3920, 80, 70)
        checkpoint(4300)
        note(4480, "RANGER'S LOG - The fence key is up in the hunting stand. Stay low in the brush. It circles back when it loses you.")
        obj(4320, "Find the gate key in the hunting stand.")
        trig(4640, 3700, Creature.INVESTIGATE)
        lamp(5200, 160)
        branches(5600, 5900)
        plat(5650, 500, 160); plat(5850, 400, 200)
        key(5960, 400, 2)
        locker(6120)
        bottle(6180)
        door(6400, 2)
        obj(6450, "The subway entrance is close. Keep going!")
        crate(6700, 80, 60)
        branches(6900, 7200)
        locker(7050)
        lamp(7450, 160)
        exit(7600)
    }

    private fun subway(b: B) = with(b) {
        floor(-300, 7900); wall(-120); wall(7880)
        checkpoint(260)
        note(470, "MAINTENANCE NOTICE - Steam valves vent in cycles. Track rails are LIVE when they glow blue. Use the ledges.")
        obj(0, "Find the maintenance tunnel through the station.")
        obj(780, "Steam vents pulse in a rhythm. Wait for the hiss to stop, then pass.")
        steam(1000, 3.0f, 1.2f, 0f); steam(1350, 3.0f, 1.2f, 1.5f)
        lamp(1180)
        obj(1620, "Live rail! Climb onto the ledge, or cross while it is dark.")
        crate(1740, 70, 70)
        spark(1850, 2350, 4.0f, 2.0f, 0f)
        plat(1830, 470, 520)
        trig(2500, 1500, Creature.INVESTIGATE)
        obj(2500, "IT followed you underground. Find the switch to power the gate.")
        bottle(2640); locker(2760)
        lamp(2900)
        pipe(2980, 200)
        cans(3180)
        switch(3320, 1)
        locker(3520); bottle(3580)
        steam(3720, 2.6f, 1.0f, 0.5f)
        gate(3900, 1)
        checkpoint(4300)
        note(4480, "Torn timetable - 'Line 9 closed after the incident. The blue keycard was left in the signal booth above the rails.'")
        obj(4320, "Find the BLUE keycard in the signal booth.")
        trig(4700, 3600, Creature.PATROL)
        steam(4820, 2.4f, 0.9f, 0f); steam(5060, 2.4f, 0.9f, 0.8f); steam(5300, 2.4f, 0.9f, 1.6f)
        lamp(5060)
        pipe(5600, 200)
        locker(5820)
        crate(5880, 60, 60)
        spark(6000, 6520, 3.6f, 1.8f, 0f)
        plat(5960, 480, 580)
        key(6260, 480, 3)
        bottle(6640); locker(6740)
        door(6900, 3)
        obj(6950, "The maintenance tunnel - get out!")
        lamp(7200)
        exit(7500)
    }

    private fun house(b: B) = with(b) {
        floor(-300, 1100); crumble(1100, 1370); floor(1370, 4300); crumble(4300, 4570)
        floor(4570, 5300); crumble(5300, 5480); floor(5480, 7200)
        wall(-120); wall(7150)
        checkpoint(260)
        note(470, "DIARY - Mother says the floors are rotten. Never stand still on cracked boards. And never, ever make a sound after dark.")
        obj(0, "Escape the Ashgrove house.")
        obj(880, "Cracked boards collapse - keep moving across them!")
        lamp(700)
        scare(1450, 2)
        trig(1520, 2750, Creature.INVESTIGATE)
        obj(1520, "Something is coming down the hall. Hide in the wardrobe!")
        locker(1720)
        lamp(1950)
        crate(2080, 90, 55)
        glyph(2320, 380, 0)
        obj(2200, "Symbols are painted on the wall. Remember them...")
        bottle(2560); locker(2760)
        cans(2940)
        lamp(3100)
        panel(3230, 0)
        vdoor(3330, 0, intArrayOf(1, 3, 0, 2))
        obj(3050, "The door is jammed. Turn the valves to match the painted symbols.")
        checkpoint(3740)
        note(3920, "FATHER'S NOTE - 'I locked IT upstairs. The front door lock is wired to the switch by the old stairs. God forgive me.'")
        obj(3760, "Find the switch that unlocks the front door.")
        trig(4120, 3150, Creature.PATROL)
        locker(4700)
        plat(4800, 490, 200); plat(5040, 390, 260)
        bottle(5140, 390)
        lamp(5200)
        pipe(5700, 180)
        cans(5960)
        locker(6100)
        switch(6260, 1)
        gate(6500, 1)
        obj(6540, "The front door! Get out!")
        exit(6900)
    }

    private fun lab(b: B) = with(b) {
        lv.speedMult = 1.12f; lv.learnThreshold = 2
        floor(-300, 2600); crumble(2600, 2870); floor(2870, 8600); wall(-120); wall(8580)
        checkpoint(260)
        note(470, "DR. VARGA, FINAL ENTRY - 'ECHO adapts. It remembers where we hid. It remembers our tricks. If you are reading this: vary everything.'")
        obj(0, "Reach the surface elevator. Lab Zero is sealed.")
        steam(900, 2.8f, 1.1f, 0f)
        lamp(1000)
        pipe(1150, 200)
        trig(1420, 2350, Creature.INVESTIGATE)
        obj(1420, "IT is in the vents. It learns - don't repeat the same trick.")
        locker(1600); bottle(1700); bottle(1760)
        crate(1820, 60, 60)
        spark(1900, 2300, 3.4f, 1.6f, 0f)
        plat(1890, 470, 420)
        glyph(2100, 330, 1)
        lamp(2450)
        locker(3060)
        cans(3220)
        panel(3500, 1)
        vdoor(3600, 1, intArrayOf(2, 2, 1, 3))
        obj(3280, "Sealed bulkhead. Match the symbols you saw above the live rail.")
        checkpoint(3960)
        note(4140, "SECURITY - Elevator wing requires the YELLOW keycard from Lab B and the relay switch. Lockdown triggers in the elevator corridor.")
        obj(3980, "Find the YELLOW keycard, then pull the relay switch.")
        trig(4400, 3300, Creature.PATROL)
        steam(4520, 2.2f, 0.8f, 0f); steam(4720, 2.2f, 0.8f, 0.7f)
        plat(4900, 480, 300); plat(5240, 380, 260)
        key(5400, 380, 4)
        locker(5100)
        lamp(5350)
        pipe(5640, 200)
        bottle(5760)
        switch(5920, 1)
        locker(6060)
        gate(6200, 1)
        checkpoint(6500)
        obj(6520, "Use the yellow keycard on the elevator wing door.")
        door(6900, 4)
        trig(7060, 6620, Creature.CHASE)
        obj(7060, "LOCKDOWN! RUN TO THE ELEVATOR!")
        steam(7420, 2.0f, 0.7f, 0f)
        lamp(7500)
        crate(7680, 70, 60)
        pipe(7920, 180)
        spark(8140, 8320, 3.0f, 1.2f, 0.5f)
        exit(8460)
    }
}
