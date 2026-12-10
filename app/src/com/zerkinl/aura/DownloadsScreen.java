package com.zerkinl.aura;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Загрузки: свой менеджер, живой прогресс, скорость, превью, даты и удаление. */
public class DownloadsScreen extends FrameLayout {

    public interface Listener {
        void onClose();

        void onOpenTab(String url);

        void onOpenMedia(Uri uri, String name, String mime);
    }

    private final Palette p;
    private final Listener listener;
    private final LinearLayout list;
    private final LinearLayout emptyBox;
    private final TextView subtitle;
    private final TextView speedView;
    private final TextView queueButton;
    private final ScrollView scroll;

    private final Map<Long, Bar> bars = new HashMap<>();
    private final Map<Long, TextView> statuses = new HashMap<>();
    private final Map<Long, Integer> lastStatus = new HashMap<>();
    /** id → [скачано, время тика, байт/с]. */
    private final Map<Long, long[]> speeds = new HashMap<>();
    private final Map<Long, Bitmap> thumbs = new HashMap<>();
    private final Set<Long> thumbLoading = new HashSet<>();
    private final Set<Long> thumbFailed = new HashSet<>();

    private View confirm;
    private boolean open;
    private boolean ticking;

    public DownloadsScreen(Context c, Palette p, Listener l) {
        super(c);
        this.p = p;
        this.listener = l;
        setVisibility(GONE);
        setBackgroundColor(p.background);
        setElevation(U.dpf(40));

        LinearLayout col = U.col(c);
        addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout head = U.row(c);
        head.setPadding(U.dp(12), 0, U.dp(16), 0);

        FrameLayout back = new FrameLayout(c);
        back.addView(new Icon(c).type(Icon.BACK).color(p.onSurface),
                new FrameLayout.LayoutParams(U.dp(21), U.dp(21), Gravity.CENTER));
        head.addView(back, new LinearLayout.LayoutParams(U.dp(44), U.dp(44)));
        U.bg(back, U.round(0, 22), Palette.alpha(p.onSurface, 0.08f), 22);
        Fx.press(back);
        back.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close();
            }
        });

        LinearLayout titles = U.col(c);
        TextView t = U.bold(c, "Загрузки", 24, p.onSurface);
        t.setLetterSpacing(-0.01f);
        titles.addView(t);
        subtitle = U.text(c, "", 12.5f, p.onSurfaceVariant);
        LinearLayout.LayoutParams slp = U.wrap();
        slp.topMargin = U.dp(2);
        titles.addView(subtitle, slp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = U.dp(8);
        head.addView(titles, tlp);

        queueButton = U.text(c, "Пауза", 12, p.primary, true);
        queueButton.setGravity(Gravity.CENTER);
        queueButton.setPadding(U.dp(8), U.dp(5), U.dp(8), U.dp(5));
        queueButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if ("Пауза".equals(queueButton.getText().toString())) {
                    AuraDownloads.get().pauseAll();
                } else {
                    AuraDownloads.get().resumeAll();
                    startService();
                }
                update();
            }
        });
        head.addView(queueButton, U.wrap());

        speedView = U.text(c, "", 12.5f, p.primary, true);
        speedView.setGravity(Gravity.END);
        speedView.setPadding(U.dp(10), U.dp(5), U.dp(10), U.dp(5));
        speedView.setBackground(U.round(Palette.alpha(p.primary, 0.12f), 14));
        speedView.setVisibility(GONE);
        LinearLayout.LayoutParams svlp = U.wrap();
        svlp.leftMargin = U.dp(4);
        head.addView(speedView, svlp);

        FrameLayout clear = new FrameLayout(c);
        clear.addView(new Icon(c).type(Icon.TRASH).color(p.onSurfaceVariant),
                new FrameLayout.LayoutParams(U.dp(19), U.dp(19), Gravity.CENTER));
        head.addView(clear, new LinearLayout.LayoutParams(U.dp(42), U.dp(42)));
        U.bg(clear, U.round(0, 21), Palette.alpha(p.onSurface, 0.08f), 21);
        Fx.press(clear);
        clear.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                askClearHistory();
            }
        });

        LinearLayout.LayoutParams hlp = U.fill();
        hlp.topMargin = U.statusInset + U.dp(10);
        hlp.bottomMargin = U.dp(8);
        col.addView(head, hlp);

        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setPadding(0, 0, 0, U.dp(40));
        list = U.col(c);
        list.setPadding(U.dp(14), 0, U.dp(14), 0);
        scroll.addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(scroll, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        emptyBox = U.col(c);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setVisibility(GONE);
        emptyBox.setPadding(U.dp(30), U.dp(90), U.dp(30), 0);
        addView(emptyBox, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    public boolean isOpen() {
        return open;
    }

    public void open() {
        if (open) {
            // уже открыто: обновляем содержимое, а не плодим вторую цепочку тиков
            rebuild();
            if (!ticking) {
                ticking = true;
                tick();
            }
            return;
        }
        open = true;
        animate().cancel(); // незаконченное закрытие иначе спрячет экран
        setVisibility(VISIBLE);
        setAlpha(0f);
        setTranslationY(U.dpf(26));
        animate().alpha(1f).translationY(0f).setDuration(300)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
        rebuild();
        ticking = true;
        tick();
    }

    public void close() {
        if (!open) return;
        open = false;
        ticking = false;
        removeCallbacks(tickRun);
        dismissConfirmNow();
        animate().alpha(0f).translationY(U.dpf(20)).setDuration(220)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (!open) setVisibility(GONE);
                    }
                }).start();
        listener.onClose();
    }

    private final Runnable tickRun = new Runnable() {
        @Override
        public void run() {
            tick();
        }
    };

    private void tick() {
        if (!ticking) return;
        update();
        postDelayed(tickRun, 800);
    }

    private List<AuraDownloads.Entry> query() {
        return AuraDownloads.get().list();
    }

    private void rebuild() {
        rebuild(false);
    }

    private void rebuild(boolean keepScroll) {
        final int sy = scroll.getScrollY();
        list.removeAllViews();
        bars.clear();
        statuses.clear();
        lastStatus.clear();
        emptyBox.removeAllViews();

        List<AuraDownloads.Entry> items = query();
        updateSummary(items);
        if (items.isEmpty()) {
            buildEmpty();
            return;
        }
        emptyBox.setVisibility(GONE);
        for (AuraDownloads.Entry e : items) {
            list.addView(row(e), U.fill());
            lastStatus.put(e.id, e.status);
        }
        if (keepScroll) {
            scroll.post(new Runnable() {
                @Override
                public void run() {
                    scroll.scrollTo(0, sy);
                }
            });
        }
    }

    private static String filesCount(int n) {
        int mod100 = n % 100;
        int mod10 = n % 10;
        String word;
        if (mod100 >= 11 && mod100 <= 14) word = "файлов";
        else if (mod10 == 1) word = "файл";
        else if (mod10 >= 2 && mod10 <= 4) word = "файла";
        else word = "файлов";
        return n + " " + word;
    }

    private void buildEmpty() {
        emptyBox.setVisibility(VISIBLE);
        FrameLayout circle = new FrameLayout(getContext());
        circle.setBackground(U.round(p.cHigh, 42));
        circle.addView(new Icon(getContext()).type(Icon.DOWNLOAD).color(p.onSurfaceVariant),
                new FrameLayout.LayoutParams(U.dp(34), U.dp(34), Gravity.CENTER));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(U.dp(84), U.dp(84));
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyBox.addView(circle, clp);

        TextView t = U.bold(getContext(), "Ничего не качали", 19, p.onSurface);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = U.wrap();
        tlp.topMargin = U.dp(18);
        tlp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyBox.addView(t, tlp);

        TextView s = U.text(getContext(), "Скачанные файлы появятся здесь", 13.5f, p.onSurfaceVariant);
        s.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = U.wrap();
        slp.topMargin = U.dp(8);
        slp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyBox.addView(s, slp);
    }

    private void update() {
        List<AuraDownloads.Entry> items = query();
        if (items.isEmpty()) {
            if (!statuses.isEmpty()) rebuild();
            return;
        }
        boolean mismatch = false;
        for (AuraDownloads.Entry e : items) {
            Integer st = lastStatus.get(e.id);
            if (st == null || st.intValue() != e.status || !statuses.containsKey(e.id)) {
                mismatch = true;
                break;
            }
        }
        if (!mismatch && statuses.size() != items.size()) mismatch = true;
        if (mismatch) {
            rebuild(true);
            return;
        }
        for (AuraDownloads.Entry e : items) {
            if (e.status == AuraDownloads.RUNNING) trackSpeed(e);
            else speeds.remove(e.id);
            Bar b = bars.get(e.id);
            TextView s = statuses.get(e.id);
            if (b != null) {
                float frac = e.total > 0 ? (float) e.done / e.total : 0f;
                b.setFraction(frac);
            }
            if (s != null) s.setText(statusText(e));
        }
        updateSummary(items);
    }

    private void updateSummary(List<AuraDownloads.Entry> items) {
        int running = 0;
        long bps = 0;
        long remain = 0;
        for (AuraDownloads.Entry e : items) {
            if (e.status != AuraDownloads.RUNNING) continue;
            running++;
            bps += speedOf(e.id);
            if (e.total > e.done) remain += e.total - e.done;
        }
        if (items.isEmpty()) {
            subtitle.setText("пока пусто");
        } else {
            String sub = filesCount(items.size());
            if (running > 0) {
                sub += " · " + running + " качается";
                if (bps > 1024) sub += " · осталось ~" + etaText(remain / bps);
            }
            subtitle.setText(sub);
        }
        queueButton.setText(running > 0 ? "Пауза" : "Продолжить");
        if (bps > 1024) {
            speedView.setVisibility(VISIBLE);
            speedView.setText(size(bps) + "/с");
        } else {
            speedView.setVisibility(GONE);
        }
    }

    private static String etaText(long sec) {
        if (sec <= 0) return "0 с";
        if (sec < 60) return Math.round(sec) + " с";
        long m = sec / 60;
        long s = sec % 60;
        if (m < 60) return m + " мин " + s + " с";
        return (m / 60) + " ч " + (m % 60) + " мин";
    }

    private void trackSpeed(AuraDownloads.Entry e) {
        long now = System.currentTimeMillis();
        long[] st = speeds.get(e.id);
        if (st == null) {
            speeds.put(e.id, new long[]{e.done, now, 0});
            return;
        }
        long dt = now - st[1];
        if (dt < 300) return;
        long db = e.done - st[0];
        if (db > 0) {
            long inst = db * 1000 / dt;
            st[2] = st[2] <= 0 ? inst : (long) (st[2] * 0.55 + inst * 0.45);
        } else if (db < 0) {
            st[2] = 0;
        }
        st[0] = e.done;
        st[1] = now;
    }

    private long speedOf(long id) {
        long[] st = speeds.get(id);
        return st == null ? 0 : st[2];
    }

    private View row(final AuraDownloads.Entry e) {
        final Context c = getContext();
        LinearLayout box = U.col(c);
        box.setPadding(U.dp(10), U.dp(10), U.dp(6), U.dp(10));

        LinearLayout top = U.row(c);

        boolean image = "image".equals(mediaKind(e));
        FrameLayout ic = new FrameLayout(c);
        ic.setBackground(U.round(tintFor(e.mime), 14));
        ic.setClipToOutline(true);
        ic.addView(new Icon(c).type(iconFor(e)).color(p.onPrimaryContainer),
                new FrameLayout.LayoutParams(U.dp(21), U.dp(21), Gravity.CENTER));
        if (image && e.status == AuraDownloads.SUCCESSFUL) {
            ImageView thumb = new ImageView(c);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setTag(Long.valueOf(e.id));
            thumb.setAlpha(0f);
            ic.addView(thumb, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            loadThumb(e, thumb);
        }
        top.addView(ic, new LinearLayout.LayoutParams(U.dp(46), U.dp(46)));

        LinearLayout txt = U.col(c);
        TextView name = U.text(c, e.name == null ? "Файл" : e.name, 14, p.onSurface, true);
        U.singleLine(name);
        txt.addView(name);
        TextView status = U.text(c, statusText(e), 12, p.onSurfaceVariant);
        U.singleLine(status);
        LinearLayout.LayoutParams slp = U.wrap();
        slp.topMargin = U.dp(2);
        txt.addView(status, slp);
        statuses.put(e.id, status);
        String date = dateText(e.time);
        if (!date.isEmpty()) {
            TextView when = U.text(c, date, 11.5f, Palette.alpha(p.onSurfaceVariant, 0.8f));
            U.singleLine(when);
            LinearLayout.LayoutParams wlp = U.wrap();
            wlp.topMargin = U.dp(3);
            txt.addView(when, wlp);
        }
        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = U.dp(12);
        top.addView(txt, txtLp);

        if (e.status == AuraDownloads.SUCCESSFUL) {
            top.addView(action(mediaKind(e) != null ? Icon.PLAY : Icon.OPEN, new Runnable() {
                @Override
                public void run() {
                    openFile(e);
                }
            }), actionLp());
        } else if (e.status == AuraDownloads.RUNNING) {
            top.addView(action(Icon.PAUSE, new Runnable() {
                @Override
                public void run() {
                    AuraDownloads.get().pause(e.id);
                    update();
                }
            }), actionLp());
        } else if (e.status == AuraDownloads.PAUSED) {
            top.addView(action(Icon.PLAY, new Runnable() {
                @Override
                public void run() {
                    AuraDownloads.get().resume(e.id);
                    startService();
                    update();
                }
            }), actionLp());
        }
        top.addView(action(Icon.TRASH, new Runnable() {
            @Override
            public void run() {
                askDelete(e);
            }
        }), actionLp());

        box.addView(top);

        if (e.status == AuraDownloads.RUNNING || e.status == AuraDownloads.PENDING) {
            Bar b = new Bar(c, p);
            b.setFraction(e.total > 0 ? (float) e.done / e.total : 0f);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, U.dp(4));
            blp.leftMargin = U.dp(58);
            blp.rightMargin = U.dp(8);
            blp.topMargin = U.dp(8);
            box.addView(b, blp);
            bars.put(e.id, b);
        }

        U.bg(box, U.round(0, 24), Palette.alpha(p.onSurface, 0.06f), 24);
        box.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (e.status == AuraDownloads.SUCCESSFUL) openFile(e);
            }
        });
        return box;
    }

    private View action(int icon, final Runnable run) {
        Context c = getContext();
        FrameLayout f = new FrameLayout(c);
        f.addView(new Icon(c).type(icon).color(p.onSurfaceVariant),
                new FrameLayout.LayoutParams(U.dp(16), U.dp(16), Gravity.CENTER));
        U.bg(f, U.round(0, 18), Palette.alpha(p.onSurface, 0.08f), 18);
        Fx.press(f);
        f.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                run.run();
            }
        });
        return f;
    }

    private LinearLayout.LayoutParams actionLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(U.dp(36), U.dp(36));
        lp.leftMargin = U.dp(4);
        return lp;
    }

    private void loadThumb(final AuraDownloads.Entry e, final ImageView iv) {
        Bitmap cached = thumbs.get(e.id);
        if (cached != null) {
            iv.setImageBitmap(cached);
            iv.setAlpha(1f);
            return;
        }
        if (thumbLoading.contains(e.id) || thumbFailed.contains(e.id)) return;
        thumbLoading.add(e.id);
        final int target = U.dp(92);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Bitmap b = decodeThumb(e, target);
                post(new Runnable() {
                    @Override
                    public void run() {
                        thumbLoading.remove(e.id);
                        if (b == null) {
                            thumbFailed.add(e.id);
                            return;
                        }
                        thumbs.put(e.id, b);
                        Object tag = iv.getTag();
                        if (tag instanceof Long && ((Long) tag).longValue() == e.id) {
                            iv.setImageBitmap(b);
                            iv.animate().alpha(1f).setDuration(180).start();
                        }
                    }
                });
            }
        }).start();
    }

    private Bitmap decodeThumb(AuraDownloads.Entry e, int target) {
        InputStream in = null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            if (e.path != null) {
                BitmapFactory.decodeFile(e.path, o);
            } else if (e.uri != null) {
                in = getContext().getContentResolver().openInputStream(e.uri);
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, o);
                in.close();
                in = null;
            } else {
                return null;
            }
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= target && o.outHeight / (sample * 2) >= target) {
                sample *= 2;
            }
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            if (e.path != null) return BitmapFactory.decodeFile(e.path, d);
            in = getContext().getContentResolver().openInputStream(e.uri);
            if (in == null) return null;
            Bitmap b = BitmapFactory.decodeStream(in, null, d);
            in.close();
            in = null;
            return b;
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private String statusText(AuraDownloads.Entry e) {
        switch (e.status) {
            case AuraDownloads.SUCCESSFUL:
                return "Готово" + (e.total > 0 ? " · " + size(e.total) : "");
            case AuraDownloads.RUNNING: {
                StringBuilder sb = new StringBuilder();
                if (e.total > 0) {
                    sb.append(Math.round(100f * e.done / e.total)).append('%');
                    sb.append(" · ").append(size(e.done)).append(" из ").append(size(e.total));
                } else if (e.done > 0) {
                    sb.append("Скачивается · ").append(size(e.done));
                } else {
                    sb.append("Скачивается");
                }
                return sb.toString();
            }
            case AuraDownloads.PENDING:
                return "В очереди";
            case AuraDownloads.PAUSED: {
                String s = "На паузе";
                if (e.total > 0) {
                    s += " · " + Math.round(100f * e.done / e.total) + "%";
                } else if (e.done > 0) {
                    s += " · " + size(e.done);
                }
                return s;
            }
            case AuraDownloads.CANCELLED:
                return "Отменено";
            default:
                if (e.error != null && !e.error.isEmpty()) {
                    return "Ошибка · " + U.ellipsize(e.error, 26);
                }
                return "Ошибка загрузки";
        }
    }

    private static String size(long bytes) {
        if (bytes <= 0) return "0 Б";
        String[] u = {"Б", "КБ", "МБ", "ГБ"};
        int i = 0;
        double v = bytes;
        while (v >= 1024 && i < 3) {
            v /= 1024;
            i++;
        }
        return (v >= 10 || i == 0 ? Math.round(v) : Math.round(v * 10) / 10.0) + " " + u[i];
    }

    /** «Сегодня, 16:20», «Вчера, 09:05», «12 ноя, 18:40». */
    private static String dateText(long t) {
        if (t <= 0) return "";
        Calendar now = Calendar.getInstance();
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(t);
        String hm = String.format(Locale.getDefault(), "%02d:%02d",
                d.get(Calendar.HOUR_OF_DAY), d.get(Calendar.MINUTE));
        if (sameDay(now, d)) return "Сегодня, " + hm;
        Calendar y = (Calendar) now.clone();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(y, d)) return "Вчера, " + hm;
        String[] months = {"янв", "фев", "мар", "апр", "мая", "июн",
                "июл", "авг", "сен", "окт", "ноя", "дек"};
        String date = d.get(Calendar.DAY_OF_MONTH) + " " + months[d.get(Calendar.MONTH)];
        if (d.get(Calendar.YEAR) != now.get(Calendar.YEAR)) {
            date += " " + d.get(Calendar.YEAR);
        }
        return date + ", " + hm;
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private int tintFor(String mime) {
        if (mime == null) return p.secondaryContainer;
        if (mime.startsWith("image")) return p.tertiaryContainer;
        if (mime.startsWith("video")) return p.secondaryContainer;
        if (mime.startsWith("audio")) return p.primaryContainer;
        return p.cHigh;
    }

    private static String mediaKind(AuraDownloads.Entry e) {
        String m = e.mime == null ? "" : e.mime.toLowerCase(Locale.US);
        if (m.startsWith("image")) return "image";
        if (m.startsWith("video")) return "video";
        if (m.startsWith("audio")) return "audio";
        String t = e.name == null ? "" : e.name.toLowerCase(Locale.US);
        if (t.matches(".*\\.(jpg|jpeg|png|gif|webp|bmp|heic|heif)$")) return "image";
        if (t.matches(".*\\.(mp4|mkv|webm|mov|3gp|avi|m4v|ts)$")) return "video";
        if (t.matches(".*\\.(mp3|m4a|aac|ogg|oga|opus|wav|flac|wma|amr)$")) return "audio";
        return null;
    }

    private int iconFor(AuraDownloads.Entry e) {
        String kind = mediaKind(e);
        if ("image".equals(kind)) return Icon.IMAGE;
        if ("video".equals(kind)) return Icon.PLAY;
        if ("audio".equals(kind)) return Icon.MUSIC;
        String m = e.mime == null ? "" : e.mime;
        if (m.startsWith("text") || m.contains("pdf")) return Icon.GLOBE;
        return Icon.DOWNLOAD;
    }

    private void openFile(AuraDownloads.Entry e) {
        try {
            Uri uri = e.uri;
            if (e.path != null) {
                uri = Uri.parse("content://" + DownloadFileProvider.AUTHORITY + "/"
                        + Uri.encode(e.name == null ? "file" : e.name));
            }
            if (uri == null) return;
            String kind = mediaKind(e);
            if (kind != null) {
                listener.onOpenMedia(uri, e.name, kind + "/*");
                return;
            }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, e.mime == null ? "*/*" : e.mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        } catch (Throwable t) {
            toast("Нечем открыть этот файл");
        }
    }

    private void askDelete(final AuraDownloads.Entry e) {
        confirm("Удалить файл?",
                (e.name == null ? "Файл" : e.name)
                        + "\nЗапись и сам файл будут удалены с телефона.",
                "Удалить",
                new Runnable() {
                    @Override
                    public void run() {
                        AuraDownloads.get().remove(e.id, true);
                        thumbs.remove(e.id);
                        speeds.remove(e.id);
                        rebuild();
                        toast("Удалено");
                    }
                });
    }

    private void askClearHistory() {
        confirm("Очистить историю?",
                "Записи исчезнут из списка, но сами файлы останутся на телефоне.",
                "Очистить",
                new Runnable() {
                    @Override
                    public void run() {
                        AuraDownloads.get().clearHistory();
                        thumbs.clear();
                        speeds.clear();
                        rebuild();
                        toast("История загрузок очищена");
                    }
                });
    }

    private void confirm(String titleText, String message, String actionText, final Runnable run) {
        dismissConfirmNow();
        Context c = getContext();
        final FrameLayout layer = new FrameLayout(c);
        layer.setBackgroundColor(Palette.alpha(p.scrim, 0.5f));
        layer.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissConfirm();
            }
        });

        LinearLayout card = U.col(c);
        card.setBackground(U.round(p.cLow, 26));
        card.setElevation(U.elev(30));
        card.setClickable(true);
        card.setPadding(U.dp(20), U.dp(18), U.dp(20), U.dp(14));

        TextView title = U.bold(c, titleText, 18, p.onSurface);
        card.addView(title);

        TextView text = U.text(c, message, 13.5f, p.onSurfaceVariant);
        text.setLineSpacing(U.dpf(2), 1f);
        LinearLayout.LayoutParams nlp = U.wrap();
        nlp.topMargin = U.dp(8);
        card.addView(text, nlp);

        LinearLayout buttons = U.row(c);
        buttons.setGravity(Gravity.END);
        LinearLayout.LayoutParams blp = U.fill();
        blp.topMargin = U.dp(16);
        card.addView(buttons, blp);

        TextView cancel = U.text(c, "Отмена", 14, p.onSurfaceVariant, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(U.dp(16), U.dp(11), U.dp(16), U.dp(11));
        U.bg(cancel, U.round(0, 22), Palette.alpha(p.onSurface, 0.08f), 22);
        Fx.press(cancel);
        cancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissConfirm();
            }
        });
        buttons.addView(cancel, U.wrap());

        TextView go = U.text(c, actionText, 14, p.onErrorContainer, true);
        go.setGravity(Gravity.CENTER);
        go.setPadding(U.dp(18), U.dp(11), U.dp(18), U.dp(11));
        U.bg(go, U.round(p.errorContainer, 22), Palette.alpha(p.onErrorContainer, 0.14f), 22);
        Fx.press(go);
        go.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissConfirmNow();
                run.run();
            }
        });
        LinearLayout.LayoutParams dlp = U.wrap();
        dlp.leftMargin = U.dp(8);
        buttons.addView(go, dlp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        clp.setMargins(U.dp(28), 0, U.dp(28), 0);
        layer.addView(card, clp);
        addView(layer, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        confirm = layer;
        layer.setAlpha(0f);
        layer.animate().alpha(1f).setDuration(180).start();
        Fx.pop(card, 0, 0.94f);
    }

    public boolean dismissConfirm() {
        if (confirm == null) return false;
        final View v = confirm;
        confirm = null;
        v.animate().alpha(0f).setDuration(140).withEndAction(new Runnable() {
            @Override
            public void run() {
                removeView(v);
            }
        }).start();
        return true;
    }

    private void dismissConfirmNow() {
        if (confirm == null) return;
        View v = confirm;
        confirm = null;
        removeView(v);
    }

    private void toast(String text) {
        if (getContext() instanceof MainActivity) {
            ((MainActivity) getContext()).toast(text);
        }
    }

    private void startService() {
        try {
            Intent i = new Intent(getContext(), DownloadService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                getContext().startForegroundService(i);
            } else {
                getContext().startService(i);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Тонкая полоска прогресса со скруглёнными концами. */
    static class Bar extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint track = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rect = new android.graphics.RectF();
        private float frac;

        Bar(Context c, Palette p) {
            super(c);
            paint.setColor(p.primary);
            track.setColor(Palette.alpha(p.primary, 0.16f));
        }

        void setFraction(float f) {
            frac = Math.max(0, Math.min(1, f));
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            float h = getHeight();
            float r = h / 2f;
            rect.set(0, 0, getWidth(), h);
            c.drawRoundRect(rect, r, r, track);
            float w = Math.max(h, getWidth() * frac);
            rect.set(0, 0, w, h);
            c.drawRoundRect(rect, r, r, paint);
        }
    }
}
