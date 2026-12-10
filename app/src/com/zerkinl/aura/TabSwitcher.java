package com.zerkinl.aura;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Экран вкладок: карточки с миниатюрами. */
public class TabSwitcher extends FrameLayout {

    public interface Listener {
        void onPick(int index);

        void onClose(int index);

        void onNew();

        void onCloseAll();

        void onDismiss();
    }

    private final Palette p;
    private final Listener listener;
    private final LinearLayout grid;
    private final TextView title;
    private final TextView count;
    private final ScrollView scroll;
    private boolean open;

    public TabSwitcher(Context c, Palette p, Listener l) {
        super(c);
        this.p = p;
        this.listener = l;
        setVisibility(GONE);
        setClickable(true);
        setElevation(U.elev(40));

        addView(new AuraBg(c, p, Skin.current()), new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // шапка
        LinearLayout head = U.row(c);
        head.setPadding(U.dp(20), 0, U.dp(14), 0);
        title = U.bold(c, "Вкладки", 27, p.onSurface);
        title.setLetterSpacing(-0.02f);
        head.addView(title, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        count = U.text(c, "", 12.5f, p.onSurfaceVariant, true);
        count.setGravity(Gravity.CENTER);
        count.setPadding(U.dp(10), U.dp(5), U.dp(10), U.dp(5));
        count.setBackground(U.round(p.cHigh, 12));
        LinearLayout.LayoutParams cntLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        cntLp.rightMargin = U.dp(10);
        head.addView(count, cntLp);

        FrameLayout close = new FrameLayout(c);
        close.setBackground(U.round(p.cHigh, 20));
        close.addView(new Icon(c).type(Icon.CLOSE).color(p.onSurface),
                new FrameLayout.LayoutParams(U.dp(20), U.dp(20), Gravity.CENTER));
        head.addView(close, new LinearLayout.LayoutParams(U.dp(40), U.dp(40)));
        U.bg(close, U.round(p.cHigh, 20), Palette.alpha(p.onSurface, 0.1f), 20);
        Fx.press(close);
        close.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close(null);
            }
        });

