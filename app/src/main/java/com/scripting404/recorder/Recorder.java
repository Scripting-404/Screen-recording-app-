package com.scripting404.recorder;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.media.projection.MediaProjection;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pipeline rekam: VirtualDisplay -> encoder video (HEVC/H.264) dan
 * AudioPlaybackCapture (per-UID) -> encoder AAC, digabung MediaMuxer ke MP4.
 */
final class Recorder {
    private static final String TAG = "S404Rec";
    private static final int SAMPLE_RATE = 48000;

    private final Context ctx;
    Runnable onProjectionStopped;

    private MediaProjection mp;
    private VirtualDisplay vd;
    private MediaCodec venc, aenc;
    private AudioRecord arec;   // playback capture (aplikasi / sistem)
    private AudioRecord mrec;   // mikrofon
    private MediaMuxer muxer;
    private ParcelFileDescriptor pfd;
    private Uri uri;
    private Surface inSurface;
    private Thread vThread, aThread, micThread;
    private IntroCompositor comp;
    private IntroSpec introSpec;
    private boolean introBaked, safOut, micUsed;
    private String audioDesc = "nonaktif", where = "";
    private final PcmRing micRing = new PcmRing(SAMPLE_RATE / 2);
    private volatile boolean running;
    private boolean hasAudio;
    private int vw, vh;

    private int vTrack = -1, aTrack = -1;
    private boolean muxStarted;
    private boolean wroteAny;
    private final List<Pending> pending = new ArrayList<>();
    private long baseUs;
    private long lastV = -1, lastA = -1;
    private volatile boolean paused, needKey;
    private long pauseStartUs, pausedTotalUs;
    String mimeUsed = "";

    private static final class Pending {
        final boolean video; final ByteBuffer data; final MediaCodec.BufferInfo info;
        Pending(boolean v, ByteBuffer d, MediaCodec.BufferInfo i) { video = v; data = d; info = i; }
    }

    Recorder(Context c) { ctx = c; }

    boolean isRunning() { return running; }
    int width() { return vw; }
    int height() { return vh; }
    boolean withAudio() { return hasAudio; }
    boolean usesMic() { return micUsed; }
    IntroSpec intro() { return introSpec; }
    boolean introBaked() { return introBaked; }
    String where() { return where; }

