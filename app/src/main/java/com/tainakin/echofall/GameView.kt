package com.tainakin.echofall

import android.content.Context
import android.os.Build
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private val audio = AudioEngine()
    private val game = Game(context, audio)
    private val renderer = Renderer(game)
    @Volatile private var running = false
    private var thread: Thread? = null
    @Volatile private var surfaceOk = false

    init {
        holder.addCallback(this)
        isFocusable = true
        keepScreenOn = true
    }

    override fun surfaceCreated(h: SurfaceHolder) {
        surfaceOk = true
        startLoop()
    }

    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) {
        synchronized(game) { game.resize(w, hh) }
    }

    override fun surfaceDestroyed(h: SurfaceHolder) {
        surfaceOk = false
        stopLoop()
    }

    fun resume() {
        audio.start()
        if (surfaceOk) startLoop()
    }

    fun pause() {
        synchronized(game) { game.onAppPause() }
        stopLoop()
        audio.stop()
    }

    private fun startLoop() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "echofall-loop").also { it.start() }
    }

    private fun stopLoop() {
        running = false
        try { thread?.join(1500) } catch (_: InterruptedException) { }
        thread = null
    }

    private fun loop() {
        var last = System.nanoTime()
        while (running) {
            val now = System.nanoTime()
            var dt = (now - last) / 1_000_000_000f
            last = now
            if (dt > 0.05f) dt = 0.05f
            if (!surfaceOk) { try { Thread.sleep(16) } catch (_: InterruptedException) { }; continue }
            val c = try {
                if (Build.VERSION.SDK_INT >= 26) holder.lockHardwareCanvas() else holder.lockCanvas()
            } catch (e: Exception) { null }
            if (c == null) { try { Thread.sleep(16) } catch (_: InterruptedException) { }; continue }
            try {
                synchronized(game) {
                    game.update(dt)
                    renderer.draw(c)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                try { holder.unlockCanvasAndPost(c) } catch (_: Exception) { }
            }
            if (Build.VERSION.SDK_INT < 26) {
                val spent = (System.nanoTime() - now) / 1_000_000L
                if (spent < 16) try { Thread.sleep(16 - spent) } catch (_: InterruptedException) { }
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        synchronized(game) { game.onTouch(e) }
        return true
    }

    fun onBack(): Boolean = synchronized(game) { game.onBack() }
}