        FrameLayout closeAll = new FrameLayout(c);
        closeAll.setBackground(U.round(p.cHigh, 20));
        closeAll.addView(new Icon(c).type(Icon.TRASH).color(p.onSurfaceVariant),
                new FrameLayout.LayoutParams(U.dp(18), U.dp(18), Gravity.CENTER));
        head.addView(closeAll, new LinearLayout.LayoutParams(U.dp(40), U.dp(40)));
        U.bg(closeAll, U.round(p.cHigh, 20), Palette.alpha(p.onSurface, 0.08f), 20);
        Fx.press(closeAll);
        closeAll.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onCloseAll();
            }
        });

        LinearLayout.LayoutParams hlp = U.fill();
        hlp.topMargin = U.statusInset + U.dp(14);
        hlp.bottomMargin = U.dp(14);
        col.addView(head, hlp);

        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, 0, U.dp(110));
        grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(U.dp(16), 0, U.dp(16), 0);
        scroll.addView(grid, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(scroll, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, 0, 1f));

        // кнопка новой вкладки
        LinearLayout fab = U.row(c);
        fab.setBackground(U.round(p.primaryContainer, 28));
        fab.setElevation(U.dpf(6));
        fab.setPadding(U.dp(18), U.dp(14), U.dp(22), U.dp(14));
        Icon plus = new Icon(c).type(Icon.PLUS).color(p.onPrimaryContainer);
        fab.addView(plus, new LinearLayout.LayoutParams(U.dp(20), U.dp(20)));
        TextView fl = U.text(c, "Новая вкладка", 14, p.onPrimaryContainer, true);
        LinearLayout.LayoutParams flp = U.wrap();
        flp.leftMargin = U.dp(10);
        fab.addView(fl, flp);
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        fabLp.rightMargin = U.dp(20);
        fabLp.bottomMargin = U.navInset + U.dp(12 + 64 + 18);
        addView(fab, fabLp);
        U.bg(fab, U.round(p.primaryContainer, 28), Palette.alpha(p.onPrimaryContainer, 0.12f), 28);
        Fx.press(fab);
        fab.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onNew();
            }
        });
    }

    public boolean isOpen() {
        return open;
    }

    public void show(List<Tab> tabs, int current) {
        open = true;
        animate().cancel();
        tabsRef = tabs;
        curRef = current;
        setVisibility(VISIBLE);
        refresh(tabs, current);
        setAlpha(0f);
        animate().alpha(1f).setDuration(260).start();
        title.setTranslationY(U.dpf(-14));
        title.setAlpha(0f);
        title.animate().translationY(0f).alpha(1f).setDuration(320)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    public void refresh(List<Tab> tabs, int current) {
        grid.removeAllViews();
        count.setText(tabCount(tabs.size()));
        int i = 0;
        String lastHost = null;
        while (i < tabs.size()) {
            String host = Store.host(tabs.get(i).url);
            if (host.isEmpty()) host = "Новая вкладка";
            if (!host.equals(lastHost)) {
                TextView group = U.bold(getContext(), host.toUpperCase(java.util.Locale.US),
                        12, p.onSurfaceVariant);
                group.setPadding(U.dp(4), U.dp(4), U.dp(4), U.dp(2));
                LinearLayout.LayoutParams glp = U.fill();
                glp.topMargin = U.dp(8);
                grid.addView(group, glp);
                lastHost = host;
            }
            LinearLayout row = U.row(getContext());
            row.setGravity(Gravity.TOP);
            for (int col = 0; col < 2; col++) {
                int index = i + col;
                LinearLayout.LayoutParams cellLp =
                        new LinearLayout.LayoutParams(0, U.dp(206), 1f);
                if (col == 0) cellLp.rightMargin = U.dp(6);
                else cellLp.leftMargin = U.dp(6);
                if (index < tabs.size()) {
                    View card = card(tabs.get(index), index, index == current);
                    row.addView(card, cellLp);
                    Fx.pop(card, 40L * (index % 8), 0.94f);
                } else {
                    row.addView(new View(getContext()), cellLp);
                }
            }
            LinearLayout.LayoutParams rlp = U.fill();
            rlp.topMargin = U.dp(12);
            grid.addView(row, rlp);
            i += 2;
        }
    }

    private static String tabCount(int n) {
        int mod100 = n % 100;
        int mod10 = n % 10;
        String word;
        if (mod100 >= 11 && mod100 <= 14) word = "вкладок";
        else if (mod10 == 1) word = "вкладка";
        else if (mod10 >= 2 && mod10 <= 4) word = "вкладки";
        else word = "вкладок";
        return n + " " + word;
    }

    private View card(final Tab t, final int index, boolean current) {
        Context c = getContext();
        final FrameLayout card = new FrameLayout(c);
        card.setBackground(U.round(p.cHigh, 24));
        card.setClipToOutline(true);
        int h = U.dp(206);

        Bitmap thumb = t.thumb;
        if (thumb == null && t.page != null && t.page.getWidth() > 0) {
            // 160 dp хватает: при 220 dp на каждую вкладку уходило ~1,6 МБ
            thumb = Fx.thumb(t.page, U.dp(160), h);
            t.thumb = thumb;
        }

        if (thumb != null) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(thumb);
            card.addView(iv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        } else {
            FrameLayout ph = new FrameLayout(c);
            ph.setBackgroundColor(p.primaryContainer);
            TextView big = U.bold(c, t.isHome() ? "А" : letter(t), 44,
                    Palette.alpha(p.onPrimaryContainer, 0.55f));
            big.setGravity(Gravity.CENTER);
            ph.addView(big, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            card.addView(ph, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        // затемнение снизу
        View shade = new View(c);
        shade.setBackground(new android.graphics.drawable.Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas cv) {
                int w = getBounds().width(), hh = getBounds().height();
                paint.setShader(new LinearGradient(0, hh * 0.38f, 0, hh,
                        new int[]{0x00000000, 0x88000000, 0xF0000000}, new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP));
                cv.drawRect(0, 0, w, hh, paint);
            }

            @Override
            public void setAlpha(int alpha) {
            }

            @Override
            public void setColorFilter(android.graphics.ColorFilter cf) {
            }

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        });
        card.addView(shade, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // подпись
        LinearLayout foot = U.row(c);
        foot.setPadding(U.dp(12), U.dp(10), U.dp(12), U.dp(12));
        FrameLayout dot = new FrameLayout(c);
        dot.setBackground(U.round(0x33FFFFFF, 9));
        if (t.icon != null) {
            ImageView fav = new ImageView(c);
            fav.setImageBitmap(t.icon);
            fav.setScaleType(ImageView.ScaleType.CENTER_CROP);
            dot.addView(fav, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        } else {
            TextView lt = U.bold(c, t.isHome() ? "А" : letter(t), 9, 0xFFFFFFFF);
            lt.setGravity(Gravity.CENTER);
            dot.addView(lt, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }
        foot.addView(dot, new LinearLayout.LayoutParams(U.dp(18), U.dp(18)));

        LinearLayout txt = U.col(c);
        TextView name = U.text(c, t.displayTitle(), 12.5f, 0xFFFFFFFF, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setLineSpacing(U.dpf(1), 1f);
        name.setShadowLayer(U.dpf(3), 0, U.dpf(1), 0x99000000);
        txt.addView(name);
        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = U.dp(8);
        foot.addView(txt, txtLp);

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        card.addView(foot, flp);

        // крестик
        FrameLayout x = new FrameLayout(c);
        x.setBackground(U.round(0x66000000, 13));
        x.addView(new Icon(c).type(Icon.CLOSE).color(0xFFFFFFFF).stroke(1.8f),
                new FrameLayout.LayoutParams(U.dp(14), U.dp(14), Gravity.CENTER));
        FrameLayout.LayoutParams xlp = new FrameLayout.LayoutParams(U.dp(26), U.dp(26),
                Gravity.TOP | Gravity.END);
        xlp.topMargin = U.dp(9);
        xlp.rightMargin = U.dp(9);
        card.addView(x, xlp);
        Fx.press(x);
        x.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onClose(index);
            }
        });

        if (current) {
            View edge = new View(c);
            edge.setBackground(U.strokeRound(0, 24, 2f, p.primary));
            card.addView(edge, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        card.setOnTouchListener(new OnTouchListener() {
            float x0, y0;
            boolean swiped;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    x0 = e.getX();
                    y0 = e.getY();
                    swiped = false;
                    Fx.scaleTo(card, 0.97f, 900f, 90f);
                    return false;
                }
                if (e.getActionMasked() == MotionEvent.ACTION_MOVE && !swiped) {
                    float dx = e.getX() - x0;
                    float dy = e.getY() - y0;
                    if (Math.abs(dx) > U.dpf(64) && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                        swiped = true;
                        listener.onClose(index);
                        return true;
                    }
                }
                if (e.getActionMasked() == MotionEvent.ACTION_UP
                        || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    Fx.scaleTo(card, 1f, 380f, 22f);
                }
                return false;
            }
        });
        card.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onPick(index);
            }
        });
        return card;
    }

    private String letter(Tab t) {
        String h = Store.host(t.url);
        if (h.isEmpty()) {
            String title = t.displayTitle();
            return title.isEmpty() ? "А" : title.substring(0, 1).toUpperCase();
        }
        return h.substring(0, 1).toUpperCase();
    }

    public void close(final Runnable after) {
        if (!open) {
            if (after != null) after.run();
            return;
        }
        open = false;
        animate().alpha(0f).setDuration(200).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (!open) setVisibility(GONE);
                if (after != null) after.run();
            }
        }).start();
    }

    private List<Tab> tabsRef;
    private int curRef;

    public void refresh() {
        if (!open || tabsRef == null) return;
        refresh(tabsRef, curRef);
    }
}
