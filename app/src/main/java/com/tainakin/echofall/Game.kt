package com.tainakin.echofall

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

object S { const val MENU = 0; const val CHAPTERS = 1; const val SETTINGS = 2; const val PLAY = 3; const val PAUSE = 4; const val DEAD = 5; const val COMPLETE = 6; const val ENDING = 7 }
object D { const val CAUGHT = 0; const val NOISE = 1; const val LIGHT = 2; const val SEEN_HIDE = 3; const val LEARNED = 4; const val STEAM = 5; const val SPARK = 6; const val FALL = 7; const val CRUMBLE = 8; const val PUZZLE = 9 }

class Btn(val id: Int, var x: Float, var y: Float, val r: Float)

class Game(ctx: Context, val audio: AudioEngine) {
    private val prefs = ctx.getSharedPreferences("echofall", Context.MODE_PRIVATE)
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (e: Exception) { null }

    val rnd = Random(System.nanoTime())
    var vw = 1280f
    val vh = 720f
    var scale = 1f
    var state = S.MENU
    var prevState = S.MENU
    var level: Level = Levels.build(0)
    val player = Player()
    val creature = Creature()
    var time = 0f; var realT = 0f; var levelTime = 0f; var menuT = 0f
    var noise = 0f; var noiseFlash = 0f
    var camX = 0f; var camY = 0f; var shake = 0f
    var cpX = 0f; var cpBottles = 0
    private val pickedSinceCp = ArrayList<Item>()
    var deaths = 0; var deathsAtCp = 0; var deathCause = 0; var deadT = 0f
    var completeT = 0f; var endingT = 0f; var introT = 0f
    var toastText = ""; var toastT = 0f
    var noteText: String? = null; var notesFound = 0
    var puzzleId = -1
    var bottlesThrown = 0; private var trickWarned = false
    val projs = ArrayList<Proj>()
    val parts = ArrayList<Particle>()
    var scareT = 0f; var scareKind = 0
    var flashT = 0f; private var nextLightning = 8f
    private var assist = 1f
    var intensity = 0f
    private var lockedMsgCd = 0f

    var sfxVol = prefs.getFloat("sfx", 0.85f)
    var musicVol = prefs.getFloat("music", 0.7f)
    var vibOn = prefs.getBoolean("vib", true)

    var joyId = -1; var joyBaseX = 0f; var joyBaseY = 0f; var joyX = 0f
    private var sliderId = -1; private var sliderWhich = -1
    val btnJump = Btn(0, 0f, 0f, 64f)
    val btnSlide = Btn(1, 0f, 0f, 48f)
    val btnCrouch = Btn(2, 0f, 0f, 46f)
    val btnThrow = Btn(3, 0f, 0f, 44f)
    val btnAct = Btn(4, 0f, 0f, 52f)
    val btnPause = Btn(5, 0f, 0f, 30f)
    val btnLight = Btn(6, 0f, 0f, 30f)
    val actionBtns = listOf(btnJump, btnSlide, btnCrouch, btnThrow, btnAct)
    val pressed = HashMap<Int, Int>()

    val keyNames = arrayOf("", "RED", "GREEN", "BLUE", "YELLOW")

    init { layout(); startMenu() }

