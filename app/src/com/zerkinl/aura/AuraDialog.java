package com.zerkinl.aura;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Диалоги в стиле Ауры: темы и скины применяются так же, как к остальному UI. */
public final class AuraDialog {

    public interface Input {
        void on(String value);
    }

    public interface TwoInputs {
        void on(String first, String second);
    }

    private AuraDialog() {
    }

    private static ViewGroup root(Context c) {
        if (c instanceof Activity) {
            View v = ((Activity) c).findViewById(android.R.id.content);
            if (v instanceof ViewGroup) return (ViewGroup) v;
        }
        return null;
    }

    private static FrameLayout layer(Context c, Palette p, final ViewGroup host) {
        FrameLayout l = new FrameLayout(c);
        l.setBackgroundColor(Palette.alpha(p.scrim, 0.6f));
        l.setClickable(true);
        l.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.removeView(l);
            }
        });
        host.addView(l, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return l;
    }

    private static LinearLayout card(Context c, Palette p) {
        LinearLayout box = U.col(c);
        box.setBackground(U.themedCorners("menu", p.cLowest, 28, 28, 28, 28, p));
        box.setElevation(U.elev(30));
        box.setPadding(U.dp(22), U.dp(20), U.dp(22), U.dp(16));
        return box;
    }

    private static void attach(Context c, Palette p, ViewGroup host, FrameLayout layer,
                               LinearLayout box) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        lp.setMargins(U.dp(24), 0, U.dp(24), 0);
        layer.addView(box, lp);
        layer.setAlpha(0f);
        layer.animate().alpha(1f).setDuration(180).start();
        box.setAlpha(0f);
        box.setScaleX(0.94f);
        box.setScaleY(0.94f);
        box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    private static TextView button(Context c, Palette p, String label, boolean primary,
                                   final Runnable action) {
        TextView t = U.text(c, label, 14.5f,
                primary ? p.onPrimary : p.onSurfaceVariant, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(U.dp(18), U.dp(12), U.dp(18), U.dp(12));
        U.bg(t, U.round(primary ? p.primary : p.cHigh, 22),
                Palette.alpha(primary ? p.onPrimary : p.onSurface, 0.1f), 22);
        Fx.press(t);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return t;
    }

    private static EditText field(Context c, Palette p, String hint, int type) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(Palette.alpha(p.onSurfaceVariant, 0.8f));
        e.setTextColor(p.onSurface);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setBackground(U.round(p.cHigh, 20));
        e.setPadding(U.dp(14), U.dp(12), U.dp(14), U.dp(12));
        return e;
    }

    public static void input(Context c, Palette p, String title, String message,
                             String hint, int type, final Input callback) {
        ViewGroup host = root(c);
        if (host == null) return;
        FrameLayer holder = new FrameLayer(c, p, host);
        final EditText value = field(c, p, hint, type);
        value.setGravity(Gravity.CENTER);
        holder.box.addView(U.bold(c, title, 19, p.onSurface));
        if (message != null && !message.isEmpty()) {
            TextView m = U.text(c, message, 12.5f, p.onSurfaceVariant);
            LinearLayout.LayoutParams lp = U.wrap();
            lp.topMargin = U.dp(6);
            holder.box.addView(m, lp);
        }
        LinearLayout.LayoutParams vlp = U.fill();
        vlp.topMargin = U.dp(16);
        holder.box.addView(value, vlp);
        holder.actions(callback == null ? null : new Runnable() {
            @Override
            public void run() {
                callback.on(value.getText().toString());
            }
        });
    }

    public static void two(Context c, Palette p, String title,
                           final TwoInputs callback) {
        ViewGroup host = root(c);
        if (host == null) return;
        FrameLayer holder = new FrameLayer(c, p, host);
        final EditText first = field(c, p, "Название",
                InputType.TYPE_CLASS_TEXT);
        final EditText second = field(c, p, "https://site.ru/search?q={q}",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        holder.box.addView(U.bold(c, title, 19, p.onSurface));
        LinearLayout.LayoutParams a = U.fill();
        a.topMargin = U.dp(14);
        holder.box.addView(first, a);
        LinearLayout.LayoutParams b = U.fill();
        b.topMargin = U.dp(8);
        holder.box.addView(second, b);
        holder.actions(new Runnable() {
            @Override
            public void run() {
                callback.on(first.getText().toString(), second.getText().toString());
            }
        });
    }

    /** Диалог подтверждения с двумя своими кнопками. */
    public static void confirm(Context c, Palette p, String title, String message,
                               final Runnable yes, final Runnable no) {
        ViewGroup host = root(c);
        if (host == null) return;
        final FrameLayer holder = new FrameLayer(c, p, host);
        holder.box.addView(U.bold(c, title, 19, p.onSurface));
        TextView msg = U.text(c, message, 14, p.onSurfaceVariant, false);
        LinearLayout.LayoutParams mp = U.fill();
        mp.topMargin = U.dp(10);
        holder.box.addView(msg, mp);
        LinearLayout row = U.row(c);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams lp = U.fill();
        lp.topMargin = U.dp(16);
        holder.box.addView(row, lp);
        row.addView(button(c, p, "Остаться", false, new Runnable() {
            @Override
            public void run() {
                ((ViewGroup) holder.layer.getParent()).removeView(holder.layer);
                if (no != null) no.run();
            }
        }));
        LinearLayout.LayoutParams yp = U.wrap();
        yp.leftMargin = U.dp(8);
        row.addView(button(c, p, "Уйти", true, new Runnable() {
            @Override
            public void run() {
                ((ViewGroup) holder.layer.getParent()).removeView(holder.layer);
                if (yes != null) yes.run();
            }
        }), yp);
    }

    public static void error(Context c, Palette p, String title, String message,
                             final Runnable retry) {
        ViewGroup host = root(c);
        if (host == null) return;
        FrameLayer holder = new FrameLayer(c, p, host);
        holder.box.addView(U.bold(c, title, 19, p.onErrorContainer));
        TextView m = U.text(c, message, 13.5f, p.onSurfaceVariant);
        LinearLayout.LayoutParams lp = U.wrap();
        lp.topMargin = U.dp(8);
        holder.box.addView(m, lp);
        holder.actions(retry == null ? null : new Runnable() {
            @Override
            public void run() {
                retry.run();
            }
        });
    }

    /** Обёртка с общими действиями и закрытием. */
    private static final class FrameLayer {
        final FrameLayout layer;
        final LinearLayout box;
        final Context c;
        final Palette p;

        FrameLayer(Context c, Palette p, ViewGroup host) {
            this.c = c;
            this.p = p;
            layer = layer(c, p, host);
            box = card(c, p);
            attach(c, p, host, layer, box);
        }

        void actions(final Runnable ok) {
            LinearLayout row = U.row(c);
            row.setGravity(Gravity.END);
            LinearLayout.LayoutParams lp = U.fill();
            lp.topMargin = U.dp(16);
            box.addView(row, lp);
            row.addView(button(c, p, "Отмена", false, new Runnable() {
                @Override
                public void run() {
                    ((ViewGroup) layer.getParent()).removeView(layer);
                }
            }));
            if (ok != null) {
                TextView yes = button(c, p, "ОК", true, new Runnable() {
                    @Override
                    public void run() {
                        ((ViewGroup) layer.getParent()).removeView(layer);
                        ok.run();
                    }
                });
                LinearLayout.LayoutParams ylp = U.wrap();
                ylp.leftMargin = U.dp(8);
                row.addView(yes, ylp);
            }
        }
    }
}