    void start(MediaProjection projection, int uid, String label) throws Exception {
        mp = projection;
        DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
        DisplayMetrics m = new DisplayMetrics();
        dm.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        int w = m.widthPixels, h = m.heightPixels, dpi = m.densityDpi;

        int limit = Prefs.res(ctx);
        int shortSide = Math.min(w, h);
        if (limit > 0 && shortSide > limit) {
            float s = (float) limit / shortSide;
            w = Math.round(w * s);
            h = Math.round(h * s);
        }
        int fps = Prefs.fps(ctx);
        int bps = Prefs.vbr(ctx) * 1_000_000;

        // --- video encoder (HEVC lalu cadangan H.264)
        if (Prefs.hevc(ctx)) {
            try { venc = tryVideo(MediaFormat.MIMETYPE_VIDEO_HEVC, w, h, fps, bps); }
            catch (Exception e) { Log.w(TAG, "HEVC gagal, pakai H.264", e); venc = null; }
        }
        if (venc == null) venc = tryVideo(MediaFormat.MIMETYPE_VIDEO_AVC, w, h, fps, bps);
        inSurface = venc.createInputSurface();
        venc.start();

        baseUs = System.nanoTime() / 1000;

        mp.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {
                if (onProjectionStopped != null) onProjectionStopped.run();
            }
        }, new Handler(Looper.getMainLooper()));

        // --- audio (opsional)
        hasAudio = Prefs.audio(ctx);
        if (hasAudio) {
            try { setupAudio(uid, label); }
            catch (Throwable t) { Log.w(TAG, "Audio gagal, video saja", t); hasAudio = false; releaseAudio(); }
        }
        if (!hasAudio) audioDesc = "nonaktif";

        openOutput();

        // --- intro: digambar langsung ke frame video (ikut terekam di semua mode)
        Surface target = inSurface;
        if (Prefs.introOn(ctx)) {
            Map<String, String> vars = new HashMap<>();
            String codec = mimeUsed.contains("hevc") ? "HEVC" : "H.264";
            vars.put("target", label);
            vars.put("app", label);
            vars.put("res", vw + "x" + vh);
            vars.put("fps", String.valueOf(fps));
            vars.put("codec", codec);
            vars.put("bitrate", Prefs.vbr(ctx) + " Mbps");
            vars.put("video", vw + "x" + vh + " " + fps + "fps " + codec);
            vars.put("audio", audioDesc);
            IntroSpec.addCommon(vars);
            introSpec = IntroSpec.parse(IntroSpec.script(ctx), vars);
            if (Prefs.introVideo(ctx)) {
                try {
                    float dens = ctx.getResources().getDisplayMetrics().density * vw / (float) Math.max(1, m.widthPixels);
                    IntroPainter pt = new IntroPainter(introSpec, dens, (int) (vw * 0.92f));
                    comp = new IntroCompositor(inSurface, vw, vh, pt);
                    target = comp.start();
                    introBaked = true;
                } catch (Throwable t) {
                    Log.w(TAG, "Intro ke video gagal, rekam tanpa intro di video", t);
                    comp = null;
                    target = inSurface;
                    introBaked = false;
                }
            }
        }

        vd = mp.createVirtualDisplay("Scripting404", vw, vh, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, target, null, null);

        running = true;
        vThread = new Thread(this::videoLoop, "s404-video");
        vThread.start();
        if (hasAudio) {
            if (arec != null && mrec != null) {
                micThread = new Thread(this::micLoop, "s404-mic");
                micThread.start();
            }
            aThread = new Thread(this::audioLoop, "s404-audio");
            aThread.start();
        }
    }

    private MediaCodec tryVideo(String mime, int w, int h, int fps, int bps) throws Exception {
        MediaCodec codec = MediaCodec.createEncoderByType(mime);
        try {
            MediaCodecInfo.VideoCapabilities vc = codec.getCodecInfo().getCapabilitiesForType(mime).getVideoCapabilities();
            int wa = vc.getWidthAlignment(), ha = vc.getHeightAlignment();
            int ww = Math.max(wa, w / wa * wa), hh = Math.max(ha, h / ha * ha);
            while (!vc.isSizeSupported(ww, hh) && ww > 320) {
                ww = (int) (ww * 0.9) / wa * wa;
                hh = (int) (hh * 0.9) / ha * ha;
            }
            MediaFormat f = MediaFormat.createVideoFormat(mime, ww, hh);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE, Math.min(bps, vc.getBitrateRange().getUpper()));
            f.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            f.setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
            f.setInteger(MediaFormat.KEY_PRIORITY, 0);
            f.setInteger(MediaFormat.KEY_OPERATING_RATE, fps);
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            vw = ww; vh = hh;
            mimeUsed = mime;
            return codec;
        } catch (Exception e) {
            codec.release();
            throw e;
        }
    }

    private void setupAudio(int uid, String label) throws Exception {
        int mode = Prefs.amode(ctx);
        boolean wantApp = mode == 0 || mode == 2;
        boolean wantSys = mode == 3 || mode == 4;
        boolean wantMic = Prefs.modeUsesMic(mode);
        StringBuilder desc = new StringBuilder();

        if (wantApp || wantSys) {
            try {
                AudioPlaybackCaptureConfiguration.Builder cb = new AudioPlaybackCaptureConfiguration.Builder(mp);
                boolean perApp = wantApp && uid >= 0;
                if (perApp) {
                    cb.addMatchingUid(uid);
                } else {
                    cb.addMatchingUsage(android.media.AudioAttributes.USAGE_GAME);
                    cb.addMatchingUsage(android.media.AudioAttributes.USAGE_MEDIA);
                    cb.addMatchingUsage(android.media.AudioAttributes.USAGE_UNKNOWN);
                }
                int min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                arec = new AudioRecord.Builder()
                        .setAudioPlaybackCaptureConfig(cb.build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build())
                        .setBufferSizeInBytes(Math.max(min * 4, SAMPLE_RATE * 4 / 2))
                        .build();
                if (arec.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("AudioRecord belum siap");
                desc.append(perApp ? label : "Sistem");
            } catch (Throwable t) {
                Log.w(TAG, "Capture audio aplikasi/sistem gagal", t);
                try { if (arec != null) arec.release(); } catch (Throwable ignored) { }
                arec = null;
                if (!wantMic) throw t instanceof Exception ? (Exception) t : new Exception(t);
            }
        }

        if (wantMic) {
            try {
                int min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                mrec = new AudioRecord.Builder()
                        .setAudioSource(MediaRecorder.AudioSource.MIC)
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                        .setBufferSizeInBytes(Math.max(min * 4, SAMPLE_RATE))
                        .build();
                if (mrec.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("Mikrofon belum siap");
                if (desc.length() > 0) desc.append(" + ");
                desc.append("Mikrofon");
                micUsed = true;
            } catch (Throwable t) {
                Log.w(TAG, "Mikrofon gagal", t);
                try { if (mrec != null) mrec.release(); } catch (Throwable ignored) { }
                mrec = null;
                if (arec == null) throw t instanceof Exception ? (Exception) t : new Exception(t);
            }
        }
        if (arec == null && mrec == null) throw new IllegalStateException("Tidak ada sumber audio");
        audioDesc = desc + " ✓";

        MediaFormat af = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 2);
        af.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        af.setInteger(MediaFormat.KEY_BIT_RATE, Prefs.abr(ctx) * 1000);
        af.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768);
        aenc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        aenc.configure(af, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        aenc.start();
    }

    private void releaseAudio() {
        try { if (arec != null) arec.release(); } catch (Throwable ignored) { }
        try { if (mrec != null) mrec.release(); } catch (Throwable ignored) { }
        try { if (aenc != null) aenc.release(); } catch (Throwable ignored) { }
        arec = null; mrec = null; aenc = null;
    }

    /** Ring buffer PCM 16-bit sederhana untuk menampung mikrofon sambil menunggu dicampur. */
    private static final class PcmRing {
        private final short[] b;
        private int head, size;
        PcmRing(int cap) { b = new short[cap]; }
        synchronized void write(short[] s, int n) {
            for (int i = 0; i < n; i++) {
                if (size == b.length) { head = (head + 1) % b.length; size--; }
                b[(head + size) % b.length] = s[i];
                size++;
            }
        }
        synchronized int read(short[] dst, int max) {
            int n = Math.min(max, size);
            for (int i = 0; i < n; i++) dst[i] = b[(head + i) % b.length];
            head = (head + n) % b.length;
            size -= n;
            return n;
        }
        synchronized int size() { return size; }
        synchronized void trim(int keep) {
            if (size > keep) { int drop = size - keep; head = (head + drop) % b.length; size = keep; }
        }
        synchronized void clear() { head = 0; size = 0; }
    }

    private void openOutput() throws Exception {
        ContentResolver cr = ctx.getContentResolver();
        String name = "Scripting404_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";

        if (Prefs.saveMode(ctx) == 1 && openSaf(cr, name)) return;

        String rel = Prefs.galleryPath(ctx);
        ContentValues v = new ContentValues();
        v.put(MediaStore.Video.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        v.put(MediaStore.Video.Media.RELATIVE_PATH, rel);
        v.put(MediaStore.Video.Media.IS_PENDING, 1);
        uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IllegalStateException("Gagal membuat file di " + rel);
        pfd = cr.openFileDescriptor(uri, "rw");
        muxer = new MediaMuxer(pfd.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        safOut = false;
        where = rel;
    }

    /** Simpan ke folder pilihan (memori internal / kartu SD) lewat Storage Access Framework. */
    private boolean openSaf(ContentResolver cr, String name) {
        String dir = Prefs.safDir(ctx);
        if (dir.isEmpty()) return false;
        Uri f = null;
        try {
            f = DocumentsContract.createDocument(cr, Uri.parse(dir), "video/mp4", name);
            if (f == null) return false;
            ParcelFileDescriptor p = cr.openFileDescriptor(f, "rw");
            if (p == null) { DocumentsContract.deleteDocument(cr, f); return false; }
            pfd = p;
            muxer = new MediaMuxer(p.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            uri = f;
            safOut = true;
            where = Prefs.safLabel(ctx);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Folder pilihan gagal, pakai galeri", t);
            try { if (pfd != null) pfd.close(); } catch (Throwable ignored) { }
            pfd = null;
            try { if (f != null) DocumentsContract.deleteDocument(cr, f); } catch (Throwable ignored) { }
            return false;
        }
    }

    private void scanSaf() {
        try {
            String id = DocumentsContract.getDocumentId(uri);
            int i = id.indexOf(':');
            if (i < 0) return;
            String vol = id.substring(0, i), rel = id.substring(i + 1);
            String root = "primary".equals(vol) ? Environment.getExternalStorageDirectory().getPath() : "/storage/" + vol;
            MediaScannerConnection.scanFile(ctx, new String[]{root + "/" + rel}, new String[]{"video/mp4"}, null);
        } catch (Throwable ignored) { }
    }


    // ---------------------------------------------------------------- loops
    private void videoLoop() {
        int idle = 0;
        try {
            while (true) {
                if (drain(venc, true, 10000)) break;
                if (!running && ++idle > 300) break;
            }
        } catch (Throwable t) { Log.e(TAG, "video loop", t); }
    }

    /** Membaca mikrofon terus-menerus ke ring buffer (dipakai saat dicampur dengan audio aplikasi/sistem). */
    private void micLoop() {
        short[] buf = new short[960];
        try {
            while (running) {
                int n = mrec.read(buf, 0, buf.length);
                if (n < 0) break;
                if (n > 0) micRing.write(buf, n);
            }
        } catch (Throwable t) { Log.e(TAG, "mic loop", t); }
    }

    private void audioLoop() {
        final int frames = 1024;
        short[] pb = new short[frames * 2];
        short[] mic = new short[frames];
        byte[] bytes = new byte[frames * 4];
        final float gain = Prefs.micGain(ctx) / 100f;
        long total = 0, startRel = -1;
        try {
            if (arec != null) arec.startRecording();
            if (mrec != null) mrec.startRecording();
            while (running) {
                int got;
                if (arec != null) {
                    int n = arec.read(pb, 0, pb.length);
                    if (n < 0) break;
                    got = n / 2;
                    if (got == 0) continue;
                    if (mrec != null) {
                        if (micRing.size() > frames * 4) micRing.trim(frames * 2);
                        int mf = micRing.read(mic, got);
                        for (int i = mf; i < got; i++) mic[i] = 0;
                        for (int i = 0; i < got; i++) {
                            int m = (int) (mic[i] * gain);
                            pb[2 * i] = clip(pb[2 * i] + m);
                            pb[2 * i + 1] = clip(pb[2 * i + 1] + m);
                        }
                    }
                } else {
                    int n = mrec.read(mic, 0, frames);
                    if (n < 0) break;
                    got = n;
                    if (got == 0) continue;
                    for (int i = 0; i < got; i++) {
                        short s = clip((int) (mic[i] * gain));
                        pb[2 * i] = s;
                        pb[2 * i + 1] = s;
                    }
                }
                if (paused) continue;
                if (startRel < 0) {
                    startRel = Math.max(0, System.nanoTime() / 1000 - baseUs - got * 1_000_000L / SAMPLE_RATE);
                }
                long pts = startRel + total * 1_000_000L / SAMPLE_RATE;
                total += got;
                int nb = got * 4;
                for (int i = 0, j = 0; i < got * 2; i++) {
                    short s = pb[i];
                    bytes[j++] = (byte) (s & 0xFF);
                    bytes[j++] = (byte) ((s >> 8) & 0xFF);
                }
                int idx = aenc.dequeueInputBuffer(100000);
                if (idx >= 0) {
                    ByteBuffer ib = aenc.getInputBuffer(idx);
                    ib.clear();
                    ib.put(bytes, 0, nb);
                    aenc.queueInputBuffer(idx, 0, nb, pts, 0);
                }
                drain(aenc, false, 0);
            }
            int idx = aenc.dequeueInputBuffer(200000);
            if (idx >= 0) {
                long pts = Math.max(0, startRel) + total * 1_000_000L / SAMPLE_RATE;
                aenc.queueInputBuffer(idx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                int tries = 0;
                while (!drain(aenc, false, 10000) && tries++ < 300) { /* tunggu EOS */ }
            }
        } catch (Throwable t) { Log.e(TAG, "audio loop", t); }
    }

    private static short clip(int v) { return (short) Math.max(-32768, Math.min(32767, v)); }

    /** @return true jika EOS tercapai */
    private boolean drain(MediaCodec codec, boolean video, long timeoutUs) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (true) {
            int i = codec.dequeueOutputBuffer(info, timeoutUs);
            if (i == MediaCodec.INFO_TRY_AGAIN_LATER) return false;
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { trackAdded(video, codec.getOutputFormat()); continue; }
            if (i < 0) continue;
            ByteBuffer b = codec.getOutputBuffer(i);
            boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
            if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
            if (info.size > 0 && b != null) {
                boolean drop = false;
                if (video) {
                    if (paused) drop = true;
                    else if (needKey) {
                        if ((info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0) needKey = false;
                        else drop = true;
                    }
                }
                if (!drop) {
                    long rel = video ? info.presentationTimeUs - baseUs - pausedTotalUs : info.presentationTimeUs;
                    if (rel < 0) rel = 0;
                    if (video) { if (rel <= lastV) rel = lastV + 1; lastV = rel; }
                    else { if (rel <= lastA) rel = lastA + 1; lastA = rel; }
                    info.presentationTimeUs = rel;
                    write(video, b, info);
                }
            }
            codec.releaseOutputBuffer(i, false);
            if (eos) return true;
        }
    }

    // ---------------------------------------------------------------- muxer
    private synchronized void trackAdded(boolean video, MediaFormat f) {
        int idx = muxer.addTrack(f);
        if (video) vTrack = idx; else aTrack = idx;
        maybeStart();
    }

    private void maybeStart() {
        if (muxStarted) return;
        boolean ready = vTrack >= 0 && (!hasAudio || aTrack >= 0 || pending.size() > 600);
        if (!ready) return;
        if (aTrack < 0) hasAudio = false;
        muxer.start();
        muxStarted = true;
        for (Pending p : pending) {
            int t = p.video ? vTrack : aTrack;
            if (t < 0) continue;
            try { muxer.writeSampleData(t, p.data, p.info); wroteAny = true; } catch (Throwable e) { Log.w(TAG, "tulis", e); }
        }
        pending.clear();
    }

    private synchronized void write(boolean video, ByteBuffer buf, MediaCodec.BufferInfo info) {
        buf.position(info.offset);
        buf.limit(info.offset + info.size);
        if (!muxStarted) {
            ByteBuffer copy = ByteBuffer.allocate(info.size);
            copy.put(buf);
            copy.flip();
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            bi.set(0, info.size, info.presentationTimeUs, info.flags);
            pending.add(new Pending(video, copy, bi));
            maybeStart();
            return;
        }
        int t = video ? vTrack : aTrack;
        if (t < 0) return;
        try { muxer.writeSampleData(t, buf, info); wroteAny = true; } catch (Throwable e) { Log.w(TAG, "tulis", e); }
    }

    // ---------------------------------------------------------------- stop
    void stop() {
        if (!running) return;
        running = false;
        try { if (vd != null) vd.release(); } catch (Throwable ignored) { }
        try { if (comp != null) comp.stop(); } catch (Throwable ignored) { }
        comp = null;
        try { venc.signalEndOfInputStream(); } catch (Throwable ignored) { }
        try { if (vThread != null) vThread.join(4000); } catch (InterruptedException ignored) { }
        try { if (aThread != null) aThread.join(4000); } catch (InterruptedException ignored) { }
        try { if (micThread != null) micThread.join(2000); } catch (InterruptedException ignored) { }
        try { if (arec != null) arec.stop(); } catch (Throwable ignored) { }
        try { if (mrec != null) mrec.stop(); } catch (Throwable ignored) { }
        try { venc.stop(); } catch (Throwable ignored) { }
        try { if (aenc != null) aenc.stop(); } catch (Throwable ignored) { }
        try { venc.release(); } catch (Throwable ignored) { }
        releaseAudio();
        try { if (inSurface != null) inSurface.release(); } catch (Throwable ignored) { }
        synchronized (this) {
            try { if (muxStarted) muxer.stop(); } catch (Throwable ignored) { }
            try { muxer.release(); } catch (Throwable ignored) { }
        }
        try { if (pfd != null) pfd.close(); } catch (Throwable ignored) { }
        try {
            ContentResolver cr = ctx.getContentResolver();
            if (safOut) {
                if (wroteAny) scanSaf(); else DocumentsContract.deleteDocument(cr, uri);
            } else if (wroteAny) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Video.Media.IS_PENDING, 0);
                cr.update(uri, v, null, null);
            } else {
                cr.delete(uri, null, null);
            }
        } catch (Throwable ignored) { }
        try { if (mp != null) mp.stop(); } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- jeda
    void pause() {
        if (!running || paused) return;
        pauseStartUs = System.nanoTime() / 1000;
        paused = true;
    }

    void resume() {
        if (!running || !paused) return;
        pausedTotalUs += System.nanoTime() / 1000 - pauseStartUs;
        needKey = true;
        try {
            android.os.Bundle b = new android.os.Bundle();
            b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
            venc.setParameters(b);
        } catch (Throwable ignored) { }
        paused = false;
    }

    boolean isPaused() { return paused; }

    long elapsedMs() {
        if (!running) return 0;
        long now = System.nanoTime() / 1000;
        long cur = now - baseUs - pausedTotalUs - (paused ? now - pauseStartUs : 0);
        return Math.max(0, cur / 1000);
    }

    /** Dipanggil bila start() gagal di tengah jalan. */
    void abort() {
        running = false;
        try { if (vd != null) vd.release(); } catch (Throwable ignored) { }
        try { if (comp != null) comp.stop(); } catch (Throwable ignored) { }
        comp = null;
        try { if (venc != null) { venc.stop(); venc.release(); } } catch (Throwable ignored) { }
        try { if (arec != null) arec.stop(); } catch (Throwable ignored) { }
        try { if (mrec != null) mrec.stop(); } catch (Throwable ignored) { }
        releaseAudio();
        try { if (inSurface != null) inSurface.release(); } catch (Throwable ignored) { }
        try { if (muxer != null) muxer.release(); } catch (Throwable ignored) { }
        try { if (pfd != null) pfd.close(); } catch (Throwable ignored) { }
        try {
            if (uri != null) {
                if (safOut) DocumentsContract.deleteDocument(ctx.getContentResolver(), uri);
                else ctx.getContentResolver().delete(uri, null, null);
            }
        } catch (Throwable ignored) { }
        try { if (mp != null) mp.stop(); } catch (Throwable ignored) { }
    }

    boolean saved() { return wroteAny; }
}
