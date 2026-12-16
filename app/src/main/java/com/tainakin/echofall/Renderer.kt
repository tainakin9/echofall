package com.tainakin.echofall

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class Renderer(private val g: Game) {
    private fun C(v: Long): Int = v.toInt()
    private fun col(c: Int, a: Int): Int = (c and 0xFFFFFF) or (a.coerceIn(0, 255) shl 24)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); color = Color.WHITE }
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) }
    private val erase = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val screenP = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val bmpP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val cone = Path()
    private val rect = RectF()
    private val unitLight = RadialGradient(0f, 0f, 1f, intArrayOf(C(0xFF000000), C(0xB0000000), 0), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    private val warm = HashMap<Int, Shader>()
    private val fog: Bitmap
    private var sky: Shader? = null
    private var skyKey = -1
    private var vig: Shader? = null
    private var redVig: Shader? = null
    private var vigW = -1f
    private var shX = 0f
    private var shY = 0f
    private val keyCols = intArrayOf(C(0xFFFFFFFF), C(0xFFE8402C), C(0xFF52D27C), C(0xFF52A8FF), C(0xFFFFD040))
    private val G = 600f

    class Pal(val top: Int, val bot: Int, val far: Int, val mid: Int, val wall: Int, val floor: Int, val floorTop: Int, val fog: Int, val dark: Int, val lamp: Int)

    private val pals = arrayOf(
        Pal(C(0xFF0B1416), C(0xFF1E2E30), C(0xFF152224), C(0xFF0D1719), C(0xFF1A2628), C(0xFF0C1213), C(0xFF3C4C4C), C(0xFF8AA8A8), C(0xFF020607), C(0xFFCFEFE6)),
        Pal(C(0xFF050A0C), C(0xFF15211F), C(0xFF0F1A19), C(0xFF070E0D), C(0xFF101815), C(0xFF0A0F0C), C(0xFF2A3A30), C(0xFF9AB0AE), C(0xFF010303), C(0xFFFFB45A)),
        Pal(C(0xFF0A0C0E), C(0xFF1C2023), C(0xFF171B1E), C(0xFF0D1012), C(0xFF1E2427), C(0xFF0E1012), C(0xFF5A5A40), C(0xFF808A90), C(0xFF020203), C(0xFFFFB066)),
        Pal(C(0xFF0E0B0A), C(0xFF241D1A), C(0xFF1C1614), C(0xFF110D0C), C(0xFF261F1B), C(0xFF140F0C), C(0xFF4A3A2E), C(0xFF8C8A86), C(0xFF030202), C(0xFFFFC27A)),
        Pal(C(0xFF061012), C(0xFF10272A), C(0xFF0C1C1E), C(0xFF081315), C(0xFF112426), C(0xFF0A1213), C(0xFF2F5555), C(0xFF6A9A9A), C(0xFF010405), C(0xFFFF4A3A))
    )

    init {
        val a = 0.36f
        val tilt = 0.10f
        cone.moveTo(0f, 0f)
        val n = 14
        for (i in 0..n) {
            val ang = -a + 2 * a * i / n + tilt
            cone.lineTo(cos(ang), sin(ang))
        }
        cone.close()
        fog = makeFog()
    }

    private fun makeFog(): Bitmap {
        val b = Bitmap.createBitmap(512, 192, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = java.util.Random(3)
        repeat(48) {
            val x = r.nextFloat() * 512f
            val y = 50f + r.nextFloat() * 110f
            val rad = 30f + r.nextFloat() * 70f
            for (ox in floatArrayOf(-512f, 0f, 512f)) {
                if (x + ox + rad < 0f || x + ox - rad > 512f) continue
                p.shader = RadialGradient(x + ox, y, rad, 0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawCircle(x + ox, y, rad, p)
            }
        }
        return b
    }

    private fun hash(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
    }

    private fun warmShader(color: Int): Shader = warm.getOrPut(color) {
        RadialGradient(0f, 0f, 1f, intArrayOf(col(color, 150), col(color, 55), col(color, 0)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
    }

    // =================================================================== entry
    fun draw(c: Canvas) {
        c.drawColor(Color.BLACK)
        c.save()
        c.scale(g.scale, g.scale)
        if (g.state == S.ENDING) drawEnding(c)
        else {
            drawScene(c)
            when (g.state) {
                S.MENU -> drawMenu(c)
                S.CHAPTERS -> drawChapters(c)
                S.SETTINGS -> drawSettings(c)
                S.PLAY -> drawHud(c)
                S.PAUSE -> { drawHud(c); drawPause(c) }
                S.DEAD -> drawDead(c)
                S.COMPLETE -> drawComplete(c)
            }
        }
        c.restore()
    }

    // =================================================================== scene
    private fun drawScene(c: Canvas) {
        val lv = g.level
        val th = lv.theme
        val pal = pals[th]
        shX = if (g.shake > 0f) (g.rnd.nextFloat() - 0.5f) * g.shake * 18f else 0f
        shY = if (g.shake > 0f) (g.rnd.nextFloat() - 0.5f) * g.shake * 12f else 0f
        val sx = g.camX + shX
        val sy = g.camY + shY
        if (skyKey != th) { sky = LinearGradient(0f, 0f, 0f, g.vh, pal.top, pal.bot, Shader.TileMode.CLAMP); skyKey = th }
        fill.shader = sky
        c.drawRect(0f, 0f, g.vw, g.vh, fill)
        fill.shader = null
        drawFar(c, th, pal, sx, sy)
        drawFog(c, sx * 0.4f + g.realT * 10f, 260f - sy * 0.4f, 320f, 90, pal.fog)
        drawMid(c, th, pal, sx, sy)
        if (g.scareT > 0f) drawScareSilhouette(c, sy)
        drawFog(c, sx * 0.7f + g.realT * 18f, 330f - sy * 0.7f, 300f, 110, pal.fog)

        c.save()
        c.translate(-sx, -sy)
        val l = sx - 120f
        val r = sx + g.vw + 120f
        drawCeiling(c, th, pal, l, r)
        for (z in lv.safeZones) if (z[1] > l && z[0] < r) {
            fill.shader = LinearGradient(0f, G - 220f, 0f, G, 0x00FFB347, 0x30FFB347, Shader.TileMode.CLAMP)
            c.drawRect(z[0], G - 220f, z[1], G, fill)
            fill.shader = null
        }
        for (it in lv.items) if (it.x > l - 100f && it.x < r + 100f) drawItemBack(c, it, th, pal)
        for (s in lv.solids) if (s.x + s.w > l && s.x < r) drawSolid(c, s, th, pal, l, r)
        for (h in lv.hazards) if (h.x + h.w > l && h.x < r) drawHazard(c, h, th)
        for (it in lv.items) if (!it.taken && it.x > l && it.x < r) drawItemFront(c, it)
        drawCreature(c, g.creature, false)
        drawPlayer(c, g.player)
        for (b in g.projs) {
            c.save(); c.translate(b.x, b.y); c.rotate(b.rot)
            fill.color = C(0xFF5E8A70); c.drawRoundRect(-4f, -11f, 4f, 9f, 3f, 3f, fill)
            fill.color = C(0xFF3E5E4C); c.drawRect(-2f, -16f, 2f, -10f, fill)
            c.restore()
        }
        for (q in g.parts) {
            fill.color = col(q.color, (255 * (1f - q.t / q.life)).toInt())
            c.drawRect(q.x - q.size / 2, q.y - q.size / 2, q.x + q.size / 2, q.y + q.size / 2, fill)
        }
        c.restore()

        drawFog(c, sx * 1.15f + g.realT * 30f, 440f - sy, 240f, 70, pal.fog)
        drawLighting(c, lv, pal, sx, sy)

        c.save()
        c.translate(-sx, -sy)
        drawCreature(c, g.creature, true)
        drawGlows(c, lv, th, l, r)
        c.restore()

        if (vigW != g.vw) {
            vig = RadialGradient(g.vw / 2f, g.vh / 2f, g.vw * 0.72f, intArrayOf(0, 0, C(0xD0000000)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            redVig = RadialGradient(g.vw / 2f, g.vh / 2f, g.vw * 0.7f, intArrayOf(0, 0, C(0xFFB01010)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            vigW = g.vw
        }
        fill.shader = vig
        c.drawRect(0f, 0f, g.vw, g.vh, fill)
        val inten = if (g.state == S.PLAY || g.state == S.PAUSE) g.intensity else 0f
        if (inten > 0.25f) {
            fill.shader = redVig
            fill.alpha = (inten * 90f * (0.6f + 0.4f * sin(g.realT * 8f))).toInt().coerceIn(0, 255)
            c.drawRect(0f, 0f, g.vw, g.vh, fill)
            fill.alpha = 255
        }
        fill.shader = null
        if (g.flashT > 0f) { fill.color = col(C(0xFFDDE8F0), (g.flashT * 70f).toInt()); c.drawRect(0f, 0f, g.vw, g.vh, fill) }
        // film grain
        fill.color = 0x10FFFFFF
        for (k in 0 until 40) {
            val gx = g.rnd.nextFloat() * g.vw
            val gy = g.rnd.nextFloat() * g.vh
            c.drawRect(gx, gy, gx + 2f, gy + 2f, fill)
        }
    }

    private fun drawFog(c: Canvas, offset: Float, y: Float, h: Float, alpha: Int, color: Int) {
        bmpP.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        bmpP.alpha = alpha
        val tw = 1000f
        var x = -(((offset % tw) + tw) % tw)
        while (x < g.vw) {
            rect.set(x, y, x + tw, y + h)
            c.drawBitmap(fog, null, rect, bmpP)
            x += tw
        }
        bmpP.colorFilter = null
        bmpP.alpha = 255
    }

    // ---------------------------------------------------------------- parallax
    private fun drawFar(c: Canvas, th: Int, pal: Pal, sx: Float, sy: Float) {
        val f = 0.3f
        val off = sx * f
        val base = G - sy * f
        val tw = 260f
        val first = floor(off / tw).toInt() - 1
        val count = (g.vw / tw).toInt() + 3
        fill.color = pal.far
        if (th == 2) { fill.color = pal.far; c.drawRect(0f, base - 470f, g.vw, base + 40f, fill) }
        if (th == 3) { fill.color = pal.far; c.drawRect(0f, base - 520f, g.vw, base + 40f, fill) }
        for (i in first until first + count) {
            val x = i * tw - off
            val h = hash(i)
            when (th) {
                0 -> {
                    fill.color = pal.far
                    val w = 90f + h * 60f
                    val tH = 220f + h * 160f
                    c.drawRoundRect(x + 20f, base - tH, x + 20f + w, base + 40f, 30f, 30f, fill)
                    c.drawRect(x, base - 330f - h * 40f, x + tw, base - 316f - h * 40f, fill)
                    c.drawRect(x + tw * 0.7f, -300f, x + tw * 0.7f + 9f, base, fill)
                    if (h > 0.6f) { fill.color = col(pal.lamp, 25); c.drawRect(x + 40f, base - tH + 30f, x + 60f, base - tH + 44f, fill) }
                }
                1 -> {
                    fill.color = pal.far
                    for (k in 0 until 3) {
                        val hx = x + hash(i * 7 + k) * tw
                        val w = 8f + hash(i * 13 + k) * 16f
                        c.drawRect(hx, -200f, hx + w, base + 50f, fill)
                    }
                }
                2 -> {
                    stroke.color = col(Color.BLACK, 60); stroke.strokeWidth = 1f
                    var yy = base - 460f
                    while (yy < base) { c.drawLine(x, yy, x + tw, yy, stroke); yy += 36f }
                    var xx = x
                    while (xx < x + tw) { c.drawLine(xx, base - 470f, xx, base, stroke); xx += 36f }
                    if (h > 0.55f) {
                        fill.color = C(0xFF2A2E2C); c.drawRect(x + 40f, base - 330f, x + 170f, base - 160f, fill)
                        fill.color = col(C(0xFF6A3A30), 120); c.drawRect(x + 50f, base - 320f, x + 160f, base - 250f, fill)
                    } else if (h < 0.2f) {
                        fill.color = C(0xFF050606); c.drawRoundRect(x + 30f, base - 260f, x + 230f, base + 40f, 90f, 90f, fill)
                    }
                    if (i % 4 == 0) {
                        fill.color = C(0xFF1B3A44); c.drawRect(x + 60f, base - 420f, x + 200f, base - 380f, fill)
                        txt.textSize = 22f; txt.color = C(0xFFB8C8C8); c.drawText("LINE 9", x + 88f, base - 392f, txt)
                    }
                }
                3 -> {
                    stroke.color = col(Color.BLACK, 40); stroke.strokeWidth = 6f
                    var xx = x
                    while (xx < x + tw) { c.drawLine(xx, base - 520f, xx, base, stroke); xx += 26f }
                    if (h > 0.5f) {
                        val wx = x + 80f
                        fill.color = C(0xFF0A1218); c.drawRect(wx, base - 380f, wx + 80f, base - 250f, fill)
                        if (g.flashT > 0f) { fill.color = col(C(0xFFB8C8E0), (g.flashT * 200).toInt()); c.drawRect(wx, base - 380f, wx + 80f, base - 250f, fill) }
                        stroke.color = col(C(0xFF8090A0), 50); stroke.strokeWidth = 1f
                        for (k in 0 until 6) {
                            val ry = ((g.realT * 300f + k * 37f + i * 11f) % 130f)
                            val rx = wx + 8f + k * 13f
                            c.drawLine(rx, base - 380f + ry, rx - 3f, base - 380f + min(130f, ry + 14f), stroke)
                        }
                        stroke.color = C(0xFF2A211C); stroke.strokeWidth = 5f
                        c.drawRect(wx, base - 380f, wx + 80f, base - 250f, stroke)
                        c.drawLine(wx + 40f, base - 380f, wx + 40f, base - 250f, stroke)
                    } else if (h < 0.25f) {
                        fill.color = C(0xFF15100E); c.drawRect(x + 60f, base - 300f, x + 110f, base - 230f, fill)
                    }
                }
                4 -> {
                    if (h > 0.35f) {
                        val tx = x + 60f
                        fill.color = col(C(0xFF2A7A7A), 40); c.drawRoundRect(tx, base - 330f, tx + 110f, base - 20f, 50f, 50f, fill)
                        stroke.color = col(C(0xFF5AAAAA), 70); stroke.strokeWidth = 3f
                        c.drawRoundRect(tx, base - 330f, tx + 110f, base - 20f, 50f, 50f, stroke)
                        fill.color = col(C(0xFF040A0A), 200)
                        val bob = sin(g.realT * 0.7f + i) * 6f
                        c.drawOval(tx + 35f, base - 250f + bob, tx + 75f, base - 120f + bob, fill)
                        c.drawCircle(tx + 55f, base - 265f + bob, 14f, fill)
                        fill.color = col(C(0xFF8ADADA), 60)
                        for (k in 0 until 3) {
                            val by = (g.realT * 40f + k * 50f + i * 20f) % 280f
                            c.drawCircle(tx + 30f + k * 22f, base - 40f - by, 3f, fill)
                        }
                    }
                    fill.color = pal.far
                    c.drawRect(x, base - 400f, x + tw, base - 386f, fill)
                }
            }
        }
    }

    private fun drawMid(c: Canvas, th: Int, pal: Pal, sx: Float, sy: Float) {
        val f = 0.62f
        val off = sx * f
        val base = G - sy * f
        val tw = 420f
        val first = floor(off / tw).toInt() - 1
        val count = (g.vw / tw).toInt() + 3
        for (i in first until first + count) {
            val x = i * tw - off
            val h = hash(i + 991)
            fill.color = pal.mid
            stroke.color = pal.mid
            when (th) {
                0 -> {
                    c.drawRect(x + 100f, -300f, x + 136f, base + 40f, fill)
                    stroke.strokeWidth = 8f
                    c.drawLine(x + 136f, base - 200f, x + 260f, base - 80f, stroke)
                    stroke.strokeWidth = 2f
                    if (h > 0.4f) c.drawLine(x + 300f, -300f, x + 300f + sin(g.realT + i) * 4f, base - 260f - h * 100f, stroke)
                }
                1 -> {
                    val w = 26f + h * 30f
                    val tx = x + h * 200f
                    c.drawRect(tx, -300f, tx + w, base + 40f, fill)
                    stroke.strokeWidth = 7f
                    c.drawLine(tx + w / 2, base - 300f, tx + w / 2 + 120f, base - 380f - h * 60f, stroke)
                    c.drawLine(tx + w / 2, base - 200f, tx - 90f, base - 260f, stroke)
                    stroke.strokeWidth = 3f
                    c.drawLine(tx + w / 2 + 60f, base - 340f, tx + w / 2 + 100f, base - 300f, stroke)
                    c.drawOval(x + 220f, base - 50f, x + 380f, base + 30f, fill)
                }
                2 -> {
                    c.drawRect(x + 150f, -300f, x + 205f, base + 40f, fill)
                    c.drawRect(x + 140f, base - 440f, x + 215f, base - 420f, fill)
                    if (h > 0.5f) { fill.color = C(0xFF2C2A22); c.drawRect(x + 158f, base - 260f, x + 197f, base - 230f, fill) }
                }
                3 -> {
                    if (h > 0.5f) {
                        c.drawRect(x + 60f, base - 230f, x + 180f, base + 20f, fill)
                        fill.color = col(Color.BLACK, 90); c.drawRect(x + 75f, base - 215f, x + 165f, base - 120f, fill)
                    } else {
                        stroke.strokeWidth = 10f; c.drawRect(x + 100f, base - 260f, x + 200f, base, stroke)
                    }
                }
                4 -> {
                    stroke.strokeWidth = 5f
                    path.reset(); path.moveTo(x, base - 420f); path.quadTo(x + tw / 2, base - 300f - h * 120f, x + tw, base - 420f)
                    c.drawPath(path, stroke)
                    c.drawRect(x + 200f, -300f, x + 222f, base + 40f, fill)
                }
            }
        }
    }

    private fun drawScareSilhouette(c: Canvas, sy: Float) {
        val t = 2.2f - g.scareT
        val a = (min(1f, g.scareT) * 160).toInt()
        val x = g.vw * 0.78f - t * 90f
        val y = G - sy * 0.62f - 10f
        c.save(); c.translate(x, y); c.scale(-0.6f, 0.6f)
        fill.color = col(C(0xFF030505), a)
        c.drawRect(-6f, -200f, 6f, -120f, fill)
        c.drawOval(-12f, -240f, 12f, -195f, fill)
        stroke.color = col(C(0xFF030505), a); stroke.strokeWidth = 6f
        val s = sin(t * 5f) * 30f
        c.drawLine(0f, -120f, s, 0f, stroke); c.drawLine(0f, -120f, -s, 0f, stroke)
        c.drawLine(0f, -195f, 30f, -90f, stroke); c.drawLine(0f, -195f, -20f, -85f, stroke)
        stroke.color = col(C(0xFFFF3A2A), a); stroke.strokeWidth = 2f
        c.drawLine(-2f, -230f, 3f, -215f, stroke); c.drawLine(0f, -180f, -3f, -150f, stroke)
        c.restore()
    }

    private fun drawCeiling(c: Canvas, th: Int, pal: Pal, l: Float, r: Float) {
        if (th == 1) return
        fill.color = pal.wall
        c.drawRect(l, -800f, r, 40f, fill)
        fill.color = col(Color.BLACK, 120)
        c.drawRect(l, 34f, r, 46f, fill)
        if (th == 0 || th == 4) {
            fill.color = C(0xFF223032)
            c.drawRect(l, 52f, r, 66f, fill)
        }
        fill.color = col(pal.floorTop, 40)
        c.drawRect(l, G - 14f, r, G, fill)
    }

    // ---------------------------------------------------------------- world objects
    private fun drawSolid(c: Canvas, s: Solid, th: Int, pal: Pal, l: Float, r: Float) {
        when (s.kind) {
            K.FLOOR -> {
                fill.color = pal.floor
                c.drawRect(s.x, s.y, s.x + s.w, s.y + 800f, fill)
                fill.color = pal.floorTop
                c.drawRect(s.x, s.y, s.x + s.w, s.y + 4f, fill)
                stroke.color = col(pal.floorTop, 60); stroke.strokeWidth = 1.5f
                var xx = floor(max(s.x, l) / 80f) * 80f
                val end = min(s.x + s.w, r)
                while (xx < end) {
                    if (xx > s.x) {
                        if (th == 1) {
                            stroke.color = col(C(0xFF2E4434), 160)
                            val hh = hash(xx.toInt())
                            c.drawLine(xx, s.y, xx - 4f, s.y - 8f - hh * 10f, stroke)
                            c.drawLine(xx + 6f, s.y, xx + 9f, s.y - 6f - hh * 8f, stroke)
                        } else c.drawLine(xx, s.y + 4f, xx, s.y + 40f, stroke)
                    }
                    xx += 80f
                }
                if (th == 2) { fill.color = C(0xFF8A7A30); c.drawRect(max(s.x, l), s.y + 8f, min(s.x + s.w, r), s.y + 13f, fill) }
            }
            K.CRATE -> {
                when (th) {
                    1 -> {
                        fill.color = C(0xFF1E2421); c.drawRoundRect(s.x, s.y, s.x + s.w, s.y + s.h + 6f, 26f, 22f, fill)
                        fill.color = C(0xFF2C3530); c.drawRoundRect(s.x + 6f, s.y + 3f, s.x + s.w * 0.6f, s.y + 14f, 8f, 8f, fill)
                    }
                    3 -> {
                        fill.color = C(0xFF2A1E16); c.drawRect(s.x, s.y, s.x + s.w, s.y + 10f, fill)
                        c.drawRect(s.x + 6f, s.y + 10f, s.x + 14f, s.y + s.h, fill)
                        c.drawRect(s.x + s.w - 14f, s.y + 10f, s.x + s.w - 6f, s.y + s.h, fill)
                        fill.color = col(C(0xFF4A3A2E), 120); c.drawRect(s.x, s.y, s.x + s.w, s.y + 3f, fill)
                    }
                    else -> {
                        fill.color = if (th == 4) C(0xFF1D2E30) else C(0xFF263133)
                        c.drawRect(s.x, s.y, s.x + s.w, s.y + s.h, fill)
                        stroke.color = C(0xFF3A4848); stroke.strokeWidth = 3f
                        c.drawRect(s.x + 3f, s.y + 3f, s.x + s.w - 3f, s.y + s.h - 3f, stroke)
                        c.drawLine(s.x + 3f, s.y + 3f, s.x + s.w - 3f, s.y + s.h - 3f, stroke)
                        c.drawLine(s.x + s.w - 3f, s.y + 3f, s.x + 3f, s.y + s.h - 3f, stroke)
                    }
                }
            }
            K.PIPE -> {
                val bot = s.y + s.h
                if (th == 1) {
                    fill.color = C(0xFF1A1612)
                    c.drawRoundRect(s.x - 30f, bot - 46f, s.x + s.w + 30f, bot, 22f, 22f, fill)
                    stroke.color = C(0xFF14110E); stroke.strokeWidth = 5f
                    c.drawLine(s.x + 20f, bot - 40f, s.x - 10f, bot - 140f, stroke)
                    c.drawLine(s.x + s.w - 30f, bot - 40f, s.x + s.w + 20f, bot - 160f, stroke)
                    stroke.strokeWidth = 1.5f; stroke.color = C(0xFF223026)
                    for (k in 0 until 5) c.drawLine(s.x + k * s.w / 5f + 10f, bot, s.x + k * s.w / 5f + 14f, bot + 22f + hash(k + s.x.toInt()) * 14f, stroke)
                } else {
                    fill.color = pal.wall
                    c.drawRect(s.x, -800f, s.x + s.w, bot - 46f, fill)
                    fill.color = if (th == 3) C(0xFF2C2119) else C(0xFF2C393B)
                    c.drawRect(s.x - 16f, bot - 46f, s.x + s.w + 16f, bot, fill)
                    fill.color = col(Color.WHITE, 22)
                    c.drawRect(s.x - 16f, bot - 42f, s.x + s.w + 16f, bot - 36f, fill)
                    fill.color = col(Color.BLACK, 120)
                    c.drawRect(s.x - 16f, bot - 8f, s.x + s.w + 16f, bot, fill)
                    fill.color = C(0xFF4A5858)
                    var xx = s.x
                    while (xx <= s.x + s.w) { c.drawCircle(xx, bot - 23f, 3f, fill); xx += 40f }
                    if (th != 3) { fill.color = C(0xFF8A6A20); c.drawRect(s.x + s.w / 2 - 30f, bot - 30f, s.x + s.w / 2 + 30f, bot - 16f, fill) }
                }
            }
            K.WALL -> { fill.color = C(0xFF050808); c.drawRect(s.x, s.y, s.x + s.w, s.y + s.h, fill) }
            K.PLATFORM -> {
                if (th == 1) {
                    fill.color = C(0xFF1E2421); c.drawRoundRect(s.x, s.y, s.x + s.w, s.y + 26f, 12f, 12f, fill)
                    fill.color = C(0xFF2E3A32); c.drawRect(s.x + 6f, s.y, s.x + s.w - 6f, s.y + 4f, fill)
                    stroke.color = C(0xFF141A16); stroke.strokeWidth = 6f
                    c.drawLine(s.x + 20f, s.y + 20f, s.x + 30f, G, stroke); c.drawLine(s.x + s.w - 20f, s.y + 20f, s.x + s.w - 34f, G, stroke)
                } else {
                    stroke.color = C(0xFF1C2628); stroke.strokeWidth = 4f
                    var xx = s.x + 20f
                    while (xx < s.x + s.w) { c.drawLine(xx, s.y + 18f, xx, G, stroke); xx += 140f }
                    fill.color = if (th == 3) C(0xFF33261C) else C(0xFF2A3638)
                    c.drawRect(s.x, s.y, s.x + s.w, s.y + 18f, fill)
                    stroke.color = col(Color.BLACK, 120); stroke.strokeWidth = 1.5f
                    xx = s.x + 8f
                    while (xx < s.x + s.w) { c.drawLine(xx, s.y + 3f, xx, s.y + 16f, stroke); xx += 10f }
                    fill.color = col(Color.WHITE, 30); c.drawRect(s.x, s.y, s.x + s.w, s.y + 2f, fill)
                    stroke.color = C(0xFF2A3638); stroke.strokeWidth = 2f
                    c.drawLine(s.x, s.y - 40f, s.x + s.w, s.y - 40f, stroke)
                    xx = s.x
                    while (xx <= s.x + s.w) { c.drawLine(xx, s.y - 40f, xx, s.y, stroke); xx += 60f }
                }
            }
            K.CRUMBLE -> {
                if (!s.active && s.fallY > 500f) return
                val shake = if (s.active && s.crumbleT >= 0f) sin(g.realT * 70f) * 2.5f else 0f
                c.save()
                c.translate(shake, s.fallY)
                if (!s.active) c.rotate(s.fallY * 0.05f, s.x + s.w / 2, s.y)
                fill.color = C(0xFF3A2C20); c.drawRect(s.x + 1f, s.y, s.x + s.w - 1f, s.y + s.h, fill)
                stroke.color = C(0xFF120C08); stroke.strokeWidth = 2f
                c.drawLine(s.x + s.w * 0.3f, s.y, s.x + s.w * 0.45f, s.y + s.h, stroke)
                c.drawLine(s.x + s.w * 0.45f, s.y + s.h * 0.5f, s.x + s.w * 0.7f, s.y + s.h * 0.3f, stroke)
                c.drawLine(s.x + s.w * 0.7f, s.y, s.x + s.w * 0.62f, s.y + s.h, stroke)
                if (s.active && s.crumbleT >= 0f) { fill.color = col(C(0xFFFF6030), (120 * s.crumbleT / 0.62f).toInt()); c.drawRect(s.x, s.y, s.x + s.w, s.y + 3f, fill) }
                c.restore()
            }
            K.DOOR, K.GATE, K.VDOOR -> drawDoor(c, s, pal)
        }
    }

    private fun drawDoor(c: Canvas, s: Solid, pal: Pal) {
        val top = G - 175f
        fill.color = C(0xFF0A0F10)
        c.drawRect(s.x - 12f, -800f, s.x + s.w + 12f, top, fill)
        fill.color = C(0xFF1E2A2C)
        c.drawRect(s.x - 12f, top - 10f, s.x + s.w + 12f, top, fill)
        val off = s.openAnim * 172f
        c.save()
        c.clipRect(s.x, top, s.x + s.w, G)
        when (s.kind) {
            K.DOOR -> {
                fill.color = C(0xFF34403F); c.drawRect(s.x, top - off, s.x + s.w, G - off, fill)
                fill.color = keyCols[s.id.coerceIn(0, 4)]; c.drawRect(s.x + 6f, top + 60f - off, s.x + s.w - 6f, top + 72f - off, fill)
                stroke.color = C(0xFF1C2424); stroke.strokeWidth = 2f
                c.drawLine(s.x + s.w / 2, top - off, s.x + s.w / 2, G - off, stroke)
            }
            K.GATE -> {
                stroke.color = C(0xFF3C4646); stroke.strokeWidth = 4f
                var xx = s.x + 5f
                while (xx < s.x + s.w) { c.drawLine(xx, top - off, xx, G - off, stroke); xx += 10f }
                stroke.strokeWidth = 6f
                c.drawLine(s.x, top + 30f - off, s.x + s.w, top + 30f - off, stroke)
                c.drawLine(s.x, G - 40f - off, s.x + s.w, G - 40f - off, stroke)
            }
            else -> {
                fill.color = C(0xFF2A2522); c.drawRect(s.x, top - off, s.x + s.w, G - off, fill)
                stroke.color = C(0xFF6A5A40); stroke.strokeWidth = 4f
                c.drawCircle(s.x + s.w / 2, top + 80f - off, 20f, stroke)
                c.drawLine(s.x + s.w / 2 - 20f, top + 80f - off, s.x + s.w / 2 + 20f, top + 80f - off, stroke)
                c.drawLine(s.x + s.w / 2, top + 60f - off, s.x + s.w / 2, top + 100f - off, stroke)
            }
        }
        c.restore()
    }

    private fun drawHazard(c: Canvas, h: Hazard, th: Int) {
        val t = g.time
        when (h.type) {
            HZ.STEAM -> {
                val cx = h.x + h.w / 2
                fill.color = C(0xFF232B2C); c.drawRect(cx - 34f, G - 10f, cx + 34f, G, fill)
                stroke.color = C(0xFF0C1010); stroke.strokeWidth = 2f
                for (k in -3..3) c.drawLine(cx + k * 9f, G - 9f, cx + k * 9f, G - 1f, stroke)
                if (h.active(t)) {
                    val ph = h.phase(t)
                    val a = min(1f, min(ph * 6f, (h.onTime - ph) * 4f))
                    for (k in 0 until 14) {
                        val py = (t * 420f + k * 23f) % 270f
                        val rad = 10f + py * 0.12f
                        fill.color = col(C(0xFFC8D4D4), (90 * a * (1f - py / 290f)).toInt())
                        c.drawCircle(cx + sin(k * 1.7f + t * 6f) * py * 0.08f, G - py, rad, fill)
                    }
                }
            }
            HZ.SPARK -> {
                fill.color = C(0xFF2C3030); c.drawRect(h.x, G - 8f, h.x + h.w, G - 2f, fill)
                fill.color = C(0xFF151818)
                var xx = h.x
                while (xx < h.x + h.w) { c.drawRect(xx, G - 4f, xx + 12f, G, fill); xx += 40f }
            }
            HZ.BRANCHES -> {
                stroke.color = C(0xFF3A3024); stroke.strokeWidth = 2.5f
                var xx = h.x
                while (xx < h.x + h.w) {
                    val hh = hash(xx.toInt())
                    c.drawLine(xx, G - 2f, xx + 18f + hh * 16f, G - 6f - hh * 8f, stroke)
                    c.drawLine(xx + 8f, G - 4f, xx + 2f, G - 12f, stroke)
                    xx += 22f
                }
            }
        }
    }

    private fun drawItemBack(c: Canvas, it: Item, th: Int, pal: Pal) {
        val x = it.x
        val y = it.y
        when (it.type) {
            IT.LOCKER -> drawLocker(c, it, th)
            IT.SWITCH -> {
                fill.color = C(0xFF2A3334); c.drawRect(x - 18f, G - 120f, x + 18f, G - 64f, fill)
                stroke.color = C(0xFF9AA4A4); stroke.strokeWidth = 4f
                if (it.state == 0) c.drawLine(x, G - 92f, x + 12f, G - 118f, stroke) else c.drawLine(x, G - 92f, x + 12f, G - 66f, stroke)
                fill.color = if (it.state == 0) C(0xFFE03020) else C(0xFF40E070)
                c.drawCircle(x - 9f, G - 110f, 3.5f, fill)
                stroke.color = C(0xFF1A2022); stroke.strokeWidth = 3f
                c.drawLine(x, G - 64f, x, -200f, stroke)
            }
            IT.PANEL -> {
                fill.color = C(0xFF2E2A24); c.drawRect(x - 34f, G - 140f, x + 34f, G - 70f, fill)
                stroke.color = C(0xFFA08A50); stroke.strokeWidth = 2f
                for (k in 0 until 4) c.drawCircle(x - 24f + k * 16f, G - 105f, 6f, stroke)
            }
            IT.NOTE -> {
                val pulse = 0.6f + 0.4f * sin(g.realT * 2.5f)
                fill.color = col(C(0xFFD8D0B8), (200 * pulse + 55).toInt())
                c.save(); c.rotate(-4f, x, G - 95f)
                c.drawRect(x - 13f, G - 112f, x + 13f, G - 78f, fill)
                stroke.color = col(C(0xFF403830), 160); stroke.strokeWidth = 1f
                for (k in 0 until 4) c.drawLine(x - 9f, G - 105f + k * 6f, x + 8f, G - 105f + k * 6f, stroke)
                c.restore()
            }
            IT.GLYPH -> {
                val code = g.level.puzzles[it.id] ?: return
                stroke.color = col(C(0xFFB02018), 210); stroke.strokeWidth = 5f
                for (k in code.indices) drawArrow(c, x + k * 50f, y, 16f, code[k])
                stroke.strokeWidth = 2f
                c.drawLine(x - 20f, y + 26f, x + 170f, y + 30f, stroke)
            }
            IT.CHECKPOINT -> {
                fill.color = C(0xFF1A1E1E); c.drawRect(x - 12f, G - 150f, x + 12f, G - 116f, fill)
                fill.color = if (it.state == 1) col(C(0xFFFFB347), (220 + 35 * sin(g.realT * 3f)).toInt()) else C(0xFF6A1A10)
                c.drawRect(x - 8f, G - 146f, x + 8f, G - 120f, fill)
                txt.textSize = 13f; txt.color = col(C(0xFFFFB347), if (it.state == 1) 150 else 70)
                txt.textAlign = Paint.Align.CENTER; c.drawText("SAFE ROOM", x, G - 165f, txt); txt.textAlign = Paint.Align.LEFT
            }
            IT.EXIT -> {
                fill.color = col(C(0xFFDDE8E0), 230); c.drawRect(x - 50f, G - 200f, x + 50f, G, fill)
                stroke.color = C(0xFF1C2626); stroke.strokeWidth = 8f
                c.drawRect(x - 54f, G - 204f, x + 54f, G, stroke)
                fill.color = C(0xFF0E3A1E); c.drawRect(x - 34f, G - 250f, x + 34f, G - 222f, fill)
                txt.textSize = 20f; txt.color = C(0xFF60FF90); txt.textAlign = Paint.Align.CENTER
                c.drawText(if (g.level.index == Levels.COUNT - 1) "LIFT" else "EXIT", x, G - 229f, txt)
                txt.textAlign = Paint.Align.LEFT
            }
            IT.CANS -> {
                fill.color = C(0xFF6A7070)
                if (it.state == 0) {
                    c.drawRect(x - 16f, G - 18f, x - 6f, G, fill); c.drawRect(x - 3f, G - 16f, x + 7f, G, fill); c.drawRect(x + 9f, G - 18f, x + 19f, G, fill)
                    c.drawRect(x - 9f, G - 34f, x + 1f, G - 18f, fill)
                } else {
                    c.drawRect(x - 40f, G - 8f, x - 22f, G, fill); c.drawRect(x + 14f, G - 8f, x + 32f, G, fill); c.drawRect(x + 44f, G - 8f, x + 60f, G, fill)
                }
            }
            IT.LAMP -> {
                val f = g.lampLevel(it)
                stroke.color = C(0xFF0A0E0E); stroke.strokeWidth = 2f
                c.drawLine(x, -400f, x, y, stroke)
                fill.color = C(0xFF1C2222)
                path.reset(); path.moveTo(x - 8f, y); path.lineTo(x + 8f, y); path.lineTo(x + 22f, y + 18f); path.lineTo(x - 22f, y + 18f); path.close()
                c.drawPath(path, fill)
                fill.color = col(pals[th].lamp, (255 * f).toInt()); c.drawCircle(x, y + 19f, 6f, fill)
            }
        }
    }

    private fun drawArrow(c: Canvas, x: Float, y: Float, s: Float, dir: Int) {
        c.save(); c.translate(x, y); c.rotate(dir * 90f)
        c.drawLine(0f, s, 0f, -s, stroke)
        c.drawLine(0f, -s, -s * 0.6f, -s * 0.4f, stroke)
        c.drawLine(0f, -s, s * 0.6f, -s * 0.4f, stroke)
        c.restore()
    }

    private fun drawLocker(c: Canvas, it: Item, th: Int) {
        val x = it.x
        val y = G
        if (th == 1) {
            fill.color = C(0xFF1C1712); c.drawRoundRect(x - 38f, y - 160f, x + 38f, y, 16f, 16f, fill)
            stroke.color = C(0xFF0E0B08); stroke.strokeWidth = 3f
            c.drawLine(x - 30f, y - 150f, x - 26f, y - 20f, stroke); c.drawLine(x + 28f, y - 140f, x + 24f, y - 10f, stroke)
            fill.color = C(0xFF050403); c.drawOval(x - 20f, y - 128f, x + 20f, y - 30f, fill)
        } else {
            fill.color = when (th) { 3 -> C(0xFF2B1F17); 2 -> C(0xFF283032); else -> C(0xFF2C383A) }
            c.drawRect(x - 32f, y - 165f, x + 32f, y, fill)
            fill.color = col(Color.BLACK, 140)
            for (k in 0 until 4) c.drawRect(x - 18f, y - 145f + k * 9f, x + 18f, y - 141f + k * 9f, fill)
            stroke.color = col(Color.BLACK, 140); stroke.strokeWidth = 2f
            c.drawLine(x, y - 165f, x, y, stroke)
            fill.color = C(0xFF8A9090); c.drawRect(x + 6f, y - 95f, x + 9f, y - 75f, fill)
            fill.color = col(Color.WHITE, 18); c.drawRect(x - 32f, y - 165f, x - 26f, y, fill)
        }
        if (it.uses > 0) {
            stroke.color = col(C(0xFFD0D0C8), 120); stroke.strokeWidth = 1.5f
            for (k in 0 until min(it.uses, 6)) c.drawLine(x - 20f + k * 6f, y - 62f, x - 17f + k * 6f, y - 44f, stroke)
        }
        if (it.uses >= g.level.learnThreshold) {
            stroke.color = col(C(0xFFB02020), 210); stroke.strokeWidth = 3f
            for (k in 0 until 3) c.drawLine(x - 22f + k * 12f, y - 125f, x - 6f + k * 12f, y - 60f, stroke)
        }
        if (g.player.hidden === it) {
            fill.color = col(C(0xFFFFC060), (60 + 40 * sin(g.realT * 2f)).toInt())
            c.drawRect(x - 14f, y - 136f, x + 14f, y - 133f, fill)
        }
    }

    private fun drawItemFront(c: Canvas, it: Item) {
        val x = it.x
        when (it.type) {
            IT.BOTTLE -> {
                val y = it.y
                fill.color = C(0xFF4E7A62); c.drawRoundRect(x - 5f, y - 22f, x + 5f, y, 3f, 3f, fill)
                fill.color = C(0xFF3E5E4C); c.drawRect(x - 2f, y - 30f, x + 2f, y - 21f, fill)
                fill.color = col(Color.WHITE, (90 + 80 * sin(g.realT * 3f + x)).toInt()); c.drawRect(x - 3f, y - 19f, x - 1f, y - 6f, fill)
            }
            IT.KEY -> {
                val y = it.y - 34f + sin(g.realT * 2.5f) * 5f
                fill.color = keyCols[it.id.coerceIn(0, 4)]
                c.drawRoundRect(x - 13f, y - 9f, x + 13f, y + 9f, 3f, 3f, fill)
                fill.color = C(0xFF101414); c.drawRect(x - 9f, y - 4f, x + 3f, y + 1f, fill)
            }
        }
    }

    // ---------------------------------------------------------------- characters
    private fun leg(c: Canvas, q: Float, lift: Float, color: Int, bob: Float) {
        val fx = 15f * q
        val fy = -lift
        val kx = fx * 0.5f + 6f
        val ky = -25f - bob * 0.5f - lift * 0.4f
        stroke.color = color; stroke.strokeWidth = 9f
        path.reset(); path.moveTo(0f, -46f - bob); path.lineTo(kx, ky); path.lineTo(fx, fy - 4f)
        c.drawPath(path, stroke)
        fill.color = C(0xFF120E0B)
        c.drawRoundRect(fx - 5f, fy - 8f, fx + 10f, fy + 1f, 3f, 3f, fill)
    }

    private fun drawPlayer(c: Canvas, p: Player) {
        if (p.hidden != null) return
        if (g.state == S.DEAD && g.deadT > 0.3f && g.deathCause <= D.LEARNED) return
        c.save()
        c.translate(p.x, p.y)
        val moving = abs(p.vx) > 20f && p.onGround && p.slideT <= 0f
        val s = if (moving) sin(p.anim) else 0f
        val bob = if (moving) abs(cos(p.anim)) * 3f else sin(g.realT * 2f) * 0.8f
        if (p.slideT > 0f) { c.rotate(-p.facing * 66f); c.translate(0f, 8f) }
        else if (p.crouch) c.scale(1f, 0.56f)
        c.scale(p.facing, 1f)
        val coat = C(0xFFD8A21C)
        val coatDark = C(0xFF9C7212)
        val l1: Float; val l2: Float; val lift1: Float; val lift2: Float
        if (!p.onGround && p.slideT <= 0f) { l1 = 0.7f; l2 = -0.4f; lift1 = 14f; lift2 = 6f }
        else { l1 = s; l2 = -s; lift1 = if (moving) max(0f, cos(p.anim)) * 9f else 0f; lift2 = if (moving) max(0f, -cos(p.anim)) * 9f else 0f }
        leg(c, l2, lift2, C(0xFF14171C), bob)
        fill.color = C(0xFF3B2F24)
        c.drawRoundRect(-26f, -93f - bob, -9f, -52f - bob, 5f, 5f, fill)
        fill.color = C(0xFF2A2018)
        c.drawRect(-26f, -66f - bob, -9f, -62f - bob, fill)
        leg(c, l1, lift1, C(0xFF1E232A), bob)
        path.reset()
        path.moveTo(-13f, -94f - bob); path.lineTo(13f, -94f - bob); path.lineTo(19f, -42f - bob); path.lineTo(-19f, -40f - bob); path.close()
        fill.color = coat; c.drawPath(path, fill)
        path.reset()
        path.moveTo(-13f, -94f - bob); path.lineTo(-3f, -94f - bob); path.lineTo(-7f, -40f - bob); path.lineTo(-19f, -40f - bob); path.close()
        fill.color = coatDark; c.drawPath(path, fill)
        stroke.color = col(Color.BLACK, 70); stroke.strokeWidth = 1.5f
        c.drawLine(6f, -90f - bob, 9f, -44f - bob, stroke)
        fill.color = coat; c.drawCircle(3f, -104f - bob, 12.5f, fill)
        fill.color = coatDark; c.drawCircle(-2f, -105f - bob, 9f, fill)
        fill.color = C(0xFFE0B494); c.drawOval(4f, -110f - bob, 15f, -95f - bob, fill)
        fill.color = C(0xFF2A1A12); c.drawRect(4f, -112f - bob, 13f, -107f - bob, fill)
        val armA = if (p.flashlight) 0f else 14f
        stroke.color = coat; stroke.strokeWidth = 8f
        c.drawLine(3f, -87f - bob, 20f, -73f - bob + armA, stroke)
        fill.color = C(0xFF2A2A2A); c.drawRoundRect(18f, -78f - bob + armA, 34f, -69f - bob + armA, 2f, 2f, fill)
        if (p.flashlight) { fill.color = C(0xFFFFD27A); c.drawCircle(34f, -73.5f - bob, 3.5f, fill) }
        c.restore()
    }

    private fun drawCreature(c: Canvas, cr: Creature, glow: Boolean) {
        if (cr.state == Creature.DORMANT) return
        val a = cr.appear
        if (a <= 0.01f) return
        val dead = g.state == S.DEAD && g.deathCause <= D.LEARNED
        c.save()
        c.translate(cr.x, cr.y)
        c.scale(cr.facing, 1f)
        val moving = cr.speedNow > 1f
        val s = if (moving) sin(cr.anim) else sin(g.realT * 1.3f) * 0.12f
        val chase = cr.state == Creature.CHASE || dead
        val lean = if (chase) 24f else 10f
        val hipX = 0f
        val hipY = -128f + (if (moving) abs(cos(cr.anim)) * 5f else 0f)
        val shX = hipX + lean
        val shY = hipY - 82f
        val twitch = if (cr.state == Creature.SEARCH) sin(g.realT * 9f) * 6f else 0f
        val headX = shX + 14f + (if (chase) 10f else 0f)
        val headY = shY - 30f
        val f1x = 38f * s
        val f2x = -38f * s
        val k1x = f1x * 0.4f + 16f
        val k2x = f2x * 0.4f + 16f
        val kY = hipY * 0.5f
        val reach = if (chase) 1f else 0f
        val a1 = sin(cr.anim + PI.toFloat())
        val e1x = shX + 10f + 18f * a1 + 30f * reach
        val e1y = shY + 55f - 25f * reach
        val h1x = shX + 18f + 34f * a1 + 72f * reach
        val h1y = shY + 120f - 74f * reach
        val e2x = shX + 4f - 18f * a1 + 26f * reach
        val e2y = shY + 58f - 20f * reach
        val h2x = shX + 8f - 34f * a1 + 62f * reach
        val h2y = shY + 124f - 64f * reach
        if (!glow) {
            val pale = col(C(0xFFBFC4BC), (255 * a).toInt())
            val shade = col(C(0xFF6E746D), (255 * a).toInt())
            stroke.strokeWidth = 9f
            stroke.color = shade
            poly(c, hipX, hipY, k2x, kY, f2x, 0f)
            poly(c, shX, shY, e2x, e2y, h2x, h2y)
            fingers(c, h2x, h2y, e2x, e2y)
            fill.color = pale
            path.reset()
            path.moveTo(hipX - 9f, hipY)
            path.lineTo(hipX + 9f, hipY + 2f)
            path.quadTo(shX + 16f, (hipY + shY) / 2f, shX + 12f, shY)
            path.lineTo(shX - 10f, shY - 4f)
            path.quadTo(hipX - 6f, (hipY + shY) / 2f, hipX - 9f, hipY)
            path.close()
            c.drawPath(path, fill)
            stroke.color = col(C(0xFF555B54), (200 * a).toInt()); stroke.strokeWidth = 1.5f
            for (k in 0 until 4) {
                val ty = shY + 14f + k * 10f
                val tx = shX - 2f - k * 3f
                c.drawLine(tx - 6f, ty, tx + 9f, ty + 3f, stroke)
            }
            stroke.color = pale; stroke.strokeWidth = 7f
            c.drawLine(shX, shY, headX - 4f, headY + 14f, stroke)
            c.save()
            c.translate(headX, headY)
            c.rotate((if (chase) 28f else 12f) + twitch)
            fill.color = pale
            c.drawOval(-12f, -27f, 12f, 20f, fill)
            fill.color = col(C(0xFF0A0606), (230 * a).toInt())
            c.drawOval(-3f, 4f, 9f, if (chase) 17f else 9f, fill)
            fill.color = col(C(0xFF7A807A), (255 * a).toInt())
            c.drawOval(2f, -14f, 9f, -9f, fill)
            c.restore()
            stroke.color = pale; stroke.strokeWidth = 9f
            poly(c, hipX, hipY, k1x, kY, f1x, 0f)
            poly(c, shX, shY, e1x, e1y, h1x, h1y)
            fingers(c, h1x, h1y, e1x, e1y)
        } else {
            val pulse = (0.65f + 0.35f * sin(g.realT * (if (chase) 9f else 3f))) * a
            for (pass in 0..1) {
                if (pass == 0) { stroke.color = col(C(0xFFFF2A1A), (70 * pulse).toInt()); stroke.strokeWidth = 7f }
                else { stroke.color = col(C(0xFFFF5038), (255 * pulse).toInt()); stroke.strokeWidth = 1.8f }
                val px = { t: Float -> hipX + (shX - hipX) * t }
                val py = { t: Float -> hipY + (shY - hipY) * t }
                path.reset()
                path.moveTo(px(0.15f) - 2f, py(0.15f)); path.lineTo(px(0.32f) + 5f, py(0.32f) - 3f)
                path.lineTo(px(0.5f) - 3f, py(0.5f)); path.lineTo(px(0.72f) + 4f, py(0.72f))
                path.lineTo(px(0.9f) - 2f, py(0.9f))
                path.moveTo(px(0.5f) - 3f, py(0.5f)); path.lineTo(px(0.56f) + 9f, py(0.56f) + 3f)
                path.moveTo(headX - 3f, headY - 22f); path.lineTo(headX + 4f, headY - 10f); path.lineTo(headX - 1f, headY + 2f)
                path.moveTo((shX + e1x) / 2f, (shY + e1y) / 2f); path.lineTo((e1x * 2 + shX) / 3f + 3f, (e1y * 2 + shY) / 3f)
                path.moveTo((hipX + k1x) / 2f, (hipY + kY) / 2f); path.lineTo(k1x - 2f, kY + 10f)
                c.drawPath(path, stroke)
            }
        }
        c.restore()
    }

    private fun poly(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        path.reset(); path.moveTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3)
        c.drawPath(path, stroke)
    }

    private fun fingers(c: Canvas, hx: Float, hy: Float, ex: Float, ey: Float) {
        val dx = hx - ex
        val dy = hy - ey
        val len = max(1f, kotlin.math.sqrt(dx * dx + dy * dy))
        val ux = dx / len
        val uy = dy / len
        val w = stroke.strokeWidth
        stroke.strokeWidth = 2.5f
        for (k in -1..1) {
            val ax = ux * 22f - uy * k * 7f
            val ay = uy * 22f + ux * k * 7f
            c.drawLine(hx, hy, hx + ax, hy + ay, stroke)
        }
        stroke.strokeWidth = w
    }

    // ---------------------------------------------------------------- lighting
    private fun light(c: Canvas, x: Float, y: Float, r: Float, a: Int) {
        if (x + r < 0f || x - r > g.vw || y + r < 0f || y - r > g.vh || a <= 0) return
        erase.shader = unitLight
        erase.alpha = a.coerceIn(0, 255)
        c.save(); c.translate(x, y); c.scale(r, r)
        c.drawCircle(0f, 0f, 1f, erase)
        c.restore()
    }

    private fun drawLighting(c: Canvas, lv: Level, pal: Pal, sx: Float, sy: Float) {
        val p = g.player
        val layer = c.saveLayer(0f, 0f, g.vw, g.vh, null)
        c.drawColor(col(pal.dark, 236))
        val px = p.x - sx
        val py = p.y - sy - p.h * 0.6f
        if (p.hidden == null) light(c, px, py, if (p.flashlight) 190f else 130f, if (p.flashlight) 210 else 150)
        else light(c, px, py, 120f, 120)
        val coneOn = p.flashlight && p.hidden == null
        val hx = px + p.facing * 30f
        val hy = p.y - sy - (if (p.crouch || p.slideT > 0f) 42f else 73f)
        if (coneOn) {
            erase.shader = unitLight
            erase.alpha = (255 * g.flashFlicker()).toInt()
            c.save(); c.translate(hx, hy); c.scale(p.facing * 660f, 660f)
            c.drawPath(cone, erase)
            c.restore()
        }
        val t = g.time
        for (it in lv.items) {
            val x = it.x - sx
            if (x < -400f || x > g.vw + 400f) continue
            when (it.type) {
                IT.LAMP -> { val f = g.lampLevel(it); if (f > 0.05f) light(c, x, it.y - sy + 40f, 340f, (235 * f).toInt()) }
                IT.CHECKPOINT -> light(c, x, G - sy - 120f, 300f, if (it.state == 1) 240 else 120)
                IT.EXIT -> light(c, x, G - sy - 100f, 360f, 245)
                IT.KEY -> if (!it.taken) light(c, x, it.y - sy - 34f, 85f, 160)
                IT.NOTE -> light(c, x, G - sy - 95f, 60f, 120)
                IT.GLYPH -> light(c, x + 75f, it.y - sy, 120f, 80)
                IT.BOTTLE -> if (!it.taken) light(c, x, it.y - sy - 12f, 40f, 90)
            }
        }
        for (h in lv.hazards) {
            val x = h.x - sx
            if (x + h.w < -300f || x > g.vw + 300f) continue
            if (h.type == HZ.SPARK && h.active(t)) light(c, x + h.w / 2, h.y - sy, h.w * 0.6f + 110f, 170)
            if (h.type == HZ.STEAM && (h.active(t) || h.warning(t))) light(c, x + h.w / 2, G - sy - 40f, 120f, 130)
        }
        if (g.flashT > 0f) {
            erase.shader = null
            erase.alpha = (g.flashT * 190f).toInt().coerceIn(0, 255)
            c.drawRect(0f, 0f, g.vw, g.vh, erase)
        }
        c.restoreToCount(layer)
        if (coneOn) {
            screenP.shader = warmShader(C(0xFFFFB347))
            screenP.alpha = (130 * g.flashFlicker()).toInt()
            c.save(); c.translate(hx, hy); c.scale(p.facing * 640f, 640f)
            c.drawPath(cone, screenP)
            c.restore()
        }
        for (it in lv.items) {
            if (it.type != IT.LAMP && it.type != IT.CHECKPOINT) continue
            val x = it.x - sx
            if (x < -300f || x > g.vw + 300f) continue
            val f = if (it.type == IT.LAMP) g.lampLevel(it) else if (it.state == 1) 0.8f else 0f
            if (f < 0.05f) continue
            screenP.shader = warmShader(if (it.type == IT.LAMP) pal.lamp else C(0xFFFFB347))
            screenP.alpha = (110 * f).toInt()
            val ly = if (it.type == IT.LAMP) it.y - sy + 30f else G - sy - 130f
            c.save(); c.translate(x, ly); c.scale(240f, 240f)
            c.drawCircle(0f, 0f, 1f, screenP)
            c.restore()
        }
        screenP.shader = null
    }

    private fun drawGlows(c: Canvas, lv: Level, th: Int, l: Float, r: Float) {
        val t = g.time
        for (h in lv.hazards) {
            if (h.x + h.w < l || h.x > r) continue
            if (h.type == HZ.STEAM && h.warning(t)) {
                val cx = h.x + h.w / 2
                fill.color = col(C(0xFFFF7A30), (120 + 100 * sin(g.realT * 30f)).toInt())
                c.drawRect(cx - 30f, G - 6f, cx + 30f, G - 2f, fill)
            }
            if (h.type == HZ.SPARK) {
                if (h.active(t)) {
                    for (pass in 0..1) {
                        stroke.color = if (pass == 0) col(C(0xFF60C0FF), 70) else C(0xFFE0F6FF)
                        stroke.strokeWidth = if (pass == 0) 7f else 1.6f
                        path.reset()
                        var xx = h.x
                        path.moveTo(xx, G - 6f)
                        while (xx < h.x + h.w) { xx += 14f; path.lineTo(min(xx, h.x + h.w), G - 6f - g.rnd.nextFloat() * 22f) }
                        c.drawPath(path, stroke)
                    }
                } else if (h.warning(t)) {
                    fill.color = col(C(0xFF60C0FF), (60 + 60 * sin(g.realT * 25f)).toInt())
                    c.drawRect(h.x, G - 8f, h.x + h.w, G - 2f, fill)
                }
            }
        }
        for (s in lv.solids) {
            if (s.kind != K.DOOR || s.x < l || s.x > r) continue
            fill.color = if (s.active) keyCols[s.id.coerceIn(0, 4)] else C(0xFF40E070)
            c.drawCircle(s.x + s.w / 2, G - 190f, 4f, fill)
        }
        for (it in lv.items) {
            if (it.x < l || it.x > r) continue
            if (it.type == IT.KEY && !it.taken) {
                val y = it.y - 34f + sin(g.realT * 2.5f) * 5f
                fill.color = col(keyCols[it.id.coerceIn(0, 4)], (120 + 100 * sin(g.realT * 4f)).toInt())
                c.drawCircle(it.x + 9f, y - 5f, 2.5f, fill)
            }
            if (it.type == IT.EXIT) {
                fill.color = col(C(0xFF60FF90), 60)
                c.drawRect(it.x - 38f, G - 254f, it.x + 38f, G - 218f, fill)
            }
            if (it.type == IT.GLYPH) {
                val code = lv.puzzles[it.id] ?: continue
                stroke.color = col(C(0xFFFF3020), 70); stroke.strokeWidth = 2f
                for (k in code.indices) drawArrow(c, it.x + k * 50f, it.y, 16f, code[k])
            }
        }
    }

    // ---------------------------------------------------------------- UI helpers
    private fun panel(c: Canvas, l: Float, t: Float, r: Float, b: Float, a: Int = 150) {
        fill.color = col(C(0xFF050909), a)
        c.drawRoundRect(l, t, r, b, 10f, 10f, fill)
        stroke.color = col(C(0xFF8AA0A0), 50); stroke.strokeWidth = 1.5f
        c.drawRoundRect(l, t, r, b, 10f, 10f, stroke)
    }

    private fun center(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int) {
        txt.textSize = size; txt.color = color; txt.textAlign = Paint.Align.CENTER
        c.drawText(s, x, y, txt)
        txt.textAlign = Paint.Align.LEFT
    }

    private fun wrap(s: String, maxW: Float, p: Paint): List<String> {
        val out = ArrayList<String>()
        var line = ""
        for (w in s.split(" ")) {
            val cand = if (line.isEmpty()) w else "$line $w"
            if (p.measureText(cand) > maxW && line.isNotEmpty()) { out.add(line); line = w } else line = cand
        }
        if (line.isNotEmpty()) out.add(line)
        return out
    }

    private fun button(c: Canvas, r: FloatArray, label: String, enabled: Boolean = true, size: Float = 26f) {
        fill.color = col(C(0xFF0A1012), if (enabled) 190 else 110)
        c.drawRoundRect(r[0], r[1], r[2], r[3], 8f, 8f, fill)
        stroke.color = if (enabled) col(C(0xFFFFB347), 120) else col(Color.WHITE, 30); stroke.strokeWidth = 1.5f
        c.drawRoundRect(r[0], r[1], r[2], r[3], 8f, 8f, stroke)
        fill.color = if (enabled) C(0xFFFFB347) else col(Color.WHITE, 40)
        c.drawRect(r[0], r[1] + 10f, r[0] + 4f, r[3] - 10f, fill)
        txt.textSize = size; txt.color = if (enabled) C(0xFFE8E2D0) else col(Color.WHITE, 70)
        c.drawText(label, r[0] + 26f, (r[1] + r[3]) / 2f + size * 0.35f, txt)
    }

    private fun roundBtn(c: Canvas, b: Btn, label: String, active: Boolean, enabled: Boolean) {
        val isPressed = g.pressed.containsValue(b.id)
        fill.color = when { isPressed -> 0x70FFB347; active -> 0x55D8A21C; else -> 0x40000000 }
        c.drawCircle(b.x, b.y, b.r, fill)
        stroke.color = if (enabled) col(C(0xFFE8DCC0), 150) else col(Color.WHITE, 45); stroke.strokeWidth = 2.5f
        c.drawCircle(b.x, b.y, b.r, stroke)
        txt.textSize = when { label.length > 6 -> 12f; label.length > 4 -> 14f; else -> 17f }
        txt.color = if (enabled) C(0xFFF0E8D8) else col(Color.WHITE, 80)
        txt.textAlign = Paint.Align.CENTER
        c.drawText(label, b.x, b.y + 6f, txt)
        txt.textAlign = Paint.Align.LEFT
    }

    // ---------------------------------------------------------------- HUD
    private fun drawHud(c: Canvas) {
        val p = g.player
        val cr = g.creature
        panel(c, 16f, 14f, 300f, 82f)
        txt.textSize = 15f; txt.color = C(0xFFB8C4C4)
        c.drawText("NOISE", 30f, 40f, txt)
        val segs = 12
        val lit = g.noise / 100f * segs
        for (i in 0 until segs) {
            val x = 92f + i * 16.5f
            val base = when { i < 5 -> C(0xFF5AB89A); i < 9 -> C(0xFFFFB347); else -> C(0xFFFF3A2A) }
            fill.color = col(base, if (i < lit) 240 else 45)
            c.drawRect(x, 27f, x + 13f, 43f, fill)
        }
        if (g.noiseFlash > 0f) {
            stroke.color = col(C(0xFFFF3A2A), (200 * g.noiseFlash).toInt()); stroke.strokeWidth = 2f
            c.drawRoundRect(88f, 23f, 92f + segs * 16.5f, 47f, 4f, 4f, stroke)
        }
        if (cr.state != Creature.DORMANT) {
            val d = abs(cr.x - p.x)
            val st = when (cr.state) {
                Creature.CHASE -> "IT SEES YOU - RUN OR BREAK SIGHT"
                Creature.INVESTIGATE -> "IT HEARD SOMETHING"
                Creature.SEARCH -> "IT IS SEARCHING"
                Creature.CHECK_HIDE -> "IT IS CHECKING HIDING SPOTS"
                else -> if (d < 900f) "IT IS NEAR - STAY QUIET" else "IT IS STALKING YOU"
            }
            val blink = if (cr.state == Creature.CHASE) (0.6f + 0.4f * sin(g.realT * 10f)) else 1f
            txt.textSize = 12.5f; txt.color = col(C(0xFFFF5A44), (230 * blink).toInt())
            c.drawText(st, 30f, 68f, txt)
        } else {
            txt.textSize = 12.5f; txt.color = col(C(0xFF8AA0A0), 160)
            c.drawText(if (p.crouch) "CROUCHED - SILENT" else "WALK GENTLY, CROUCH TO STAY SILENT", 30f, 68f, txt)
        }

        val obj = g.objective()
        if (obj.isNotEmpty()) {
            txt.textSize = 18f
            val lines = wrap(obj, min(620f, g.vw - 700f).coerceAtLeast(320f), txt)
            var w = 0f
            for (ln in lines) w = max(w, txt.measureText(ln))
            val cx = g.vw / 2f
            panel(c, cx - w / 2 - 22f, 14f, cx + w / 2 + 22f, 26f + lines.size * 24f, 140)
            for ((i, ln) in lines.withIndex()) center(c, ln, cx, 38f + i * 24f, 18f, C(0xFFEDE4CC))
        }

        var ix = g.vw - 168f
        panel(c, ix - 150f, 18f, ix + 10f, 74f)
        fill.color = C(0xFF4E7A62); c.drawRoundRect(ix - 136f, 34f, ix - 126f, 60f, 3f, 3f, fill)
        fill.color = C(0xFF3E5E4C); c.drawRect(ix - 133f, 27f, ix - 129f, 34f, fill)
        txt.textSize = 18f; txt.color = C(0xFFE8E2D0)
        c.drawText("x" + p.bottles, ix - 118f, 54f, txt)
        var kx = ix - 70f
        for (k in 1..4) {
            if (!p.keys.contains(k)) continue
            fill.color = keyCols[k]; c.drawRoundRect(kx, 36f, kx + 20f, 52f, 3f, 3f, fill)
            kx += 24f
        }
        roundBtn(c, g.btnLight, if (p.flashlight) "LIGHT" else "DARK", p.flashlight, true)
        roundBtn(c, g.btnPause, "II", false, true)

        if (g.toastT > 0f) {
            val a = min(1f, g.toastT * 2f)
            txt.textSize = 17f
            val lines = wrap(g.toastText, min(700f, g.vw * 0.6f), txt)
            var w = 0f
            for (ln in lines) w = max(w, txt.measureText(ln))
            val ty = g.vh * 0.64f
            panel(c, g.vw / 2 - w / 2 - 18f, ty - 26f, g.vw / 2 + w / 2 + 18f, ty - 10f + lines.size * 23f, (150 * a).toInt())
            for ((i, ln) in lines.withIndex()) center(c, ln, g.vw / 2, ty + i * 23f, 17f, col(C(0xFFFFE0B0), (255 * a).toInt()))
        }

        if (p.hidden != null) {
            fill.color = col(Color.BLACK, 225)
            c.drawRect(0f, 0f, g.vw, g.vh * 0.36f, fill)
            c.drawRect(0f, g.vh * 0.64f, g.vw, g.vh, fill)
            fill.color = col(Color.BLACK, 160)
            for (k in 0 until 4) c.drawRect(0f, g.vh * 0.36f + k * g.vh * 0.07f + g.vh * 0.04f, g.vw, g.vh * 0.36f + k * g.vh * 0.07f + g.vh * 0.055f, fill)
            center(c, "HIDING - hold your breath. Tap LEAVE when it is gone.", g.vw / 2, g.vh * 0.36f - 16f, 16f, C(0xFFB8C4C4))
        }

        if (g.puzzleId < 0 && g.noteText == null) {
            val base = if (g.joyId >= 0) floatArrayOf(g.joyBaseX, g.joyBaseY) else floatArrayOf(150f, g.vh - 140f)
            fill.color = 0x30000000; c.drawCircle(base[0], base[1], 100f, fill)
            stroke.color = col(Color.WHITE, 60); stroke.strokeWidth = 2f
            c.drawCircle(base[0], base[1], 100f, stroke)
            stroke.color = col(C(0xFFFF5A44), 50)
            c.drawCircle(base[0], base[1], 72f, stroke)
            fill.color = col(C(0xFFE8DCC0), if (g.joyId >= 0) 150 else 70)
            c.drawCircle(base[0] + g.joyX * 100f, base[1], 36f, fill)
            if (g.level.index == 0 && g.levelTime < 14f && g.joyId < 0) {
                center(c, "DRAG: gently = quiet walk", 150f + 40f, g.vh - 270f, 14f, C(0xFFEDE4CC))
                center(c, "far = loud run", 150f + 40f, g.vh - 250f, 14f, C(0xFFFF8A70))
            }
            val enabled = p.hidden == null
            roundBtn(c, g.btnJump, "JUMP", false, enabled)
            roundBtn(c, g.btnSlide, "SLIDE", false, enabled && p.onGround)
            roundBtn(c, g.btnCrouch, "CROUCH", p.crouch, enabled)
            roundBtn(c, g.btnThrow, "THROW", false, enabled && p.bottles > 0)
            val ctx = g.contextItem()
            roundBtn(c, g.btnAct, g.actLabel(), ctx != null, ctx != null)
            if (ctx != null && p.hidden == null) {
                val sx = ctx.x - g.camX
                val sy = G - g.camY - 200f
                center(c, "[ " + g.actLabel() + " ]", sx, sy + sin(g.realT * 4f) * 3f, 15f, C(0xFFFFD27A))
            }
        }

        if (g.introT < 4.5f) {
            val t = g.introT
            val a = when { t < 0.8f -> t / 0.8f; t > 3.5f -> (4.5f - t); else -> 1f }.coerceIn(0f, 1f)
            fill.color = col(Color.BLACK, (150 * a).toInt())
            c.drawRect(0f, g.vh * 0.32f, g.vw, g.vh * 0.62f, fill)
            center(c, "CHAPTER " + Levels.roman[g.level.index], g.vw / 2, g.vh * 0.40f, 18f, col(C(0xFFFF5A44), (255 * a).toInt()))
            title.textSize = 56f; title.color = col(C(0xFFE8E2D0), (255 * a).toInt()); title.textAlign = Paint.Align.CENTER
            title.letterSpacing = 0.1f
            c.drawText(g.level.title, g.vw / 2, g.vh * 0.51f, title)
            title.textAlign = Paint.Align.LEFT
            center(c, g.level.subtitle, g.vw / 2, g.vh * 0.57f, 16f, col(C(0xFF9AB0AE), (255 * a).toInt()))
        }

        if (g.puzzleId >= 0) drawPuzzle(c)
        val note = g.noteText
        if (note != null) drawNote(c, note)
    }

    private fun drawPuzzle(c: Canvas) {
        fill.color = col(Color.BLACK, 170); c.drawRect(0f, 0f, g.vw, g.vh, fill)
        val cx = g.vw / 2
        val cy = g.vh / 2
        panel(c, cx - 330f, cy - 170f, cx + 330f, cy + 200f, 220)
        center(c, "VALVE LOCK", cx, cy - 130f, 24f, C(0xFFFFB347))
        center(c, "Match the painted symbols. Tap a valve to turn it - every turn creaks.", cx, cy - 100f, 14f, C(0xFFB8C4C4))
        val st = g.level.puzzleState[g.puzzleId] ?: return
        for (i in 0 until 4) {
            val d = g.dialPos(i)
            fill.color = C(0xFF2A2420); c.drawCircle(d[0], d[1], 56f, fill)
            stroke.color = C(0xFF8A7448); stroke.strokeWidth = 4f; c.drawCircle(d[0], d[1], 56f, stroke)
            stroke.strokeWidth = 2f
            for (k in 0 until 6) {
                val ang = k * PI.toFloat() / 3f
                c.drawLine(d[0] + cos(ang) * 40f, d[1] + sin(ang) * 40f, d[0] + cos(ang) * 54f, d[1] + sin(ang) * 54f, stroke)
            }
            stroke.color = C(0xFFE0D0A0); stroke.strokeWidth = 6f
            drawArrow(c, d[0], d[1], 26f, st[i])
        }
        val cr = g.creature
        if (cr.state != Creature.DORMANT) {
            val d = abs(cr.x - g.player.x)
            center(c, if (d < 700f) "You hear it breathing close by..." else "Somewhere, it is listening.", cx, cy + 105f, 14f, C(0xFFFF6A50))
        }
        button(c, g.puzzleCloseRect(), "CLOSE", true, 20f)
    }

    private fun drawNote(c: Canvas, note: String) {
        fill.color = col(Color.BLACK, 180); c.drawRect(0f, 0f, g.vw, g.vh, fill)
        val w = min(640f, g.vw - 120f)
        val l = g.vw / 2 - w / 2
        fill.color = C(0xFFD8D0B8)
        c.drawRect(l, 110f, l + w, g.vh - 110f, fill)
        fill.color = col(C(0xFF6A5A40), 60)
        c.drawRect(l, 110f, l + w, 130f, fill)
        title.textSize = 24f; title.color = C(0xFF2A221A); title.textAlign = Paint.Align.LEFT; title.letterSpacing = 0f
        val lines = wrap(note, w - 80f, title)
        for ((i, ln) in lines.withIndex()) c.drawText(ln, l + 40f, 180f + i * 34f, title)
        center(c, "tap to close", g.vw / 2, g.vh - 130f, 14f, C(0xFF6A5A40))
    }

    // ---------------------------------------------------------------- menus
    private fun drawMenu(c: Canvas) {
        fill.shader = LinearGradient(0f, 0f, g.vw * 0.62f, 0f, C(0xE8000000), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, g.vw * 0.62f, g.vh, fill)
        fill.shader = null
        val fl = if (((g.menuT * 7f).toInt() % 23) == 0) 0.4f else 1f
        title.textSize = 104f; title.letterSpacing = 0.12f; title.textAlign = Paint.Align.LEFT
        title.color = col(C(0xFFFF2A1A), (60 * fl).toInt())
        c.drawText("ECHOFALL", 70f, 196f, title)
        title.color = col(C(0xFFE8E2D0), (255 * fl).toInt())
        c.drawText("ECHOFALL", 66f, 190f, title)
        stroke.color = col(C(0xFFFF3A2A), 200); stroke.strokeWidth = 2f
        path.reset(); path.moveTo(70f, 206f); path.lineTo(190f, 210f); path.lineTo(230f, 203f); path.lineTo(330f, 209f)
        c.drawPath(path, stroke)
        txt.textSize = 17f; txt.color = C(0xFF9AB0AE)
        c.drawText("IT HEARS EVERYTHING.", 72f, 248f, txt)
        val entries = g.menuEntries()
        for (i in entries.indices) button(c, g.menuRect(i), entries[i])
        txt.textSize = 13f; txt.color = col(Color.WHITE, 90)
        c.drawText("Headphones recommended.  v1.0", 72f, g.vh - 30f, txt)
    }

    private fun drawChapters(c: Canvas) {
        fill.color = col(Color.BLACK, 200); c.drawRect(0f, 0f, g.vw, g.vh, fill)
        title.textSize = 48f; title.color = C(0xFFE8E2D0); title.letterSpacing = 0.1f; title.textAlign = Paint.Align.LEFT
        c.drawText("CHAPTERS", 70f, 130f, title)
        val un = g.unlocked()
        for (i in 0 until Levels.COUNT) {
            val r = g.chapterRect(i)
            val ok = i <= un
            fill.color = col(pals[i].bot, if (ok) 255 else 120)
            c.drawRoundRect(r[0], r[1], r[2], r[3], 10f, 10f, fill)
            stroke.color = if (ok) col(C(0xFFFFB347), 140) else col(Color.WHITE, 30); stroke.strokeWidth = 2f
            c.drawRoundRect(r[0], r[1], r[2], r[3], 10f, 10f, stroke)
            val cx = (r[0] + r[2]) / 2
            title.textSize = 54f; title.textAlign = Paint.Align.CENTER; title.color = if (ok) C(0xFFFF5A44) else col(Color.WHITE, 50)
            c.drawText(Levels.roman[i], cx, r[1] + 100f, title)
            title.textAlign = Paint.Align.LEFT
            txt.textSize = 15f
            val lines = wrap(Levels.titles[i], r[2] - r[0] - 20f, txt)
            for ((k, ln) in lines.withIndex()) center(c, ln, cx, r[1] + 160f + k * 20f, 15f, if (ok) C(0xFFE8E2D0) else col(Color.WHITE, 60))
            txt.textSize = 12f
            val sub = wrap(Levels.subtitles[i], r[2] - r[0] - 20f, txt)
            for ((k, ln) in sub.withIndex()) center(c, ln, cx, r[1] + 220f + k * 17f, 12f, if (ok) C(0xFF9AB0AE) else col(Color.WHITE, 40))
            if (!ok) center(c, "LOCKED", cx, r[3] - 30f, 14f, col(Color.WHITE, 90))
        }
        button(c, g.backRect(), "BACK", true, 22f)
    }

    private fun drawSettings(c: Canvas) {
        fill.color = col(Color.BLACK, 210); c.drawRect(0f, 0f, g.vw, g.vh, fill)
        title.textSize = 48f; title.color = C(0xFFE8E2D0); title.letterSpacing = 0.1f; title.textAlign = Paint.Align.LEFT
        c.drawText("SETTINGS", 70f, 130f, title)
        val labels = arrayOf("SOUND EFFECTS", "MUSIC & AMBIENCE")
        val vals = floatArrayOf(g.sfxVol, g.musicVol)
        for (i in 0..1) {
            val r = g.sliderRect(i)
            txt.textSize = 18f; txt.color = C(0xFFB8C4C4)
            c.drawText(labels[i] + "  " + (vals[i] * 100).toInt() + "%", r[0], r[1] - 14f, txt)
            fill.color = col(Color.WHITE, 40); c.drawRoundRect(r[0], r[1] + 14f, r[2], r[3] - 14f, 6f, 6f, fill)
            fill.color = C(0xFFFFB347); c.drawRoundRect(r[0], r[1] + 14f, r[0] + (r[2] - r[0]) * vals[i], r[3] - 14f, 6f, 6f, fill)
            c.drawCircle(r[0] + (r[2] - r[0]) * vals[i], (r[1] + r[3]) / 2, 16f, fill)
        }
        button(c, g.vibRect(), "VIBRATION: " + (if (g.vibOn) "ON" else "OFF"), true, 22f)
        button(c, g.backRect(), "BACK", true, 22f)
    }

    private fun drawPause(c: Canvas) {
        fill.color = col(Color.BLACK, 190); c.drawRect(0f, 0f, g.vw, g.vh, fill)
        title.textSize = 50f; title.color = C(0xFFE8E2D0); title.letterSpacing = 0.15f; title.textAlign = Paint.Align.CENTER
        c.drawText("PAUSED", g.vw / 2, 170f, title)
        title.textAlign = Paint.Align.LEFT
        for (i in g.pauseItems.indices) button(c, g.pauseRect(i), g.pauseItems[i], true, 22f)
        center(c, "Joystick: gentle push = quiet walk, full push = loud run. Crouch = silent.", g.vw / 2, g.vh - 70f, 14f, C(0xFF9AB0AE))
        center(c, "Hide out of its sight. Throw bottles to lure it. Light OFF = harder to spot.", g.vw / 2, g.vh - 46f, 14f, C(0xFF9AB0AE))
    }

    private fun drawDead(c: Canvas) {
        val t = g.deadT
        val a = min(1f, t / 0.8f)
        fill.color = col(C(0xFF3A0000), (200 * min(1f, t * 3f) * (1f - a * 0.5f)).toInt())
        c.drawRect(0f, 0f, g.vw, g.vh, fill)
        fill.color = col(Color.BLACK, (210 * a).toInt())
        c.drawRect(0f, 0f, g.vw, g.vh, fill)
        if (t < 0.25f && g.deathCause <= D.LEARNED) {
            val cr = g.creature
            c.save()
            c.translate(g.vw / 2, g.vh + 140f)
            c.scale(2.6f * cr.facing, 2.6f)
            fill.color = C(0xFFBFC4BC)
            c.drawOval(-30f, -200f, 30f, -60f, fill)
            fill.color = C(0xFF0A0606); c.drawOval(-14f, -110f, 14f, -70f, fill)
            stroke.color = C(0xFFFF3A2A); stroke.strokeWidth = 2f
            c.drawLine(-6f, -190f, 4f, -160f, stroke); c.drawLine(4f, -160f, -3f, -130f, stroke)
            c.restore()
        }
        title.textSize = 64f; title.color = col(C(0xFFE04030), (255 * a).toInt()); title.textAlign = Paint.Align.CENTER; title.letterSpacing = 0.12f
        c.drawText(g.deathTitle(), g.vw / 2, g.vh * 0.36f, title)
        title.textAlign = Paint.Align.LEFT
        txt.textSize = 19f
        val lines = wrap(g.deathHint(), min(760f, g.vw - 160f), txt)
        for ((i, ln) in lines.withIndex()) center(c, ln, g.vw / 2, g.vh * 0.48f + i * 28f, 19f, col(C(0xFFEDE4CC), (255 * a).toInt()))
        if (t > 1.1f) center(c, "TAP TO TRY AGAIN FROM THE LAST SAFE ROOM", g.vw / 2, g.vh * 0.78f, 16f, col(C(0xFFFFB347), (180 + 60 * sin(g.realT * 4f)).toInt()))
    }

    private fun drawComplete(c: Canvas) {
        val a = min(1f, g.completeT / 1f)
        fill.color = col(Color.BLACK, (220 * a).toInt()); c.drawRect(0f, 0f, g.vw, g.vh, fill)
        center(c, "CHAPTER " + Levels.roman[g.level.index] + " COMPLETE", g.vw / 2, g.vh * 0.3f, 20f, col(C(0xFFFF5A44), (255 * a).toInt()))
        title.textSize = 52f; title.color = col(C(0xFFE8E2D0), (255 * a).toInt()); title.textAlign = Paint.Align.CENTER; title.letterSpacing = 0.1f
        c.drawText(g.level.title, g.vw / 2, g.vh * 0.42f, title)
        title.textAlign = Paint.Align.LEFT
        val tm = g.levelTime.toInt()
        val notes = g.level.items.count { it.type == IT.NOTE }
        center(c, "Time " + (tm / 60) + ":" + (tm % 60).toString().padStart(2, '0') + "     Deaths " + g.deaths + "     Notes " + g.notesFound + "/" + notes,
            g.vw / 2, g.vh * 0.55f, 18f, col(C(0xFFB8C4C4), (255 * a).toInt()))
        if (g.completeT > 1.5f) {
            val next = g.level.index + 1
            center(c, if (next < Levels.COUNT) "TAP TO DESCEND FURTHER" else "TAP TO RIDE THE ELEVATOR", g.vw / 2, g.vh * 0.72f, 16f, col(C(0xFFFFB347), (180 + 60 * sin(g.realT * 4f)).toInt()))
        }
    }

    private fun drawEnding(c: Canvas) {
        val t = g.endingT
        val lines = arrayOf(
            "The elevator rattles upward through the dark.",
            "Light. Real light. Rain on your face.",
            "Far below, something stops moving... and listens.",
            "It remembers the sound of your footsteps."
        )
        for ((i, ln) in lines.withIndex()) {
            val a = ((t - i * 1.6f) / 1.2f).coerceIn(0f, 1f)
            center(c, ln, g.vw / 2, g.vh * 0.28f + i * 46f, 22f, col(C(0xFFDDD6C4), (255 * a).toInt()))
        }
        val a = ((t - 7f) / 1.5f).coerceIn(0f, 1f)
        title.textSize = 80f; title.color = col(C(0xFFE8E2D0), (255 * a).toInt()); title.textAlign = Paint.Align.CENTER; title.letterSpacing = 0.12f
        c.drawText("ECHOFALL", g.vw / 2, g.vh * 0.78f, title)
        title.textAlign = Paint.Align.LEFT
        center(c, "THANK YOU FOR PLAYING", g.vw / 2, g.vh * 0.86f, 16f, col(C(0xFFFF5A44), (255 * a).toInt()))
        if (t > 5f) center(c, "tap to return to the menu", g.vw / 2, g.vh - 24f, 13f, col(Color.WHITE, 90))
    }
}
