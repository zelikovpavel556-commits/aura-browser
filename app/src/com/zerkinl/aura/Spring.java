package com.zerkinl.aura;

import android.view.Choreographer;

/**
 * Пружинная анимация: то, что делает Material 3 Expressive живым.
 * Физика обычная: a = (-k*(x-target) - c*v) / m.
 */
public final class Spring implements Choreographer.FrameCallback {

    public interface Update {
        /** v — текущее значение, done — пружина остановилась. */
        void on(float v, boolean done);
    }

    private Update listener;
    private float value, target, velocity;
    private float stiffness = 520f, damping = 40f, mass = 1f;
    private boolean running;
    private long lastNs;

    public static Spring run(float from, float to, Update u) {
        return run(from, to, 520f, 40f, u);
    }

    public static Spring run(float from, float to, float stiffness, float damping, Update u) {
        Spring s = new Spring();
        s.value = from;
        s.target = to;
        s.stiffness = stiffness;
        s.damping = damping;
        s.listener = u;
        s.lastNs = 0;
        s.running = true;
        Choreographer.getInstance().postFrameCallback(s);
        return s;
    }

    public void cancel() {
        running = false;
    }

    public Spring stiffness(float k) {
        stiffness = k;
        return this;
    }

    public Spring damping(float c) {
        damping = c;
        return this;
    }

    @Override
    public void doFrame(long frameNs) {
        if (!running) return;
        if (lastNs == 0) lastNs = frameNs - 16_000_000L;
        float dt = (frameNs - lastNs) / 1e9f;
        lastNs = frameNs;
        if (dt > 0.05f) dt = 0.05f;
        if (dt < 0.002f) dt = 0.002f;

        int steps = 1;
        if (dt > 0.02f) steps = 2;
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            float accel = (-stiffness * (value - target) - damping * velocity) / mass;
            velocity += accel * h;
            value += velocity * h;
        }

        boolean done = Math.abs(value - target) < 0.03f && Math.abs(velocity) < 0.08f;
        if (done) {
            value = target;
            velocity = 0;
            running = false;
        }
        listener.on(value, done);
        if (!done) Choreographer.getInstance().postFrameCallback(this);
        else lastNs = 0;
    }

    /** Мягкая кривая без физики — для цвета и прозрачности. */
    public static float easeOut(float t) {
        float u = 1 - t;
        return 1 - u * u * u;
    }

    public static float easeInOut(float t) {
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    /** Интерполяция с экспрессивной кривой (быстрый старт, мягкий финал). */
    public static float expressive(float t) {
        float u = 1 - t;
        return 1 - u * u * u * u;
    }
}
