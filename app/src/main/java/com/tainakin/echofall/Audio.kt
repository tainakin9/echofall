package com.tainakin.echofall

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Fully procedural audio: every sound and the dynamic score are synthesized as PCM at runtime,
 * so the game ships without any external audio assets.
 */
class AudioEngine {
    private val rate = 22050
    @Volatile var sfxVol = 0.85f
    @Volatile var musicVol = 0.7f
    @Volatile var intensity = 0f   // 0..1 pursuit music
    @Volatile var tension = 0f     // 0..1 heartbeat when IT is near
    @Volatile var theme = 0
    @Volatile var muffled = false
    @Volatile private var alive = false
    private var thread: Thread? = null

    private class Voice(val data: FloatArray, val gain: Float) { var pos = 0 }
    private val queue = ConcurrentLinkedQueue<Voice>()
    private val sounds = HashMap<String, FloatArray>()
    private val rnd = Random(11)

    init { generate() }

    fun play(name: String, gain: Float = 1f) {
        if (!alive) return
        val d = sounds[name] ?: return
        if (queue.size < 16) queue.add(Voice(d, gain))
    }

    private fun n(): Float = rnd.nextFloat() * 2f - 1f
    private fun gen(sec: Float, f: (Float) -> Float): FloatArray {
        val a = FloatArray((sec * rate).toInt())
        for (i in a.indices) a[i] = f(i.toFloat() / rate)
        return a
    }
    private fun s(freq: Double, t: Float): Float = sin(2.0 * PI * freq * t).toFloat()

