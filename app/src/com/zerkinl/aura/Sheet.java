package com.zerkinl.aura;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import com.zerkinl.glass.GlassView;


/** Нижняя панель: скрим, карточка со скруглёнными углами, потянуть вниз чтобы закрыть. */
public abstract class Sheet extends FrameLayout {

    protected final Palette p;
    protected final LinearLayout card;
    /** Карточка вместе со стеклом под ней: двигается и анимируется как одно целое. */
    protected final FrameLayout cardBox;
    private final GlassView glass;
    protected final View scrim;
    private boolean open;
    private float startY;
    private boolean dragging;

    public Sheet(Context c, Palette p) {
        super(c);
        this.p = p;
        setVisibility(GONE);
        setElevation(U.dpf(40));

        scrim = new View(c);
        scrim.setBackgroundColor(Palette.alpha(p.scrim, 0.55f));
        scrim.setAlpha(0f);
        addView(scrim, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        scrim.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close();
            }
        });

        cardBox = new FrameLayout(c);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        addView(cardBox, lp);

        card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(U.themedCorners("menu", p.cLowest, 30, 30, 0, 0, p));
        cardBox.addView(card, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        glass = Glass.attachSheet(cardBox, card);
        if (glass != null) {
            glass.setElevation(U.elev(16));
            glass.setRadius(U.dpf(28f));
        } else {
            card.setElevation(U.elev(16));
        }
        card.setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getY() > U.dpf(76) && !dragging) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startY = e.getRawY();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - startY;
                        if (dy > U.dpf(6)) dragging = true;
                        if (dragging) {
                            cardBox.setTranslationY(Math.max(0, dy));
                            scrim.setAlpha(Math.max(0f, 1f - dy / Math.max(1f, cardBox.getHeight())));
                        }
                        return dragging;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        if (!dragging) return false;
                        boolean gone = cardBox.getTranslationY() > U.dpf(110);
                        dragging = false;
                        if (gone) close();
                        else {
                            cardBox.animate().translationY(0f).setDuration(260)
                                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                                    .start();
                            scrim.animate().alpha(1f).setDuration(200).start();
                        }
                        return true;
                    }
                }
                return false;
            }
        });
    }

    protected void addHandle() {
        LinearLayout wrap = new LinearLayout(getContext());
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(0, U.dp(12), 0, U.dp(6));
        View h = new View(getContext());
        h.setBackground(U.round(p.outlineVariant, 2));
        wrap.addView(h, new LinearLayout.LayoutParams(U.dp(36), U.dp(4)));
        card.addView(wrap);
    }

    public boolean isOpen() {
        return open;
    }

    public void show() {
        open = true;
        // отменяем незаконченное закрытие: его withEndAction иначе спрятал бы
        // уже показанную панель
        cardBox.animate().cancel();
        setVisibility(VISIBLE);
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(280).start();
        if (glass != null) {
            // фон снимаем уже после того, как карточка получила размер
            cardBox.post(new Runnable() {
                @Override
                public void run() {
                    Glass.refresh(cardBox, glass, p.cLowest);
                }
            });
        }
        cardBox.post(new Runnable() {
            @Override
            public void run() {
                cardBox.setTranslationY(cardBox.getHeight() + U.dpf(40));
                cardBox.animate().translationY(0f)
                        .setDuration(360)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.35f))
                        .start();
            }
        });
    }

    public void close() {
        close(null);
    }

    public void close(final Runnable after) {
        if (!open) {
            if (after != null) after.run();
            return;
        }
        open = false;
        scrim.animate().alpha(0f).setDuration(220).start();
        cardBox.animate().translationY(cardBox.getHeight() + U.dpf(30))
                .setDuration(240)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f))
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (!open) {
                            setVisibility(GONE);
                            cardBox.setTranslationY(0f);
                        }
                        if (after != null) after.run();
                    }
                }).start();
    }
}
