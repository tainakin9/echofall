package com.tainakin.echofall

object K {
    const val FLOOR = 0; const val CRATE = 1; const val PIPE = 2; const val WALL = 3; const val PLATFORM = 4
    const val DOOR = 5; const val GATE = 6; const val VDOOR = 7; const val CRUMBLE = 8
}

class Solid(val kind: Int, val x: Float, val y: Float, val w: Float, val h: Float, val id: Int = 0) {
    var active = true
    var openAnim = 0f
    var crumbleT = -1f
    var fallY = 0f
    val oneWay: Boolean get() = kind == K.PLATFORM || kind == K.CRUMBLE
    val isDoor: Boolean get() = kind == K.DOOR || kind == K.GATE || kind == K.VDOOR
}

object IT {
    const val LOCKER = 0; const val BOTTLE = 1; const val KEY = 2; const val SWITCH = 3; const val PANEL = 4
    const val NOTE = 5; const val GLYPH = 6; const val CHECKPOINT = 7; const val EXIT = 8; const val CANS = 9
    const val LAMP = 10; const val SCARE = 11
}

class Item(val type: Int, val x: Float, val y: Float, val id: Int = 0, val text: String = "") {
    var taken = false
    var state = 0
    var uses = 0
    var t = 0f
}

object HZ { const val STEAM = 0; const val SPARK = 1; const val BRANCHES = 2 }

class Hazard(
    val type: Int, val x: Float, val y: Float, val w: Float, val h: Float,
    val period: Float = 3f, val onTime: Float = 1f, val offset: Float = 0f
) {
    var wasOn = false
    fun phase(t: Float): Float = ((t + offset) % period + period) % period
    fun active(t: Float): Boolean = type != HZ.BRANCHES && phase(t) < onTime
    fun warning(t: Float): Boolean = type != HZ.BRANCHES && phase(t) > period - 0.7f
}

class Trigger(val x: Float, val spawnX: Float, val state: Int) { var fired = false }

class Proj(var x: Float, var y: Float, var vx: Float, var vy: Float) { var life = 0f; var rot = 0f }

class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, val life: Float, val color: Int, val size: Float) { var t = 0f }

class Player {
    var x = 0f; var y = 600f; var vx = 0f; var vy = 0f; var facing = 1f
    var onGround = false; var crouch = false; var slideT = 0f
    var hidden: Item? = null
    var anim = 0f; var stepAcc = 0f; var coyote = 0f; var jumpBuf = 0f
    var bottles = 0
    val keys = HashSet<Int>()
    var flashlight = true
    var maxX = 0f
    var standingOn: Solid? = null
    var crumbleFall = 0f
    val h: Float get() = if (crouch || slideT > 0f) 55f else 110f

    fun reset(px: Float) {
        x = px; y = 600f; vx = 0f; vy = 0f; facing = 1f; onGround = false
        crouch = false; slideT = 0f; hidden = null; jumpBuf = 0f; crumbleFall = 0f
    }
}

class Creature {
    companion object {
        const val DORMANT = 0; const val PATROL = 1; const val INVESTIGATE = 2
        const val CHASE = 3; const val SEARCH = 4; const val CHECK_HIDE = 5
    }
    var x = 0f; var y = 600f; var state = DORMANT
    var targetX = 0f; var timer = 0f; var lookT = 0f
    var facing = -1f; var anim = 0f; var lostT = 0f; var lastKnownX = 0f
    var checkLocker: Item? = null; var seenHide = false
    var screechCd = 0f; var growlCd = 0f; var appear = 0f; var seenLight = false
    var shortSearch = false; var speedNow = 0f; var stepAcc = 0f
}
