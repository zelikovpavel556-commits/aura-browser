package com.zerkinl.aura;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.InputStream;

/** Встроенный плеер: музыка, фото и видео из загрузок. */
public class MediaScreen extends FrameLayout {

    public interface Listener {
        void onClose();
    }

    private final Palette p;
    private final Listener listener;

    private final FrameLayout stage;
    private final ImageView picture;
    private final VideoView video;
    private final LinearLayout audioBox;
    private final LinearLayout controls;
    private final Icon playIcon;
    private final SeekBar seek;
    private final TextView posText, lenText, titleText, hintText;
    private final Icon backIcon;

    private MediaPlayer audio;
    private boolean open;
    private boolean prepared;
    private boolean pausedByUser;
    private int durationMs;
    private String mime = "";
    private Uri current;

    private float zoomScale = 1f;

    private final Handler handler = new Handler();
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!open) return;
            syncProgress();
            handler.postDelayed(this, 300);
        }
    };

    public MediaScreen(Context c, Palette p, Listener l) {
        super(c);
        this.p = p;
        this.listener = l;
        setVisibility(GONE);
        setBackgroundColor(0xFF0B0B0E);
        setClickable(true);
        setElevation(U.dpf(50));

        stage = new FrameLayout(c);
        addView(stage, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        stage.setOnTouchListener(new OnTouchListener() {
            float lastY;
            boolean tracking;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    lastY = e.getY();
                    tracking = true;
                    return false;
                }
                if (e.getActionMasked() == MotionEvent.ACTION_MOVE && tracking) {
                    float dy = lastY - e.getY();
                    if (Math.abs(dy) > U.dpf(3)) {
                        if (e.getX() < v.getWidth() / 2f) brightness(dy);
                        else volume(dy);
                        lastY = e.getY();
                    }
                    return true;
                }
                if (e.getActionMasked() == MotionEvent.ACTION_UP
                        || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    tracking = false;
                    return false;
                }
                return false;
            }
        });

        picture = new ImageView(c);
        picture.setScaleType(ImageView.ScaleType.MATRIX);
        picture.setVisibility(GONE);
        stage.addView(picture, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        video = new VideoView(c);
        video.setVisibility(GONE);
        FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        stage.addView(video, vlp);

        audioBox = U.col(c);
        audioBox.setGravity(Gravity.CENTER);
        audioBox.setVisibility(GONE);
        stage.addView(audioBox, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // ---------------------------------------------------------- шапка
        LinearLayout head = U.row(c);
        head.setPadding(U.dp(12), 0, U.dp(16), 0);

        FrameLayout back = new FrameLayout(c);
        backIcon = new Icon(c).type(Icon.BACK).color(0xFFFFFFFF);
        back.addView(backIcon, new FrameLayout.LayoutParams(U.dp(21), U.dp(21), Gravity.CENTER));
        head.addView(back, new LinearLayout.LayoutParams(U.dp(44), U.dp(44)));
        U.bg(back, U.round(0, 22), 0x33FFFFFF, 22);
        Fx.press(back);
        back.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close();
            }
        });

        titleText = U.text(c, "", 14, 0xFFFFFFFF, true);
        U.singleLine(titleText);
        titleText.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = U.dp(12);
        head.addView(titleText, tlp);

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, U.dp(52));
        hlp.topMargin = U.statusInset + U.dp(8);
        addView(head, hlp);

        // ---------------------------------------------------------- управление
        controls = U.col(c);
        controls.setPadding(U.dp(18), U.dp(14), U.dp(18), U.dp(16));

        seek = new SeekBar(c);
        seek.setMax(1000);
        seek.setPadding(U.dp(4), 0, U.dp(4), 0);
        seek.setProgressTintList(ColorStateList.valueOf(p.primary));
        seek.setThumbTintList(ColorStateList.valueOf(p.primary));
        seek.setProgressBackgroundTintList(
                ColorStateList.valueOf(Palette.alpha(0xFFFFFFFF, 0.28f)));
        controls.addView(seek, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, U.dp(30)));

        LinearLayout times = U.row(c);
        posText = U.text(c, "0:00", 11.5f, Palette.alpha(0xFFFFFFFF, 0.75f));
        lenText = U.text(c, "0:00", 11.5f, Palette.alpha(0xFFFFFFFF, 0.75f));
        times.addView(posText, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        times.addView(lenText);
        controls.addView(times);

        LinearLayout buttons = U.row(c);
        buttons.setGravity(Gravity.CENTER);
        FrameLayout playBtn = new FrameLayout(c);
        playIcon = new Icon(c).type(Icon.PLAY).color(p.onPrimary);
        playBtn.addView(playIcon, new FrameLayout.LayoutParams(U.dp(26), U.dp(26), Gravity.CENTER));
        U.bg(playBtn, U.round(0, 34), p.primary, 34);
        buttons.addView(playBtn, new LinearLayout.LayoutParams(U.dp(68), U.dp(68)));
        Fx.press(playBtn);
        playBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle();
            }
        });
        final TextView speedBtn = U.text(c, "1×", 13, 0xFFFFFFFF, true);
        speedBtn.setGravity(Gravity.CENTER);
        speedBtn.setPadding(U.dp(12), U.dp(8), U.dp(12), U.dp(8));
        U.bg(speedBtn, U.round(0, 18), 0x33FFFFFF, 18);
        Fx.press(speedBtn);
        final float[] rates = {1f, 1.25f, 1.5f, 2f};
        final int[] rateIndex = {0};
        speedBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                rateIndex[0] = (rateIndex[0] + 1) % rates.length;
                float rate = rates[rateIndex[0]];
                speedBtn.setText((rate == 1f ? "1" : String.valueOf(rate)) + "×");
                applySpeed(rate);
            }
        });
        LinearLayout.LayoutParams slp = U.wrap();
        slp.leftMargin = U.dp(12);
        buttons.addView(speedBtn, slp);

        LinearLayout.LayoutParams blp = U.wrap();
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        blp.topMargin = U.dp(10);
        controls.addView(buttons, blp);

        U.bg(controls, U.round(0, 26), 0xE6151519, 26);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        clp.setMargins(U.dp(12), 0, U.dp(12), U.navInset + U.dp(14));
        addView(controls, clp);

        hintText = U.text(c, "Загрузка…", 13.5f, Palette.alpha(0xFFFFFFFF, 0.7f));
        hintText.setGravity(Gravity.CENTER);
        hintText.setVisibility(GONE);
        stage.addView(hintText, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser || durationMs <= 0) return;
                long ms = (long) durationMs * progress / 1000L;
                posText.setText(fmt((int) ms));
                if (video.getVisibility() == VISIBLE) {
                    video.seekTo((int) ms);
                } else if (audio != null) {
                    try {
                        audio.seekTo((int) ms);
                    } catch (Throwable ignored) {
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });

        setupImageGestures();
        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                prepared = true;
                durationMs = mp.getDuration() > 0 ? mp.getDuration() : 0;
                lenText.setText(fmt(durationMs));
                hintText.setVisibility(GONE);
                fitVideo(mp.getVideoWidth(), mp.getVideoHeight());
                if (!pausedByUser) {
                    video.start();
                    playIcon.type(Icon.PAUSE);
                }
            }
        });
        video.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                playIcon.type(Icon.PLAY);
                pausedByUser = true;
                seek.setProgress(1000);
                posText.setText(fmt(durationMs));
            }
        });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                fail();
                return true;
            }
        });
    }

    // ------------------------------------------------------------ открытие

    public void open(Uri uri, String name, String type) {
        this.current = uri;
        this.mime = type == null ? "" : type;
        titleText.setText(name == null || name.isEmpty() ? "Файл" : name);
        open = true;
        prepared = false;
        pausedByUser = false;
        durationMs = 0;
        seek.setProgress(0);
        posText.setText("0:00");
        lenText.setText("0:00");
        playIcon.type(Icon.PLAY);
        hintText.setVisibility(VISIBLE);
        hintText.setText("Загрузка…");

        picture.setVisibility(GONE);
        video.setVisibility(GONE);
        audioBox.setVisibility(GONE);
        controls.setVisibility(GONE);
        release();

        setVisibility(VISIBLE);
        setAlpha(0f);
        animate().alpha(1f).setDuration(220).start();

        if (mime.startsWith("image")) {
            showImage(uri);
        } else if (mime.startsWith("video")) {
            showVideo(uri);
        } else {
            showAudio(uri);
        }
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void volume(float dy) {
        try {
            AudioManager am = (AudioManager) getContext()
                    .getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        dy > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI);
            }
        } catch (Throwable ignored) {
        }
    }

    private void brightness(float dy) {
        try {
            if (!(getContext() instanceof Activity)) return;
            Window w = ((Activity) getContext()).getWindow();
            WindowManager.LayoutParams lp = w.getAttributes();
            float cur = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
            lp.screenBrightness = Math.max(0.01f, Math.min(1f, cur + dy / 2000f));
            w.setAttributes(lp);
        } catch (Throwable ignored) {
        }
    }

    private void applySpeed(float rate) {
        if (android.os.Build.VERSION.SDK_INT < 23) return;
        try {
            android.media.PlaybackParams pp = new android.media.PlaybackParams();
            pp.setSpeed(rate);
            if (audio != null) audio.setPlaybackParams(pp);
            java.lang.reflect.Field f = VideoView.class.getDeclaredField("mMediaPlayer");
            f.setAccessible(true);
            MediaPlayer mp = (MediaPlayer) f.get(video);
            if (mp != null) mp.setPlaybackParams(pp);
        } catch (Throwable ignored) {
        }
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        if (!open) return;
        open = false;
        handler.removeCallbacks(ticker);
        animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
            @Override
            public void run() {
                setVisibility(GONE);
                release();
            }
        }).start();
        listener.onClose();
    }

    private void release() {
        try {
            video.stopPlayback();
        } catch (Throwable ignored) {
        }
        try {
            if (audio != null) {
                audio.release();
                audio = null;
            }
        } catch (Throwable ignored) {
        }
        picture.setImageDrawable(null);
    }

    // ------------------------------------------------------------ фото

    private void showImage(Uri uri) {
        controls.setVisibility(GONE);
        hintText.setVisibility(GONE);
        picture.setVisibility(VISIBLE);
        zoomScale = 1f;
        picture.setImageMatrix(new Matrix());
        try {
            Bitmap bmp = decode(uri);
            if (bmp == null) {
                fail();
                return;
            }
            picture.setImageBitmap(bmp);
            picture.post(new Runnable() {
                @Override
                public void run() {
                    resetImageMatrix();
                }
            });
        } catch (Throwable t) {
            fail();
        }
    }

    private Bitmap decode(Uri uri) throws Exception {
        ContentResolver cr = getContext().getContentResolver();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = cr.openInputStream(uri);
        BitmapFactory.decodeStream(in, null, bounds);
        if (in != null) in.close();

        int max = Math.max(getWidth(), getHeight());
        if (max <= 0) max = 1080;
        int sample = 1;
        while (bounds.outWidth / sample > max * 2 && bounds.outHeight / sample > max * 2) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        InputStream in2 = cr.openInputStream(uri);
        Bitmap bmp = BitmapFactory.decodeStream(in2, null, opts);
        if (in2 != null) in2.close();
        return bmp;
    }

    private void resetImageMatrix() {
        BitmapDrawable d = null;
        if (picture.getDrawable() instanceof BitmapDrawable) {
            d = (BitmapDrawable) picture.getDrawable();
        }
        if (d == null || d.getBitmap() == null) return;
        int bw = d.getBitmap().getWidth(), bh = d.getBitmap().getHeight();
        int vw = picture.getWidth(), vh = picture.getHeight();
        if (bw <= 0 || bh <= 0 || vw <= 0 || vh <= 0) return;
        float fit = Math.min((float) vw / bw, (float) vh / bh);
        float s = fit * zoomScale;
        float dx = (vw - bw * s) / 2f;
        float dy = (vh - bh * s) / 2f;
        Matrix m = new Matrix();
        m.postScale(s, s);
        m.postTranslate(dx, dy);
        picture.setImageMatrix(m);
    }

    private void setupImageGestures() {
        final ScaleGestureDetector scale = new ScaleGestureDetector(getContext(),
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector det) {
                        zoomScale = Math.max(1f, Math.min(6f, zoomScale * det.getScaleFactor()));
                        resetImageMatrix();
                        return true;
                    }
                });
        final long[] lastTap = {0};
        picture.setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                scale.onTouchEvent(e);
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    long now = System.currentTimeMillis();
                    if (now - lastTap[0] < 260) {
                        zoomScale = zoomScale > 1.2f ? 1f : 2.4f;
                        resetImageMatrix();
                    }
                    lastTap[0] = now;
                }
                return true;
            }
        });
    }

    // ------------------------------------------------------------ видео

    private void showVideo(Uri uri) {
        video.setVisibility(VISIBLE);
        controls.setVisibility(VISIBLE);
        try {
            video.setVideoURI(uri);
            video.requestFocus();
        } catch (Throwable t) {
            fail();
        }
    }

    private void fitVideo(int vw, int vh) {
        if (vw <= 0 || vh <= 0) return;
        int sw = stage.getWidth(), sh = stage.getHeight();
        if (sw <= 0 || sh <= 0) return;
        float aspect = (float) vw / vh;
        int w = sw, h = (int) (sw / aspect);
        if (h > sh) {
            h = sh;
            w = (int) (sh * aspect);
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) video.getLayoutParams();
        lp.width = w;
        lp.height = h;
        lp.gravity = Gravity.CENTER;
        video.setLayoutParams(lp);
    }

    // ------------------------------------------------------------ музыка

    private void showAudio(Uri uri) {
        audioBox.setVisibility(VISIBLE);
        controls.setVisibility(VISIBLE);
        audioBox.removeAllViews();

        FrameLayout art = new FrameLayout(getContext());
        art.setBackground(U.round(p.primary, 40));
        art.addView(new Icon(getContext()).type(Icon.MUSIC).color(p.onPrimary),
                new FrameLayout.LayoutParams(U.dp(64), U.dp(64), Gravity.CENTER));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(U.dp(180), U.dp(180));
        alp.gravity = Gravity.CENTER_HORIZONTAL;
        audioBox.addView(art, alp);

        TextView title = U.text(getContext(), titleText.getText().toString(), 15, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.gravity = Gravity.CENTER_HORIZONTAL;
        tlp.topMargin = U.dp(22);
        tlp.leftMargin = U.dp(30);
        tlp.rightMargin = U.dp(30);
        audioBox.addView(title, tlp);

        try {
            audio = new MediaPlayer();
            audio.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
            audio.setDataSource(getContext(), uri);
            audio.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    prepared = true;
                    durationMs = mp.getDuration() > 0 ? mp.getDuration() : 0;
                    lenText.setText(fmt(durationMs));
                    hintText.setVisibility(GONE);
                    if (!pausedByUser) {
                        mp.start();
                        playIcon.type(Icon.PAUSE);
                    }
                }
            });
            audio.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    playIcon.type(Icon.PLAY);
                    pausedByUser = true;
                    seek.setProgress(1000);
                    posText.setText(fmt(durationMs));
                }
            });
            audio.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    fail();
                    return true;
                }
            });
            audio.prepareAsync();
        } catch (Throwable t) {
            fail();
        }
    }

    // ------------------------------------------------------------ прочее

    private void toggle() {
        try {
            if (video.getVisibility() == VISIBLE) {
                if (video.isPlaying()) {
                    video.pause();
                    pausedByUser = true;
                    playIcon.type(Icon.PLAY);
                } else {
                    video.start();
                    pausedByUser = false;
                    playIcon.type(Icon.PAUSE);
                }
            } else if (audio != null) {
                if (audio.isPlaying()) {
                    audio.pause();
                    pausedByUser = true;
                    playIcon.type(Icon.PLAY);
                } else {
                    audio.start();
                    pausedByUser = false;
                    playIcon.type(Icon.PAUSE);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void syncProgress() {
        if (!prepared || durationMs <= 0) return;
        int position = 0;
        if (video.getVisibility() == VISIBLE) position = video.getCurrentPosition();
        else if (audio != null) {
            try {
                position = audio.getCurrentPosition();
            } catch (Throwable ignored) {
            }
        }
        seek.setProgress((int) Math.min(1000, position * 1000L / durationMs));
        posText.setText(fmt(position));
    }

    private void fail() {
        prepared = false;
        hintText.setVisibility(VISIBLE);
        hintText.setText("Не удалось открыть файл");
        playIcon.type(Icon.PLAY);
    }

    private static String fmt(int ms) {
        if (ms < 0) ms = 0;
        int total = ms / 1000;
        int m = total / 60, s = total % 60;
        return m + ":" + (s < 10 ? "0" + s : String.valueOf(s));
    }
}