    // ------------------------------------------------------------------ setup
    fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        scale = h / 720f
        vw = w / scale
        layout()
        if (state == S.MENU || state == S.CHAPTERS || (state == S.SETTINGS && prevState == S.MENU)) camX = player.x - vw * 0.58f
    }

    private fun layout() {
        btnJump.x = vw - 105f; btnJump.y = vh - 115f
        btnSlide.x = vw - 248f; btnSlide.y = vh - 76f
        btnCrouch.x = vw - 240f; btnCrouch.y = vh - 208f
        btnAct.x = vw - 108f; btnAct.y = vh - 268f
        btnThrow.x = vw - 378f; btnThrow.y = vh - 70f
        btnPause.x = vw - 46f; btnPause.y = 46f
        btnLight.x = vw - 116f; btnLight.y = 46f
    }

    fun hasSave(): Boolean = prefs.getBoolean("hasSave", false)
    fun unlocked(): Int = prefs.getInt("unlocked", 0)

    fun startMenu() {
        state = S.MENU
        level = Levels.build(0)
        player.reset(720f); player.flashlight = true; player.y = 600f; player.onGround = true
        creature.state = Creature.PATROL; creature.x = 1180f; creature.y = 600f; creature.facing = -1f; creature.appear = 1f; creature.speedNow = 0f
        camX = player.x - vw * 0.58f; camY = 0f
        noteText = null; puzzleId = -1; projs.clear(); parts.clear()
        audio.theme = 0; audio.intensity = 0f; audio.tension = 0.12f; audio.muffled = false
        intensity = 0f
    }

    fun startLevel(i: Int, cp: Float = -1f, bottles: Int = 0) {
        level = Levels.build(i)
        time = 0f; levelTime = 0f; deaths = 0; deathsAtCp = 0; notesFound = 0; bottlesThrown = 0; trickWarned = false
        projs.clear(); parts.clear(); pickedSinceCp.clear(); noise = 0f; puzzleId = -1; noteText = null
        scareT = 0f; flashT = 0f; assist = 1f; intensity = 0f
        player.keys.clear(); player.bottles = bottles; player.flashlight = true
        creature.state = Creature.DORMANT; creature.appear = 0f
        cpX = level.firstCheckpoint()
        if (cp > cpX + 1f) {
            cpX = cp
            for (it in level.items) {
                if (it.x < cp && it.type == IT.KEY) { it.taken = true; player.keys.add(it.id) }
                if (it.x < cp && it.type == IT.BOTTLE) it.taken = true
                if (it.x < cp && it.type == IT.SWITCH) { it.state = 1; openGate(it.id, false) }
                if (it.x <= cp + 1f && it.type == IT.CHECKPOINT) it.state = 1
                if (it.x < cp && (it.type == IT.SCARE || it.type == IT.CANS)) it.state = 1
            }
            for (s in level.solids) if (s.isDoor && s.x < cp) { s.active = false; s.openAnim = 1f }
            for (t in level.triggers) if (t.x < cp) t.fired = true
        } else {
            level.items.firstOrNull { it.type == IT.CHECKPOINT }?.state = 1
        }
        cpBottles = player.bottles
        player.reset(cpX); player.maxX = cpX
        placeCreatureAfterRespawn()
        camX = player.x - vw * 0.42f; camY = 0f
        state = S.PLAY; introT = 0f
        audio.theme = level.theme; audio.muffled = false
        nextLightning = 6f + rnd.nextFloat() * 6f
        save(i)
    }

    private fun save(i: Int) {
        prefs.edit().putBoolean("hasSave", true).putInt("lvl", i).putFloat("cp", cpX).putInt("bottles", cpBottles)
            .putInt("unlocked", max(unlocked(), i)).apply()
    }

    fun continueGame() {
        val l = prefs.getInt("lvl", 0).coerceIn(0, Levels.COUNT - 1)
        startLevel(l, prefs.getFloat("cp", -1f), prefs.getInt("bottles", 0))
    }

    private fun saveSettings() {
        prefs.edit().putFloat("sfx", sfxVol).putFloat("music", musicVol).putBoolean("vib", vibOn).apply()
    }

    private fun placeCreatureAfterRespawn() {
        val c = creature
        if (level.triggers.any { it.fired }) {
            var x = cpX - 950f
            for (z in level.safeZones) if (x > z[0] && x < z[1]) x = z[0] - 80f
            c.x = x; c.y = groundAt(x); c.state = Creature.PATROL; c.appear = 1f; c.timer = 0f
            c.targetX = x; c.facing = 1f; c.checkLocker = null; c.lostT = 0f
        } else {
            c.state = Creature.DORMANT
        }
    }

    fun respawn() {
        val p = player
        p.reset(cpX)
        p.bottles = cpBottles
        for (it in pickedSinceCp) it.taken = false
        pickedSinceCp.clear()
        for (s in level.solids) if (s.kind == K.CRUMBLE) { s.active = true; s.crumbleT = -1f; s.fallY = 0f }
        for (it in level.items) if (it.type == IT.CANS && it.x > cpX) it.state = 0
        for (t in level.triggers) if (t.x > cpX) t.fired = false
        projs.clear(); parts.clear()
        noise = 0f; puzzleId = -1; noteText = null
        assist = when { deathsAtCp >= 4 -> 0.85f; deathsAtCp >= 2 -> 0.92f; else -> 1f }
        placeCreatureAfterRespawn()
        camX = p.x - vw * 0.42f
        state = S.PLAY
        audio.muffled = false
    }

    // ------------------------------------------------------------------ helpers
    fun toast(s: String) { toastText = s; toastT = 3.2f }
    private fun msg(t: String) { if (lockedMsgCd <= 0f) { toast(t); lockedMsgCd = 3f } }

    fun vibrate(ms: Long) {
        if (!vibOn) return
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        } catch (_: Exception) { }
    }

    fun playerInSafe(): Boolean { for (z in level.safeZones) if (player.x > z[0] && player.x < z[1]) return true; return false }

    fun groundAt(x: Float): Float {
        var best = 600f
        var found = false
        for (s in level.solids) {
            if (!s.active) continue
            if ((s.kind == K.FLOOR || s.kind == K.CRUMBLE) && x >= s.x && x <= s.x + s.w) {
                if (!found || s.y < best) { best = s.y; found = true }
            }
        }
        return best
    }

    private fun overlaps(l: Float, t: Float, r: Float, b: Float, s: Solid): Boolean =
        l < s.x + s.w && r > s.x && t < s.y + s.h && b > s.y

    private fun canStand(): Boolean {
        val p = player
        for (s in level.solids) {
            if (!s.active || s.oneWay) continue
            if (overlaps(p.x - 17f, p.y - 110f, p.x + 17f, p.y - 1f, s)) return false
        }
        return true
    }

    fun objective(): String {
        var o = ""
        for ((x, t) in level.objectives) if (player.maxX >= x) o = t
        return o
    }

    fun lampLevel(it: Item): Float {
        val t = realT
        var f = 0.85f + 0.15f * sin(t * 3f + it.x)
        val n = sin(t * 11.3f + it.x * 0.7f) * sin(t * 4.1f + it.x * 0.13f)
        if (n > 0.8f) f = 0.15f
        val near = creature.state != Creature.DORMANT && abs(creature.x - it.x) < 650f
        if (near || scareT > 0f) { if (((t * 14f).toInt() + it.x.toInt() / 7) % 3 == 0) f = 0.05f }
        return f
    }

    fun flashFlicker(): Float =
        if (creature.state != Creature.DORMANT && state != S.MENU && abs(creature.x - player.x) < 480f && ((realT * 17f).toInt() % 4 == 0)) 0.45f else 1f

    // ------------------------------------------------------------------ update
    fun update(dtIn: Float) {
        val dt = min(dtIn, 0.05f)
        realT += dt; menuT += dt
        if (toastT > 0f) toastT -= dt
        flashT = max(0f, flashT - dt * 2.2f)
        shake = max(0f, shake - dt * 2f)
        audio.sfxVol = sfxVol; audio.musicVol = musicVol
        when (state) {
            S.MENU, S.CHAPTERS, S.SETTINGS -> {
                if (prevState != S.PAUSE || state != S.SETTINGS) {
                    player.anim += dt * 0.5f
                    creature.anim += dt
                    audio.intensity = 0f; audio.tension = 0.15f
                    if (rnd.nextFloat() < dt * 0.06f) { flashT = 0.6f }
                }
            }
            S.PLAY -> updatePlay(dt)
            S.DEAD -> {
                deadT += dt; updateParticles(dt)
                intensity = max(0f, intensity - dt); audio.intensity = intensity; audio.tension = 0f
            }
            S.COMPLETE -> { completeT += dt; audio.intensity = 0f; audio.tension = 0f }
            S.ENDING -> { endingT += dt; audio.intensity = 0f; audio.tension = 0f }
            else -> { }
        }
    }

    private fun updatePlay(dt: Float) {
        introT += dt
        lockedMsgCd -= dt
        if (noteText != null) return
        time += dt; levelTime += dt
        val steps = if (dt > 0.02f) 3 else 2
        val sdt = dt / steps
        for (k in 0 until steps) {
            updatePlayer(sdt)
            if (state != S.PLAY) return
        }
        updateItems(dt); if (state != S.PLAY) return
        updateSolids(dt)
        updateHazards(); if (state != S.PLAY) return
        updateTriggers()
        updateCreature(dt); if (state != S.PLAY) return
        updateProjs(dt)
        updateParticles(dt)
        noise = max(0f, noise - dt * (if (player.hidden != null) 40f else 22f))
        noiseFlash = max(0f, noiseFlash - dt * 2f)
        if (scareT > 0f) scareT -= dt
        if (level.theme == 3 || level.theme == 1) {
            nextLightning -= dt
            if (nextLightning <= 0f) { flashT = 1f; nextLightning = 9f + rnd.nextFloat() * 10f; audio.play("thunder", 0.8f) }
        }
        val tx = player.x - vw * 0.42f + player.facing * 50f
        camX += (tx - camX) * min(1f, dt * 3f)
        val ty = min(0f, player.y - 430f)
        camY += (ty - camY) * min(1f, dt * 3f)
        val c = creature
        val dist = abs(c.x - player.x)
        val target = when (c.state) {
            Creature.CHASE -> 0.55f + 0.45f * (1f - dist / 900f).coerceIn(0f, 1f)
            Creature.INVESTIGATE, Creature.CHECK_HIDE -> 0.25f * (1f - dist / 1200f).coerceIn(0f, 1f)
            else -> 0f
        }
        intensity += (target - intensity) * min(1f, dt * 2f)
        audio.intensity = intensity
        audio.tension = if (c.state == Creature.DORMANT) 0f else (1f - dist / 1400f).coerceIn(0f, 1f)
        audio.muffled = player.hidden != null
    }

    private fun updatePlayer(dt: Float) {
        val p = player
        if (p.hidden != null) { p.vx = 0f; p.vy = 0f; return }
        val ax = if (puzzleId >= 0) 0f else joyX
        val mag = abs(ax)
        val wantRun = mag > 0.72f && !p.crouch
        val target = when {
            mag < 0.2f -> 0f
            p.crouch -> 115f
            wantRun -> 380f
            else -> 175f
        } * sign(ax)
        if (p.slideT > 0f) {
            p.slideT -= dt
            p.vx = p.facing * (200f + 360f * (p.slideT / 0.6f).coerceAtLeast(0f))
            if (p.slideT <= 0f) { p.slideT = 0f; if (!canStand()) p.crouch = true }
        } else {
            val acc = if (p.onGround) 2400f else 1300f
            p.vx = approach(p.vx, target, acc * dt)
            if (mag >= 0.2f) p.facing = sign(ax)
        }
        p.jumpBuf -= dt
        p.coyote = if (p.onGround) 0.1f else p.coyote - dt
        if (p.jumpBuf > 0f && p.coyote > 0f && p.slideT <= 0f) {
            if (!p.crouch || canStand()) {
                p.crouch = false; p.vy = -960f; p.onGround = false; p.coyote = 0f; p.jumpBuf = 0f
                makeNoise(p.x, 4f, 200f, true)
            }
        }
        p.vy += 2600f * dt
        if (p.vy > 1500f) p.vy = 1500f
        moveX(dt)
        val wasGround = p.onGround
        val preVy = p.vy
        moveY(dt)
        if (!wasGround && p.onGround) land(preVy)
        if (p.onGround && abs(p.vx) > 20f && p.slideT <= 0f) {
            p.stepAcc += abs(p.vx) * dt
            val stride = if (abs(p.vx) > 300f) 95f else 62f
            if (p.stepAcc > stride) { p.stepAcc = 0f; footstep() }
        }
        p.anim += dt * abs(p.vx) / 22f
        p.maxX = max(p.maxX, p.x)
        if (p.crumbleFall > 0f) p.crumbleFall -= dt
        if (p.y > 950f) die(if (p.crumbleFall > 0f) D.CRUMBLE else D.FALL)
    }

    private fun approach(v: Float, t: Float, d: Float): Float = if (v < t) min(t, v + d) else max(t, v - d)

    private fun moveX(dt: Float) {
        val p = player
        p.x += p.vx * dt
        val h = p.h
        for (s in level.solids) {
            if (!s.active || s.oneWay) continue
            if (overlaps(p.x - 17f, p.y - h, p.x + 17f, p.y, s)) {
                if (p.vx > 0f) p.x = s.x - 17.01f
                else if (p.vx < 0f) p.x = s.x + s.w + 17.01f
                else { if (p.x < s.x + s.w / 2) p.x = s.x - 17.01f else p.x = s.x + s.w + 17.01f }
                p.vx = 0f
                if (s.isDoor) bump(s)
            }
        }
    }

    private fun moveY(dt: Float) {
        val p = player
        val prevBottom = p.y
        p.y += p.vy * dt
        p.onGround = false
        p.standingOn = null
        val h = p.h
        for (s in level.solids) {
            if (!s.active) continue
            if (s.oneWay) {
                if (p.vy >= 0f && prevBottom <= s.y + 0.5f && p.y >= s.y && p.x + 15f > s.x && p.x - 15f < s.x + s.w) {
                    p.y = s.y; p.vy = 0f; p.onGround = true; p.standingOn = s
                }
                continue
            }
            if (overlaps(p.x - 17f, p.y - h, p.x + 17f, p.y, s)) {
                if (p.vy > 0f) { p.y = s.y; p.onGround = true; p.standingOn = s }
                else if (p.vy < 0f) p.y = s.y + s.h + h
                p.vy = 0f
            }
        }
        val so = p.standingOn
        if (so != null && so.kind == K.CRUMBLE && so.crumbleT < 0f) {
            so.crumbleT = 0f
            audio.play("creak", 0.5f)
        }
    }

    private fun land(vy: Float) {
        val p = player
        if (vy > 1020f) {
            audio.play("land", 0.9f); makeNoise(p.x, 30f, 900f, true); shake = 0.35f; vibrate(40)
            if (p.crouch) noise -= 10f
        } else if (vy > 450f) {
            audio.play("step", if (p.crouch) 0.2f else 0.5f)
            makeNoise(p.x, if (p.crouch) 2f else 6f, if (p.crouch) 100f else 300f, true)
        }
    }

    private fun inBranches(): Boolean {
        for (h in level.hazards) if (h.type == HZ.BRANCHES && player.x > h.x && player.x < h.x + h.w && player.y > h.y) return true
        return false
    }

    private fun footstep() {
        val p = player
        val br = inBranches()
        when {
            p.crouch -> { audio.play(if (br) "crack" else "step", if (br) 0.12f else 0.12f); makeNoise(p.x, 1f, 70f, true) }
            br -> { audio.play("crack", 1f); makeNoise(p.x, 26f, 1000f, true) }
            abs(p.vx) > 300f -> { audio.play("step", 0.8f); makeNoise(p.x, 13f, 650f, true) }
            else -> { audio.play("step", 0.35f); makeNoise(p.x, 4f, 250f, true) }
        }
    }

    private fun bump(s: Solid) {
        when (s.kind) {
            K.DOOR -> if (player.keys.contains(s.id)) openDoor(s) else msg("Locked. You need the " + keyNames[s.id] + " keycard.")
            K.GATE -> msg("The gate is shut. It has no power - find a switch.")
            K.VDOOR -> msg("Jammed tight. Use the valve panel beside it.")
        }
    }

    private fun openDoor(s: Solid) {
        s.active = false
        audio.play("door"); makeNoise(s.x, 12f, 600f, true)
        toast("The " + keyNames[s.id] + " keycard works. The door slides open.")
    }

    private fun openGate(id: Int, sound: Boolean) {
        for (s in level.solids) if (s.kind == K.GATE && s.id == id && s.active) {
            s.active = false
            if (sound) audio.play("door", 0.8f)
        }
    }

    private fun updateSolids(dt: Float) {
        for (s in level.solids) {
            if (s.isDoor && !s.active && s.openAnim < 1f) s.openAnim = min(1f, s.openAnim + dt * 1.4f)
            if (s.kind == K.CRUMBLE) {
                if (s.active && s.crumbleT >= 0f) {
                    s.crumbleT += dt
                    if (s.crumbleT > 0.62f) {
                        s.active = false
                        audio.play("crumble", 0.9f)
                        makeNoise(s.x + s.w / 2, 0f, 900f, false)
                        if (player.standingOn === s || abs(player.x - (s.x + s.w / 2)) < 80f) player.crumbleFall = 1.5f
                        repeat(6) { parts.add(Particle(s.x + rnd.nextFloat() * s.w, s.y, (rnd.nextFloat() - 0.5f) * 80f, rnd.nextFloat() * 100f, 1.2f, 0xFF3A2C20.toInt(), 6f)) }
                    }
                } else if (!s.active) s.fallY += dt * 700f
            }
        }
    }

    private fun updateItems(dt: Float) {
        val p = player
        for (it in level.items) {
            it.t += dt
            if (it.taken) continue
            val dx = abs(it.x - p.x)
            when (it.type) {
                IT.BOTTLE -> if (dx < 34f && p.y - it.y > -100f && p.y - it.y < 60f && p.hidden == null) {
                    it.taken = true; p.bottles++; pickedSinceCp.add(it); audio.play("pickup", 0.6f)
                    toast("Picked up a bottle (" + p.bottles + "). THROW it to lure IT away.")
                }
                IT.KEY -> if (dx < 36f && p.y - it.y > -110f && p.y - it.y < 60f) {
                    it.taken = true; p.keys.add(it.id); audio.play("pickup", 0.9f); vibrate(30)
                    toast("Found the " + keyNames[it.id] + " keycard.")
                }
                IT.CHECKPOINT -> if (it.state == 0 && dx < 70f) {
                    it.state = 1; cpX = it.x; cpBottles = p.bottles; pickedSinceCp.clear(); deathsAtCp = 0; assist = 1f
                    audio.play("checkpoint"); toast("Safe room. Progress saved. IT cannot enter here.")
                    save(level.index)
                }
                IT.EXIT -> if (dx < 45f && p.hidden == null) completeLevel()
                IT.CANS -> if (it.state == 0 && dx < 26f && p.y > 570f && p.hidden == null) {
                    it.state = 1; audio.play("clang", 1f); makeNoise(it.x, 45f, 1300f, true); shake = 0.2f
                    toast("CLANG! That was loud...")
                }
                IT.SCARE -> if (it.state == 0 && p.x > it.x) {
                    it.state = 1; scareT = 2.2f; scareKind = it.id
                    when (it.id) {
                        0 -> audio.play("screech", 0.3f)
                        1 -> audio.play("growl", 0.5f)
                        else -> { flashT = 1f; audio.play("thunder", 1f) }
                    }
                }
            }
        }
    }

    private fun updateHazards() {
        val p = player
        for (h in level.hazards) {
            if (h.type == HZ.BRANCHES) continue
            val on = h.active(time)
            if (on && !h.wasOn && abs(h.x - p.x) < 1000f) {
                val g = (1f - abs(h.x - p.x) / 1000f) * 0.9f
                audio.play(if (h.type == HZ.STEAM) "hiss" else "zap", g)
            }
            h.wasOn = on
            if (on && p.hidden == null) {
                if (p.x + 15f > h.x && p.x - 15f < h.x + h.w && p.y - p.h < h.y + h.h && p.y > h.y + 2f) {
                    die(if (h.type == HZ.STEAM) D.STEAM else D.SPARK); return
                }
            }
        }
    }

    private fun updateTriggers() {
        for (t in level.triggers) {
            if (!t.fired && player.x > t.x) {
                t.fired = true
                val c = creature
                c.x = t.spawnX; c.y = groundAt(t.spawnX); c.state = t.state; c.appear = 0f
                c.targetX = player.x; c.lastKnownX = player.x; c.lostT = 0f; c.checkLocker = null
                c.facing = sign(player.x - c.x).let { if (it == 0f) 1f else it }
                c.timer = 0f
                if (t.state == Creature.PATROL) pickPatrol()
                audio.play("screech", if (t.state == Creature.CHASE) 1f else 0.7f)
                shake = 0.3f; vibrate(120)
            }
        }
    }

    private fun pickPatrol() {
        val c = creature
        val side = if (rnd.nextBoolean()) 1f else -1f
        val anchor = player.hidden?.x ?: player.x
        var tx = anchor + side * (650f + rnd.nextFloat() * 450f)
        for (z in level.safeZones) if (tx > z[0] && tx < z[1]) tx = if (side < 0f) z[0] - 60f else z[1] + 60f
        c.targetX = tx.coerceIn(-40f, level.endX + 200f)
        c.timer = 1f + rnd.nextFloat() * 1.5f
    }

    private fun moveC(tx: Float, speed: Float, dt: Float): Boolean {
        val c = creature
        val dx = tx - c.x
        if (abs(dx) < 10f) { c.speedNow = 0f; return true }
        val step = sign(dx) * min(abs(dx), speed * dt)
        val nx = c.x + step
        for (z in level.safeZones) {
            if (nx > z[0] && nx < z[1] && !(c.x > z[0] && c.x < z[1])) { c.speedNow = 0f; c.facing = sign(dx); return true }
        }
        c.x = nx; c.facing = sign(dx); c.speedNow = speed
        c.anim += dt * speed / 34f
        c.stepAcc += abs(step)
        if (c.stepAcc > 120f) {
            c.stepAcc = 0f
            val d = abs(c.x - player.x)
            if (d < 1100f) audio.play("cstep", (1f - d / 1100f) * 0.9f)
        }
        return false
    }

    private fun updateCreature(dt: Float) {
        val c = creature
        if (c.state == Creature.DORMANT) return
        val p = player
        c.appear = min(1f, c.appear + dt * 0.8f)
        c.screechCd -= dt; c.growlCd -= dt
        val sp = level.speedMult * assist
        val inSafe = playerInSafe()
        val dx = p.x - c.x
        val dist = abs(dx)
        val facingP = sign(dx) == c.facing || dist < 60f
        var sightR = if (p.flashlight) 620f else 320f
        if (p.crouch || p.slideT > 0f) sightR *= 0.75f
        if (!facingP) sightR *= 0.45f
        val canSee = p.hidden == null && !inSafe && dist < sightR && abs(p.y - c.y) < 260f && c.appear > 0.5f
        if (canSee && c.state != Creature.CHECK_HIDE) {
            if (c.state != Creature.CHASE) {
                c.state = Creature.CHASE
                if (c.screechCd <= 0f) { audio.play("screech", 0.85f); c.screechCd = 6f; vibrate(90) }
            }
            c.lastKnownX = p.x; c.lostT = 0f
            c.seenLight = p.flashlight && dist > 300f
        }
        when (c.state) {
            Creature.CHASE -> {
                if (!canSee) c.lostT += dt
                val tx = if (canSee) p.x else c.lastKnownX
                val arrived = moveC(tx, 300f * sp, dt)
                if (c.lostT > 1.6f || (arrived && !canSee)) {
                    c.state = Creature.SEARCH; c.timer = 3f; c.lookT = 0f
                }
            }
            Creature.INVESTIGATE -> {
                if (moveC(c.targetX, (if (c.shortSearch) 270f else 235f) * sp, dt)) {
                    c.state = Creature.SEARCH; c.timer = if (c.shortSearch) 1.0f else 3.5f; c.lookT = 0f
                }
            }
            Creature.SEARCH -> {
                c.speedNow = 0f
                c.timer -= dt; c.lookT += dt
                if (c.lookT > 0.9f) { c.facing = -c.facing; c.lookT = 0f }
                if (c.timer <= 0f) {
                    val h = p.hidden
                    if (h != null && h.uses > level.learnThreshold && abs(h.x - c.x) < 750f) {
                        c.state = Creature.CHECK_HIDE; c.checkLocker = h; c.seenHide = false
                        audio.play("growl", 0.8f)
                    } else {
                        c.state = Creature.PATROL; pickPatrol()
                    }
                }
            }
            Creature.PATROL -> {
                if (moveC(c.targetX, 110f * sp, dt)) {
                    c.timer -= dt
                    if (c.timer <= 0f) pickPatrol()
                }
                if (c.growlCd <= 0f && dist < 900f) { audio.play("growl", 0.35f); c.growlCd = 7f + rnd.nextFloat() * 5f }
            }
            Creature.CHECK_HIDE -> {
                val l = c.checkLocker
                if (l == null) { c.state = Creature.SEARCH; c.timer = 2f }
                else if (moveC(l.x, 210f * sp, dt)) {
                    if (p.hidden === l) {
                        audio.play("locker", 1f)
                        die(if (c.seenHide) D.SEEN_HIDE else D.LEARNED); return
                    } else { c.state = Creature.SEARCH; c.timer = 2f; c.checkLocker = null }
                }
            }
        }
        val gy = if (c.state == Creature.CHASE && dist < 420f && p.hidden == null) p.y else groundAt(c.x)
        c.y += (gy - c.y) * min(1f, dt * 4f)
        if (p.hidden == null && !inSafe && dist < 46f && abs(p.y - c.y) < 140f && c.appear > 0.5f) {
            val cause = when {
                puzzleId >= 0 -> D.PUZZLE
                noise > 40f -> D.NOISE
                c.seenLight -> D.LIGHT
                else -> D.CAUGHT
            }
            die(cause)
        }
    }

    fun makeNoise(x: Float, amount: Float, radius: Float, fromPlayer: Boolean, bottle: Boolean = false) {
        var r = radius
        if (fromPlayer) {
            noise = min(100f, noise + amount)
            if (amount >= 10f) noiseFlash = 1f
            r *= 0.7f + noise / 100f * 0.8f
        }
        val c = creature
        if (c.state == Creature.DORMANT || r <= 0f) return
        if (abs(c.x - x) > r) return
        if (fromPlayer && playerInSafe()) return
        when (c.state) {
            Creature.CHASE -> {
                if (bottle && c.lostT > 0.2f) investigate(x, true)
                else if (fromPlayer) { c.lastKnownX = x; c.lostT = max(0f, c.lostT - 0.12f) }
            }
            Creature.CHECK_HIDE -> if (bottle) investigate(x, true)
            else -> investigate(x, bottle)
        }
    }

    private fun investigate(x: Float, bottle: Boolean) {
        val c = creature
        if (c.state != Creature.INVESTIGATE && c.growlCd <= 0f) { audio.play("growl", 0.55f); c.growlCd = 4f }
        c.state = Creature.INVESTIGATE
        c.targetX = x
        c.checkLocker = null
        c.shortSearch = bottle && bottlesThrown > 3
    }

    private fun throwBottle() {
        val p = player
        if (p.hidden != null) return
        if (p.bottles <= 0) { msg("No bottles. Look for them on the floor."); return }
        p.bottles--
        bottlesThrown++
        projs.add(Proj(p.x + p.facing * 20f, p.y - p.h * 0.75f, p.facing * 560f + p.vx * 0.3f, -500f))
        audio.play("whoosh", 0.7f)
    }

    private fun updateProjs(dt: Float) {
        val itr = projs.iterator()
        while (itr.hasNext()) {
            val b = itr.next()
            b.vy += 1700f * dt; b.x += b.vx * dt; b.y += b.vy * dt; b.rot += dt * 720f; b.life += dt
            var hit = b.y > 1000f || b.life > 3f
            if (!hit) for (s in level.solids) {
                if (!s.active) continue
                if (s.oneWay && b.vy < 0f) continue
                if (b.x > s.x && b.x < s.x + s.w && b.y > s.y && b.y < s.y + s.h) { hit = true; break }
            }
            if (hit) {
                itr.remove()
                audio.play("shatter", 0.9f)
                for (k in 0 until 12) parts.add(Particle(b.x, b.y - 4f, (rnd.nextFloat() - 0.5f) * 300f, -rnd.nextFloat() * 300f, 0.8f, 0xFFBFE6D8.toInt(), 3f))
                makeNoise(b.x, 0f, 1700f, false, true)
                if (bottlesThrown > 3 && !trickWarned) { trickWarned = true; toast("IT is growing used to your tricks. Bottles hold its attention less.") }
            }
        }
    }

    private fun updateParticles(dt: Float) {
        val itr = parts.iterator()
        while (itr.hasNext()) {
            val q = itr.next()
            q.t += dt; q.vy += 900f * dt; q.x += q.vx * dt; q.y += q.vy * dt
            if (q.t > q.life) itr.remove()
        }
    }

    private fun die(cause: Int) {
        if (state != S.PLAY) return
        state = S.DEAD; deadT = 0f; deathCause = cause
        deaths++; deathsAtCp++
        player.hidden = null
        puzzleId = -1
        audio.play("sting", 1f)
        if (cause <= D.LEARNED || cause == D.PUZZLE) audio.play("screech", 1f)
        vibrate(450); shake = 1f
        audio.muffled = false
    }

    fun deathTitle(): String = when (deathCause) {
        D.STEAM -> "SCALDED"
        D.SPARK -> "ELECTROCUTED"
        D.FALL, D.CRUMBLE -> "YOU FELL"
        else -> "IT FOUND YOU"
    }

    fun deathHint(): String = when (deathCause) {
        D.NOISE -> "It hunts by sound. Running, breaking things and hard landings are loud - crouch-walk when it is near and watch the NOISE meter."
        D.LIGHT -> "Your flashlight gave you away from far off. Switch it OFF (top right) to stay unseen in the dark."
        D.SEEN_HIDE -> "It saw you hide. Break its line of sight BEFORE you slip into a hiding spot."
        D.LEARNED -> "It learns. You used that hiding spot too often - claw marks show a compromised spot. Vary where you hide."
        D.STEAM -> "Steam vents pulse in a rhythm. The grate glows before it fires - wait for the hiss to stop, then pass."
        D.SPARK -> "The rail glows before it sparks. Take the ledge above, or cross while it is dark."
        D.FALL -> "Watch your footing in the dark. Wide gaps need a running jump."
        D.CRUMBLE -> "Cracked boards collapse if you linger. Keep moving across them - crouching is too slow."
        D.PUZZLE -> "It kept moving while you turned the valves, and every turn creaks. Lure it away with a bottle first."
        else -> "Break its line of sight, then hide - or throw a bottle away from you to lure it off your trail."
    }

    private fun completeLevel() {
        state = S.COMPLETE; completeT = 0f
        audio.play("door", 0.8f); audio.play("checkpoint", 0.8f)
        val next = level.index + 1
        if (next < Levels.COUNT) {
            prefs.edit().putBoolean("hasSave", true).putInt("lvl", next).putFloat("cp", -1f).putInt("bottles", player.bottles)
                .putInt("unlocked", max(unlocked(), next)).apply()
        } else {
            prefs.edit().putInt("lvl", Levels.COUNT - 1).putFloat("cp", -1f).putInt("unlocked", Levels.COUNT - 1).apply()
        }
    }

    // ------------------------------------------------------------------ interaction
    fun contextItem(): Item? {
        val p = player
        if (p.hidden != null) return p.hidden
        var best: Item? = null
        var bd = 64f
        for (it in level.items) {
            val ok = when (it.type) {
                IT.LOCKER -> true
                IT.SWITCH -> it.state == 0
                IT.PANEL -> !panelSolved(it.id)
                IT.NOTE -> true
                else -> false
            }
            if (!ok) continue
            val d = abs(it.x - p.x)
            if (d < bd && abs(it.y - p.y) < 90f) { bd = d; best = it }
        }
        return best
    }

    fun actLabel(): String {
        val it = contextItem() ?: return "ACT"
        return when (it.type) {
            IT.LOCKER -> if (player.hidden != null) "LEAVE" else "HIDE"
            IT.SWITCH -> "PULL"
            IT.PANEL -> "VALVES"
            IT.NOTE -> "READ"
            else -> "USE"
        }
    }

    private fun doAct() {
        val it = contextItem() ?: return
        when (it.type) {
            IT.LOCKER -> if (player.onGround || player.hidden != null) toggleHide(it)
            IT.SWITCH -> {
                it.state = 1; audio.play("switch"); openGate(it.id, true); makeNoise(it.x, 10f, 500f, true); vibrate(30)
                toast("Power restored. A gate rumbles open somewhere ahead.")
            }
            IT.PANEL -> { puzzleId = it.id; audio.play("click") }
            IT.NOTE -> { noteText = it.text; if (it.state == 0) { it.state = 1; notesFound++ }; audio.play("paper") }
        }
    }

    private fun toggleHide(l: Item) {
        val p = player
        val c = creature
        if (p.hidden != null) {
            p.hidden = null; audio.play("locker", 0.6f); makeNoise(p.x, 6f, 300f, true)
            return
        }
        p.hidden = l; p.vx = 0f; p.crouch = false; p.slideT = 0f; p.x = l.x; l.uses++
        audio.play("locker", 0.6f)
        val dist = abs(c.x - p.x)
        if (c.state == Creature.CHASE && dist < 480f && c.lostT < 0.4f) {
            c.state = Creature.CHECK_HIDE; c.checkLocker = l; c.seenHide = true
        } else if (l.uses > level.learnThreshold) {
            toast("Fresh claw marks... IT has searched this spot before.")
        }
    }

    fun panelSolved(id: Int): Boolean {
        val code = level.puzzles[id] ?: return true
        val st = level.puzzleState[id] ?: return true
        return code.contentEquals(st)
    }

    private fun rotateDial(i: Int) {
        val st = level.puzzleState[puzzleId] ?: return
        if (i !in st.indices) return
        st[i] = (st[i] + 1) % 4
        audio.play("creak", 0.7f)
        makeNoise(player.x, 7f, 420f, true)
        if (panelSolved(puzzleId)) {
            for (s in level.solids) if (s.kind == K.VDOOR && s.id == puzzleId) s.active = false
            audio.play("door"); vibrate(60)
            toast("The valves lock into place. The door grinds open.")
            makeNoise(player.x, 12f, 600f, true)
            puzzleId = -1
        }
    }

    // ------------------------------------------------------------------ layout queries for renderer
    fun menuEntries(): List<String> {
        val l = ArrayList<String>()
        if (hasSave()) l.add("CONTINUE")
        l.add("NEW GAME"); l.add("CHAPTERS"); l.add("SETTINGS")
        return l
    }
    fun menuRect(i: Int): FloatArray = floatArrayOf(70f, 300f + i * 78f, 450f, 300f + i * 78f + 62f)
    fun chapterRect(i: Int): FloatArray {
        val cw = (vw - 140f - 4 * 20f) / 5f
        val x = 70f + i * (cw + 20f)
        return floatArrayOf(x, 190f, x + cw, 520f)
    }
    fun backRect(): FloatArray = floatArrayOf(70f, vh - 120f, 300f, vh - 58f)
    fun sliderRect(i: Int): FloatArray = floatArrayOf(vw / 2f - 260f, 250f + i * 110f, vw / 2f + 260f, 290f + i * 110f)
    fun vibRect(): FloatArray = floatArrayOf(vw / 2f - 260f, 470f, vw / 2f + 260f, 530f)
    fun pauseRect(i: Int): FloatArray = floatArrayOf(vw / 2f - 230f, 220f + i * 82f, vw / 2f + 230f, 220f + i * 82f + 64f)
    val pauseItems = arrayOf("RESUME", "RESTART FROM CHECKPOINT", "SETTINGS", "MAIN MENU")
    fun dialPos(i: Int): FloatArray = floatArrayOf(vw / 2f + (i - 1.5f) * 150f, vh / 2f + 10f)
    fun puzzleCloseRect(): FloatArray = floatArrayOf(vw / 2f - 100f, vh / 2f + 125f, vw / 2f + 100f, vh / 2f + 180f)

    private fun inR(r: FloatArray, x: Float, y: Float) = x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]
    private fun hit(b: Btn, x: Float, y: Float, m: Float = 1f) = hypot(x - b.x, y - b.y) < b.r * m

    // ------------------------------------------------------------------ input
    fun onTouch(e: MotionEvent) {
        val idx = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> pointerDown(e.getPointerId(idx), e.getX(idx) / scale, e.getY(idx) / scale)
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) pointerMove(e.getPointerId(i), e.getX(i) / scale, e.getY(i) / scale)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> pointerUp(e.getPointerId(idx))
            MotionEvent.ACTION_CANCEL -> { joyId = -1; joyX = 0f; pressed.clear(); sliderId = -1 }
        }
    }

    private fun pointerDown(id: Int, x: Float, y: Float) {
        when (state) {
            S.MENU -> {
                val entries = menuEntries()
                for (i in entries.indices) if (inR(menuRect(i), x, y)) {
                    audio.play("click")
                    when (entries[i]) {
                        "CONTINUE" -> continueGame()
                        "NEW GAME" -> startLevel(0)
                        "CHAPTERS" -> state = S.CHAPTERS
                        "SETTINGS" -> { prevState = S.MENU; state = S.SETTINGS }
                    }
                    return
                }
            }
            S.CHAPTERS -> {
                if (inR(backRect(), x, y)) { audio.play("click"); state = S.MENU; return }
                for (i in 0 until Levels.COUNT) if (inR(chapterRect(i), x, y)) {
                    if (i <= unlocked()) { audio.play("click"); startLevel(i) } else audio.play("locker", 0.4f)
                    return
                }
            }
            S.SETTINGS -> {
                if (inR(backRect(), x, y)) { audio.play("click"); saveSettings(); state = prevState; return }
                for (i in 0..1) {
                    val r = sliderRect(i)
                    if (x >= r[0] - 30f && x <= r[2] + 30f && y >= r[1] - 25f && y <= r[3] + 25f) {
                        sliderId = id; sliderWhich = i; setSlider(x); return
                    }
                }
                if (inR(vibRect(), x, y)) { vibOn = !vibOn; audio.play("click"); vibrate(60) }
            }
            S.PAUSE -> {
                for (i in pauseItems.indices) if (inR(pauseRect(i), x, y)) {
                    audio.play("click")
                    when (i) {
                        0 -> state = S.PLAY
                        1 -> respawn()
                        2 -> { prevState = S.PAUSE; state = S.SETTINGS }
                        3 -> startMenu()
                    }
                    return
                }
            }
            S.DEAD -> if (deadT > 1.1f) respawn()
            S.COMPLETE -> if (completeT > 1.5f) {
                val next = level.index + 1
                if (next < Levels.COUNT) startLevel(next, -1f, player.bottles) else { state = S.ENDING; endingT = 0f }
            }
            S.ENDING -> if (endingT > 5f) startMenu()
            S.PLAY -> playDown(id, x, y)
        }
    }

    private fun setSlider(x: Float) {
        val r = sliderRect(sliderWhich)
        val v = ((x - r[0]) / (r[2] - r[0])).coerceIn(0f, 1f)
        if (sliderWhich == 0) sfxVol = v else musicVol = v
    }

    private fun playDown(id: Int, x: Float, y: Float) {
        if (noteText != null) { noteText = null; return }
        if (puzzleId >= 0) {
            for (i in 0 until 4) { val d = dialPos(i); if (hypot(x - d[0], y - d[1]) < 66f) { rotateDial(i); return } }
            if (inR(puzzleCloseRect(), x, y) || hit(btnAct, x, y, 1.2f)) { puzzleId = -1; audio.play("click") }
            return
        }
        if (hit(btnPause, x, y, 1.3f)) { state = S.PAUSE; audio.play("click"); joyId = -1; joyX = 0f; return }
        if (hit(btnLight, x, y, 1.3f)) {
            player.flashlight = !player.flashlight; audio.play("click")
            return
        }
        for (b in actionBtns) if (hit(b, x, y, 1.22f)) { pressed[id] = b.id; press(b.id); return }
        if (x < vw * 0.5f && joyId == -1) { joyId = id; joyBaseX = x; joyBaseY = y; joyX = 0f }
    }

    private fun press(b: Int) {
        val p = player
        when (b) {
            0 -> if (p.hidden == null) p.jumpBuf = 0.15f
            1 -> if (p.hidden == null && p.onGround && p.slideT <= 0f) {
                p.slideT = 0.6f; p.crouch = false; audio.play("slide", 0.7f); makeNoise(p.x, 9f, 420f, true)
            }
            2 -> if (p.hidden == null) { if (p.crouch) { if (canStand()) p.crouch = false } else p.crouch = true }
            3 -> throwBottle()
            4 -> doAct()
        }
    }

    private fun pointerMove(id: Int, x: Float, y: Float) {
        if (state == S.SETTINGS && id == sliderId) { setSlider(x); return }
        if (state == S.PLAY && id == joyId) {
            var dx = x - joyBaseX
            if (abs(dx) > 100f) { joyBaseX = x - sign(dx) * 100f; dx = x - joyBaseX }
            joyX = dx / 100f
            joyBaseY += (y - joyBaseY) * 0.1f
        }
    }

    private fun pointerUp(id: Int) {
        if (id == joyId) { joyId = -1; joyX = 0f }
        if (id == sliderId) { sliderId = -1; saveSettings() }
        pressed.remove(id)
    }

    fun onBack(): Boolean {
        when (state) {
            S.PLAY -> { if (noteText != null) noteText = null else if (puzzleId >= 0) puzzleId = -1 else state = S.PAUSE }
            S.PAUSE -> state = S.PLAY
            S.SETTINGS -> { saveSettings(); state = prevState }
            S.CHAPTERS -> state = S.MENU
            S.DEAD -> if (deadT > 0.5f) respawn()
            S.COMPLETE, S.ENDING -> { }
            else -> return false
        }
        return true
    }

    fun onAppPause() {
        if (state == S.PLAY) state = S.PAUSE
        joyId = -1; joyX = 0f; pressed.clear()
    }
}
