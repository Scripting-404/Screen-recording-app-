package com.scripting404.recorder;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Menempelkan kartu intro langsung ke frame video: VirtualDisplay -> SurfaceTexture -> (video + intro) -> encoder.
 * Karena digambar sebelum masuk encoder, intro ikut terekam di semua mode (satu aplikasi maupun seluruh layar).
 */
final class IntroCompositor {
    private static final String TAG = "S404Gl";
    private static final int EGL_RECORDABLE_ANDROID = 0x3142;

    private static final String VS_OES =
            "attribute vec4 aPos;\nattribute vec4 aTex;\nuniform mat4 uTex;\nvarying vec2 vTex;\n"
                    + "void main(){ gl_Position = aPos; vTex = (uTex * aTex).xy; }\n";
    private static final String FS_OES =
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float;\n"
                    + "varying vec2 vTex;\nuniform samplerExternalOES sTex;\n"
                    + "void main(){ gl_FragColor = texture2D(sTex, vTex); }\n";
    private static final String VS_2D =
            "attribute vec4 aPos;\nattribute vec2 aTex;\nvarying vec2 vTex;\n"
                    + "void main(){ gl_Position = aPos; vTex = aTex; }\n";
    private static final String FS_2D =
            "precision mediump float;\nvarying vec2 vTex;\nuniform sampler2D sTex;\nuniform float uAlpha;\n"
                    + "void main(){ gl_FragColor = texture2D(sTex, vTex) * uAlpha; }\n";

    private final Surface out;
    private final int w, h;
    private final IntroScript painter;

    private HandlerThread thread;
    private Handler gh;
    private volatile boolean stopped;

    private EGLDisplay dpy = EGL14.EGL_NO_DISPLAY;
    private EGLContext ctx = EGL14.EGL_NO_CONTEXT;
    private EGLSurface surf = EGL14.EGL_NO_SURFACE;
    private SurfaceTexture st;
    private Surface inSurface;
    private int progOes, progTex, oesTex, introTex;
    private int aPosO, aTexO, uTexO, sTexO, aPosT, aTexT, sTexT, uAlphaT;
    private FloatBuffer posO, texO, posT, texT;
    private final float[] texMat = new float[16];
    private float bs = 1f;
    private Bitmap bmp;
    private Canvas bmpCanvas;

    private boolean haveFrame, introActive = true;
    private long introT0 = -1, lastBmpT = -1000, lastPts = 0, lastRenderNs = 0;

    IntroCompositor(Surface encoderSurface, int width, int height, IntroScript p) {
        out = encoderSurface; w = width; h = height; painter = p;
    }

    /** Mengembalikan Surface yang harus menjadi target VirtualDisplay. */
    Surface start() throws Exception {
        thread = new HandlerThread("s404-gl");
        thread.start();
        gh = new Handler(thread.getLooper());
        final Throwable[] err = new Throwable[1];
        final CountDownLatch latch = new CountDownLatch(1);
        gh.post(() -> {
            try { init(); } catch (Throwable t) { err[0] = t; }
            latch.countDown();
        });
        boolean ok = latch.await(5, TimeUnit.SECONDS);
        if (!ok || err[0] != null) {
            stop();
            throw new Exception("GL gagal: " + (err[0] != null ? err[0] : "timeout"));
        }
        return inSurface;
    }