    private fun generate() {
        var lp = 0f
        sounds["step"] = gen(0.09f) { t -> lp += (n() - lp) * 0.3f; lp * exp(-t * 50f) * 0.8f + s(95.0, t) * exp(-t * 70f) * 0.5f }
        lp = 0f
        sounds["cstep"] = gen(0.25f) { t -> lp += (n() - lp) * 0.06f; (lp * 2.2f + s(48.0, t) * 0.8f) * exp(-t * 18f) }
        lp = 0f
        sounds["land"] = gen(0.35f) { t -> lp += (n() - lp) * 0.12f; (s(70.0 - 60.0 * t, t) * 0.9f + lp * 0.7f) * exp(-t * 12f) }
        val fs = doubleArrayOf(523.0, 1347.0, 2213.0, 3121.0, 4410.0)
        sounds["clang"] = gen(1.3f) { t ->
            var v = 0f
            for (k in fs.indices) v += s(fs[k], t) * exp(-t * (2.5f + k * 2.2f)) / (k + 1)
            v * 0.55f + (if (t < 0.012f) n() * 0.6f else 0f)
        }
        var prev = 0f; var hp = 0f
        sounds["shatter"] = gen(0.8f) { t ->
            val x = n(); hp = 0.85f * (hp + x - prev); prev = x
            hp * exp(-t * 8f) * 0.7f + s(3300.0 + 900.0 * sin(t * 50.0), t) * exp(-t * 5f) * 0.12f * (if (rnd.nextFloat() < 0.2f) 1f else 0.2f)
        }
        var ph = 0.0
        sounds["screech"] = gen(1.7f) { t ->
            val fr = 240.0 + 650.0 * sin(PI * t / 1.7) + 50.0 * sin(2 * PI * 29 * t)
            ph += 2 * PI * fr / rate
            val env = min(1f, t * 7f) * exp(-t * 1.5f)
            (tanh(sin(ph + 2.8 * sin(ph * 1.49)).toFloat() * 2.5f) * 0.45f + n() * 0.2f) * env
        }
        lp = 0f; ph = 0.0
        sounds["growl"] = gen(1.5f) { t ->
            lp += (n() - lp) * 0.05f
            ph += 2 * PI * (52 + 9 * sin(t * 6.0)) / rate
            val env = sin(PI * t / 1.5).toFloat()
            (lp * 2.6f * (0.6f + 0.4f * sin(t * 37f)) + sin(ph).toFloat() * 0.35f) * env * 0.8f
        }
        ph = 0.0; lp = 0f
        sounds["door"] = gen(0.9f) { t ->
            ph += 2 * PI * (70 + 50 * t + 8 * sin(t * 45.0)) / rate
            val saw = ((ph / (2 * PI)) % 1.0 * 2 - 1).toFloat()
            lp += (saw - lp) * 0.08f
            lp * 0.8f * sin(PI * t / 0.9).toFloat()
        }
        sounds["pickup"] = gen(0.6f) { t -> (s(660.0, t) * exp(-t * 6f) + (if (t > 0.09f) s(990.0, t) * exp(-(t - 0.09f) * 6f) else 0f)) * 0.35f }
        sounds["checkpoint"] = gen(1.6f) { t -> (s(220.0, t) + s(277.2, t) * 0.8f + s(329.6, t) * 0.7f) * exp(-t * 1.8f) * 0.22f * min(1f, t * 20f) }
        prev = 0f; hp = 0f
        sounds["hiss"] = gen(1.1f) { t -> val x = n(); hp = 0.7f * (hp + x - prev); prev = x; hp * 0.35f * min(1f, t * 10f) * max(0f, min(1f, (1.1f - t) * 4f)) }
        sounds["zap"] = gen(0.5f) { t -> ((if (sin(2 * PI * 120 * t) > 0) 0.3f else -0.3f) + n() * (if (rnd.nextFloat() < 0.3f) 0.5f else 0.05f)) * exp(-t * 4f) }
        sounds["locker"] = gen(0.35f) { t -> (s(310.0, t) + s(787.0, t) * 0.6f + s(1230.0, t) * 0.3f) * exp(-t * 12f) * 0.4f + n() * exp(-t * 40f) * 0.4f }
        sounds["switch"] = gen(0.15f) { t -> n() * exp(-t * 60f) * 0.6f + s(180.0, t) * exp(-t * 30f) * 0.5f }
        sounds["click"] = gen(0.05f) { t -> n() * exp(-t * 120f) * 0.5f }
        ph = 0.0; lp = 0f
        sounds["creak"] = gen(0.55f) { t ->
            ph += 2 * PI * (170 + 60 * sin(t * 30.0) + 40 * t) / rate
            val saw = ((ph / (2 * PI)) % 1.0 * 2 - 1).toFloat()
            lp += (saw - lp) * 0.12f
            lp * 0.5f * sin(PI * t / 0.55).toFloat()
        }
        lp = 0f
        sounds["crumble"] = gen(0.9f) { t -> lp += (n() - lp) * 0.08f; (lp * 2f + (if (rnd.nextFloat() < 0.01f) n() else 0f)) * exp(-t * 3.5f) * 0.8f }
        lp = 0f; var lp2 = 0f
        sounds["thunder"] = gen(2.6f) { t ->
            lp += (n() - lp) * 0.02f; lp2 += (lp - lp2) * 0.05f
            lp2 * 9f * min(1f, t * 3f) * exp(-t * 1.2f) * (0.7f + 0.3f * sin(t * 9f))
        }
        sounds["sting"] = gen(1.8f) { t ->
            ((s(233.1, t) + s(246.9, t) + s(349.2, t) * 0.8f + s(370.0, t) * 0.8f + s(116.5, t)) * 0.16f + n() * exp(-t * 10f) * 0.5f) * exp(-t * 1.4f)
        }
        prev = 0f; hp = 0f
        sounds["crack"] = gen(0.14f) { t -> val x = n(); hp = 0.6f * (hp + x - prev); prev = x; (hp * 1.2f + (if (t < 0.004f) 0.8f else 0f)) * exp(-t * 45f) }
        prev = 0f; hp = 0f
        sounds["slide"] = gen(0.45f) { t -> val x = n(); hp = 0.8f * (hp + x - prev); prev = x; hp * 0.35f * exp(-t * 5f) }
        lp = 0f
        sounds["whoosh"] = gen(0.3f) { t -> lp += (n() - lp) * 0.2f; lp * 0.6f * sin(PI * t / 0.3).toFloat() }
        prev = 0f; hp = 0f
        sounds["paper"] = gen(0.3f) { t -> val x = n(); hp = 0.9f * (hp + x - prev); prev = x; hp * 0.2f * (if (sin(t * 90f) > 0f) 1f else 0.3f) * exp(-t * 6f) }
    }

    fun start() {
        if (alive) return
        alive = true
        thread = Thread({ loop() }, "echofall-audio").also { it.priority = Thread.MAX_PRIORITY; it.start() }
    }