    void stop() {
        stopped = true;
        if (gh == null) return;
        final CountDownLatch l = new CountDownLatch(1);
        gh.post(() -> {
            try { release(); } catch (Throwable ignored) { }
            l.countDown();
        });
        try { l.await(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        if (thread != null) thread.quitSafely();
        gh = null;
    }

    // ------------------------------------------------------------ GL thread
    private void init() {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] ver = new int[2];
        if (dpy == EGL14.EGL_NO_DISPLAY || !EGL14.eglInitialize(dpy, ver, 0, ver, 1)) throw new RuntimeException("eglInitialize");
        int[] attr = {
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE};
        EGLConfig[] cfg = new EGLConfig[1];
        int[] n = new int[1];
        if (!EGL14.eglChooseConfig(dpy, attr, 0, cfg, 0, 1, n, 0) || n[0] <= 0) throw new RuntimeException("eglChooseConfig");
        ctx = EGL14.eglCreateContext(dpy, cfg[0], EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        if (ctx == null || ctx == EGL14.EGL_NO_CONTEXT) throw new RuntimeException("eglCreateContext");
        surf = EGL14.eglCreateWindowSurface(dpy, cfg[0], out, new int[]{EGL14.EGL_NONE}, 0);
        if (surf == null || surf == EGL14.EGL_NO_SURFACE) throw new RuntimeException("eglCreateWindowSurface");
        if (!EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) throw new RuntimeException("eglMakeCurrent");

        progOes = program(VS_OES, FS_OES);
        aPosO = GLES20.glGetAttribLocation(progOes, "aPos");
        aTexO = GLES20.glGetAttribLocation(progOes, "aTex");
        uTexO = GLES20.glGetUniformLocation(progOes, "uTex");
        sTexO = GLES20.glGetUniformLocation(progOes, "sTex");
        progTex = program(VS_2D, FS_2D);
        aPosT = GLES20.glGetAttribLocation(progTex, "aPos");
        aTexT = GLES20.glGetAttribLocation(progTex, "aTex");
        sTexT = GLES20.glGetUniformLocation(progTex, "sTex");
        uAlphaT = GLES20.glGetUniformLocation(progTex, "uAlpha");

        posO = buf(new float[]{-1, -1, 1, -1, -1, 1, 1, 1});
        texO = buf(new float[]{0, 0, 1, 0, 0, 1, 1, 1});
        posT = buf(new float[8]);
        texT = buf(new float[]{0, 0, 0, 1, 1, 0, 1, 1});

        int[] t = new int[2];
        GLES20.glGenTextures(2, t, 0);
        oesTex = t[0];
        introTex = t[1];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        params(GLES11Ext.GL_TEXTURE_EXTERNAL_OES);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, introTex);
        params(GLES20.GL_TEXTURE_2D);
        float area = (float) painter.cardW * painter.cardH;
        bs = area > 1_400_000f ? (float) Math.sqrt(1_400_000f / area) : 1f;
        bmp = Bitmap.createBitmap(Math.max(1, Math.round(painter.cardW * bs)),
                Math.max(1, Math.round(painter.cardH * bs)), Bitmap.Config.ARGB_8888);
        bmpCanvas = new Canvas(bmp);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);

        st = new SurfaceTexture(oesTex);
        st.setDefaultBufferSize(w, h);
        inSurface = new Surface(st);
        st.setOnFrameAvailableListener(s -> onFrame(), gh);
    }