    fun stop() {
        alive = false
        try { thread?.join(800) } catch (_: InterruptedException) { }
        thread = null
        queue.clear()
    }

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(max(minBuf, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) { alive = false; return }
        try { track.play() } catch (e: Exception) { alive = false; track.release(); return }
        val n = 512
        val out = ShortArray(n)
        val voices = ArrayList<Voice>()
        var t = 0.0
        val dt = 1.0 / rate
        var wind = 0f; var wind2 = 0f; var hbPhase = 0f; var musPhase = 0f; var bassLp = 0f
        var smoothI = 0f; var smoothT = 0f; var muff = 0f; var muffMix = 0f
        while (alive) {
            while (true) { val v = queue.poll() ?: break; if (voices.size < 24) voices.add(v) }
            val sv = sfxVol; val mv = musicVol
            val base = when (theme) { 1 -> 49.0; 2 -> 58.27; 3 -> 46.25; 4 -> 61.74; else -> 55.0 }
            val mTarget = if (muffled) 1f else 0f
            for (i in 0 until n) {
                smoothI += (intensity - smoothI) * 0.00006f
                smoothT += (tension - smoothT) * 0.00006f
                muffMix += (mTarget - muffMix) * 0.0002f
                val tf = t.toFloat()
                var m = 0f
                val lfo = 0.6f + 0.4f * sin(tf * 0.21f)
                m += (sin(2 * PI * base * t) + 0.7 * sin(2 * PI * base * 1.007 * t) + 0.35 * sin(2 * PI * base * 1.5 * t + sin(t * 0.3) * 2)).toFloat() * 0.10f * lfo
                wind += (n() - wind) * (0.02f + 0.015f * sin(tf * 0.13f))
                wind2 += (wind - wind2) * 0.05f
                m += wind2 * 0.9f * (0.5f + 0.5f * sin(tf * 0.07f + 1f))
                // dissonant high whisper layer, very quiet
                m += (sin(2 * PI * base * 8.02 * t) * 0.012 * (0.5 + 0.5 * sin(t * 0.11))).toFloat()

                // heartbeat
                val hb = max(smoothI, smoothT * 0.6f)
                if (hb > 0.03f) {
                    val bpm = 55f + 90f * hb
                    hbPhase += bpm / 60f / rate
                    if (hbPhase >= 1f) hbPhase -= 1f
                    val tb = hbPhase * 60f / bpm
                    var beat = 0f
                    if (tb < 0.12f) beat += s(48.0, tb) * exp(-tb * 35f)
                    val tb2 = tb - 0.17f
                    if (tb2 > 0f && tb2 < 0.12f) beat += 0.7f * s(44.0, tb2) * exp(-tb2 * 35f)
                    m += beat * 1.1f * min(1f, hb * 2f)
                }
                // pursuit score
                if (smoothI > 0.02f) {
                    val bpm = 100f + 60f * smoothI
                    musPhase += bpm / 60f * 2f / rate
                    if (musPhase >= 1f) musPhase -= 1f
                    val te = musPhase * 60f / bpm / 2f
                    val saw = (((t * 41.2) % 1.0) * 2 - 1).toFloat() + (((t * 41.6) % 1.0) * 2 - 1).toFloat()
                    bassLp += (saw - bassLp) * 0.03f
                    val pulse = bassLp * exp(-te * 9f)
                    val str = (sin(2 * PI * 311.1 * t) + sin(2 * PI * 329.6 * t) + 0.6 * sin(2 * PI * 466.2 * t + sin(t * 5))).toFloat() * (0.5f + 0.5f * sin(tf * 9f))
                    m += (pulse * 0.6f + str * 0.06f * smoothI) * smoothI * 1.4f
                }
                var outS = m * mv
                var fx = 0f
                var k = 0
                while (k < voices.size) {
                    val v = voices[k]
                    fx += v.data[v.pos] * v.gain
                    v.pos++
                    if (v.pos >= v.data.size) voices.removeAt(k) else k++
                }
                outS += fx * sv
                muff += (outS - muff) * 0.12f
                outS = outS * (1f - muffMix) + muff * muffMix * 1.3f
                outS = tanh(outS * 1.1f)
                out[i] = (outS * 30000f).toInt().toShort()
                t += dt
                if (t > 3600.0) t -= 3600.0
            }
            try { track.write(out, 0, n) } catch (e: Exception) { break }
        }
        try { track.stop() } catch (_: Exception) { }
        track.release()
    }
}