    private void release() {
        if (gh != null) gh.removeCallbacksAndMessages(null);
        try { if (st != null) { st.setOnFrameAvailableListener(null); st.release(); } } catch (Throwable ignored) { }
        try { if (inSurface != null) inSurface.release(); } catch (Throwable ignored) { }
        if (dpy != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf);
            if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, ctx);
            EGL14.eglReleaseThread();
            EGL14.eglTerminate(dpy);
        }
        dpy = EGL14.EGL_NO_DISPLAY;
        ctx = EGL14.EGL_NO_CONTEXT;
        surf = EGL14.EGL_NO_SURFACE;
        try { painter.close(); } catch (Throwable ignored) { }
        try { if (bmp != null) bmp.recycle(); } catch (Throwable ignored) { }
    }

    private void onFrame() {
        if (stopped) return;
        try {
            st.updateTexImage();
            st.getTransformMatrix(texMat);
            long ts = st.getTimestamp();
            haveFrame = true;
            if (introT0 < 0) {
                introT0 = SystemClock.uptimeMillis();
                gh.postDelayed(this::tick, 33);
            }
            renderAt(ts);
        } catch (Throwable t) {
            Log.w(TAG, "frame", t);
        }
    }

    /** Selama intro tampil, gambar ulang tiap ~33 ms walau layar diam, supaya animasinya berjalan. */
    private void tick() {
        if (stopped || !introActive) return;
        try {
            long now = System.nanoTime();
            if (haveFrame && now - lastRenderNs > 25_000_000L) renderAt(now);
        } catch (Throwable t) {
            Log.w(TAG, "tick", t);
        }
        if (introActive && !stopped && gh != null) gh.postDelayed(this::tick, 33);
    }

    private void renderAt(long ptsNs) {
        long p = Math.max(ptsNs, lastPts + 1_000_000L);
        lastPts = p;
        lastRenderNs = System.nanoTime();
        render(p);
    }

    private void render(long ptsNs) {
        GLES20.glViewport(0, 0, w, h);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glUseProgram(progOes);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        GLES20.glUniform1i(sTexO, 0);
        GLES20.glUniformMatrix4fv(uTexO, 1, false, texMat, 0);
        GLES20.glEnableVertexAttribArray(aPosO);
        GLES20.glVertexAttribPointer(aPosO, 2, GLES20.GL_FLOAT, false, 8, posO);
        GLES20.glEnableVertexAttribArray(aTexO);
        GLES20.glVertexAttribPointer(aTexO, 2, GLES20.GL_FLOAT, false, 8, texO);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPosO);
        GLES20.glDisableVertexAttribArray(aTexO);

        if (introActive && introT0 >= 0) drawIntro();

        EGLExt.eglPresentationTimeANDROID(dpy, surf, ptsNs);
        EGL14.eglSwapBuffers(dpy, surf);
    }

    private void drawIntro() {
        long t = SystemClock.uptimeMillis() - introT0;
        if (t >= painter.totalMs) { introActive = false; return; }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, introTex);
        if (t - lastBmpT >= 30) {
            bmp.eraseColor(0);
            bmpCanvas.save();
            bmpCanvas.scale(bs, bs);
            painter.draw(bmpCanvas, t);
            bmpCanvas.restore();
            GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp);
            lastBmpT = t;
        }
        float d = painter.d, m = painter.marginPx, edge = painter.edgePx;
        float cw = painter.cardW, ch = painter.cardH;
        float x = painter.hAlign == 0 ? (w - cw) / 2f : (painter.hAlign < 0 ? m : w - cw - m);
        float y = painter.vAlign == 0 ? (h - ch) / 2f : (painter.vAlign < 0 ? edge : h - ch - edge);
        float s = painter.slide(t);
        x += painter.dirX * s * (cw + m + 20f * d);
        y += painter.dirY * s * (ch + edge + 20f * d);

        float x0 = x / w * 2f - 1f, x1 = (x + cw) / w * 2f - 1f;
        float y0 = 1f - y / h * 2f, y1 = 1f - (y + ch) / h * 2f;
        posT.position(0);
        posT.put(new float[]{x0, y0, x0, y1, x1, y0, x1, y1});
        posT.position(0);

        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(progTex);
        GLES20.glUniform1i(sTexT, 0);
        GLES20.glUniform1f(uAlphaT, Math.max(0f, Math.min(1f, painter.alpha(t))));
        GLES20.glEnableVertexAttribArray(aPosT);
        GLES20.glVertexAttribPointer(aPosT, 2, GLES20.GL_FLOAT, false, 8, posT);
        GLES20.glEnableVertexAttribArray(aTexT);
        GLES20.glVertexAttribPointer(aTexT, 2, GLES20.GL_FLOAT, false, 8, texT);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPosT);
        GLES20.glDisableVertexAttribArray(aTexT);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    // ------------------------------------------------------------ util
    private static void params(int target) {
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    private static FloatBuffer buf(float[] a) {
        FloatBuffer fb = ByteBuffer.allocateDirect(a.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(a);
        fb.position(0);
        return fb;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(s);
            GLES20.glDeleteShader(s);
            throw new RuntimeException("shader: " + log);
        }
        return s;
    }

    private static int program(String vs, String fs) {
        int v = shader(GLES20.GL_VERTEX_SHADER, vs), f = shader(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("link: " + GLES20.glGetProgramInfoLog(p));
        return p;
    }
}
