package com.zerkinl.aura;

import android.app.Activity;
import android.content.Context;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.Manifest;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import com.zerkinl.glass.GlassView;


/** Адресная строка: пилюля, которая умеет превращаться в поле ввода. */
public class AddressBar extends FrameLayout {

    public interface Listener {
        void onGo(String text);

        void onEditing(boolean editing);

        void onStopPressed();

        void onReload();

        void onFocusGain();
    }

    private final Palette p;
    private final Icon leading;
    private final EditText input;
    private final FrameLayout trailing;
    private final Icon trailingIcon;
    private final FrameLayout clear;
    private final FrameLayout mic;
    private final LineIndicator line;
    private SpeechRecognizer recognizer;
    private Listener listener;

    private boolean editing;
    private boolean loading;
    /** Слой стекла под содержимым; null — обычная заливка. */
    private GlassView glass;
    private String url = "";
    private String placeholder = "Поиск в интернете или адрес";

    public AddressBar(Context c, Palette p) {
        super(c);
        this.p = p;
        setClipToOutline(false);

        leading = new Icon(c).type(Icon.SEARCH).color(p.onSurfaceVariant);
        addView(leading, lp(18, 18, Gravity.START | Gravity.CENTER_VERTICAL, 18, 0, 0, 0));

        input = new EditText(c);
        input.setBackground(null);
        input.setSingleLine(true);
        input.setTextSize(15.5f);
        input.setTextColor(p.onSurface);
        input.setHintTextColor(Palette.alpha(p.onSurfaceVariant, 0.85f));
        input.setHint(placeholder);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setPadding(0, 0, 0, 0);
        input.setIncludeFontPadding(false);
        input.setTypeface(Skin.current().typeface(false));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);
        input.setSelectAllOnFocus(true);
        input.setFocusable(false);
        input.setFocusableInTouchMode(false);
        addView(input, lpMatch(45, 0, 116, 0));

        clear = new FrameLayout(c);
        clear.setVisibility(GONE);
        clear.addView(new Icon(c).type(Icon.CLOSE).color(p.onSurfaceVariant),
                lp(16, 16, Gravity.CENTER, 0, 0, 0, 0));
        addView(clear, lp(34, 34, Gravity.END | Gravity.CENTER_VERTICAL, 0, 0, 48, 0));
        clear.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                input.setText("");
                input.requestFocus();
                updateTrailingIcon();
            }
        });

        mic = new FrameLayout(c);
        mic.addView(new Icon(c).type(Icon.MIC).color(p.onSurfaceVariant),
                lp(18, 18, Gravity.CENTER, 0, 0, 0, 0));
        mic.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                beginEdit();
                startVoice();
            }
        });
        addView(mic, lp(30, 30, Gravity.END | Gravity.CENTER_VERTICAL, 0, 0, 82, 0));

        trailing = new FrameLayout(c);
        trailing.setFocusable(false);
        trailing.setFocusableInTouchMode(false);
        addView(trailing, lp(40, 40, Gravity.END | Gravity.CENTER_VERTICAL, 0, 0, 7, 0));
        trailingIcon = new Icon(c).type(Icon.RELOAD).color(p.onSurfaceVariant);
        trailing.addView(trailingIcon, lp(19, 19, Gravity.CENTER, 0, 0, 0, 0));
        U.bg(trailing, U.round(0, 20), Palette.alpha(p.onSurface, 0.10f), 20);
        Fx.press(trailing);

        line = new LineIndicator(c);
        line.color(p.primary);
        addView(line, lpMatch(18, 0, 18, 0));
        ((LayoutParams) line.getLayoutParams()).height = U.dp(3);
        ((LayoutParams) line.getLayoutParams()).gravity = Gravity.BOTTOM;
        ((LayoutParams) line.getLayoutParams()).bottomMargin = U.dp(3);

        glass = Glass.attachBar(this);
        if (glass != null) setBackground(null);
        else U.bg(this, U.themed("address", p.cHigh, 27, p),
                Palette.alpha(p.onSurface, 0.08f), 27);

        input.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (editing) input.selectAll();
                else beginEdit();
            }
        });
        input.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus && editing) collapse();
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_GO
                        || (e != null && e.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                    submit();
                    return true;
                }
                return false;
            }
        });
        trailing.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (editing) {
                    submit();
                } else if (loading) {
                    if (listener != null) listener.onStopPressed();
                } else {
                    if (listener != null) listener.onReload();
                }
            }
        });
        trailing.setOnLongClickListener(new OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (!editing) return false;
                input.setText("");
                input.requestFocus();
                return true;
            }
        });
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                beginEdit();
            }
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updateTrailingIcon();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        updateTrailingIcon();
    }

    private void submit() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        hideKeyboard();
        collapse();
        if (listener != null) listener.onGo(text);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public String url() {
        return url;
    }

    public boolean isEditing() {
        return editing;
    }

    public void applyPalette(Palette np) {
        if (glass == null) {
            U.bg(this, U.themed("address", np.cHigh, 27, np),
                    Palette.alpha(np.onSurface, 0.08f), 27);
        } else {
            glass.setTint(Palette.alpha(np.cHigh, 0.55f));
        }
        line.color(np.primary);
        input.setTextColor(np.onSurface);
        input.setHintTextColor(Palette.alpha(np.onSurfaceVariant, 0.85f));
        leading.color(np.onSurfaceVariant);
        trailingIcon.color(np.onSurfaceVariant);
        if (!editing) display(url);
    }

    public void beginEdit() {
        if (editing) return;
        editing = true;
        input.setFocusable(true);
        input.setFocusableInTouchMode(true);
        input.requestFocus();
        input.selectAll();
        // У темы своя картинка с собственной рамкой — дополнительный контур
        // при фокусе давал бы второй ободок. Оставляем обводку только у обычных скинов.
        if (glass != null) {
            // при вводе стекло чуть плотнее — видно, что строка в фокусе
            glass.setTint(Palette.alpha(p.primary, 0.32f));
        } else {
            Drawable editBg = Theme.active() != null && Theme.active().has("address")
                    ? U.themed("address", p.cLowest, 27, p)
                    : U.themedStroke("address", p.cLowest, 27, 1.6f, p.primary, p);
            U.bg(this, editBg, Palette.alpha(p.primary, 0.10f), 27);
        }
        trailingIcon.type(Icon.FORWARD);
        showKeyboard();
        if (listener != null) listener.onEditing(true);
    }

    public void collapse() {
        if (!editing) return;
        editing = false;
        hideKeyboard();
        input.clearFocus();
        input.setFocusable(false);
        input.setFocusableInTouchMode(false);
        if (glass != null) glass.setTint(Palette.alpha(p.cHigh, 0.55f));
        else U.bg(this, U.themed("address", p.cHigh, 27, p),
                Palette.alpha(p.onSurface, 0.08f), 27);
        display(url);
        updateTrailingIcon();
        if (listener != null) listener.onEditing(false);
    }

    /** Переснять страницу под строкой (после загрузки, поворота, возврата в окно). */
    public void refreshGlass() {
        if (glass != null) {
            Glass.refresh(this, glass, p.cHigh);
        }
    }

    public void setUrl(String u) {
        url = u == null ? "" : u;
        if (!editing) display(url);
    }

    public void setPlaceholder(String s) {
        placeholder = s;
        input.setHint(s);
    }

    private void display(String u) {
        String clean = u == null ? "" : u;
        if (clean.isEmpty() || clean.startsWith("about:")) {
            input.setText("");
            input.setHint(placeholder);
            leading.type(Icon.SEARCH);
            return;
        }
        leading.type(clean.startsWith("https:") ? Icon.LOCK : Icon.GLOBE);

        String pretty = clean;
        int scheme = pretty.indexOf("://");
        if (scheme >= 0) pretty = pretty.substring(scheme + 3);
        if (pretty.startsWith("www.")) pretty = pretty.substring(4);
        if (pretty.endsWith("/")) pretty = pretty.substring(0, pretty.length() - 1);

        int slash = pretty.indexOf('/');
        String domain = slash < 0 ? pretty : pretty.substring(0, slash);
        String rest = slash < 0 ? "" : pretty.substring(slash);

        SpannableStringBuilder sb = new SpannableStringBuilder(pretty);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, domain.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (!rest.isEmpty()) {
            sb.setSpan(new ForegroundColorSpan(Palette.alpha(p.onSurfaceVariant, 0.9f)),
                    domain.length(), sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        input.setText(sb);
        input.setSelection(0);
    }

    public void setLoading(boolean load) {
        boolean was = loading;
        loading = load;
        if (load) line.start();
        else if (was) line.finish();
        else line.clear();
        updateTrailingIcon();
    }

    public void setProgress(int progress) {
        if (!loading) return;
        line.setProgress(progress);
    }

    private void updateTrailingIcon() {
        boolean hasText = input.getText().length() > 0;
        clear.setVisibility(editing && hasText ? VISIBLE : GONE);
        ((LayoutParams) mic.getLayoutParams()).rightMargin =
                U.dp(editing && hasText ? 82 : 48);
        if (editing) {
            boolean has = input.getText().length() > 0;
            trailingIcon.type(Icon.FORWARD);
            trailingIcon.color(has ? p.primary : Palette.alpha(p.onSurfaceVariant, 0.45f));
            trailing.setVisibility(VISIBLE);
        } else if (loading) {
            trailingIcon.type(Icon.STOP);
            trailingIcon.color(p.onSurfaceVariant);
            trailing.setVisibility(VISIBLE);
        } else {
            trailingIcon.type(Icon.RELOAD);
            trailingIcon.color(p.onSurfaceVariant);
            trailing.setVisibility(VISIBLE);
        }
    }

    /** Голосовой ввод: говорим вместо набора текста. */
    public void startVoice() {
        if (getContext() instanceof MainActivity) {
            ((MainActivity) getContext()).toast("Слушаю…");
        }
        Intent google = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        google.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        google.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU");
        google.putExtra(RecognizerIntent.EXTRA_PROMPT, "Скажите запрос");
        for (String pkg : new String[]{
                "com.google.android.googlequicksearchbox",
                "com.google.android.voicesearch"}) {
            google.setPackage(pkg);
            try {
                ((Activity) getContext()).startActivityForResult(google, 45);
                return;
            } catch (ActivityNotFoundException ignored) {
            } catch (Throwable ignored) {
            }
        }
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(getContext())) {
                if (getContext() instanceof MainActivity) {
                    ((MainActivity) getContext()).toast("Распознавание речи недоступно");
                }
                return;
            }
            if (android.os.Build.VERSION.SDK_INT >= 23
                    && getContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                ((Activity) getContext()).requestPermissions(
                        new String[]{Manifest.permission.RECORD_AUDIO}, 44);
                return;
            }
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(getContext());
            }
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                }

                @Override
                public void onBeginningOfSpeech() {
                }

                @Override
                public void onRmsChanged(float rmsdB) {
                }

                @Override
                public void onBufferReceived(byte[] buffer) {
                }

                @Override
                public void onEndOfSpeech() {
                }

                @Override
                public void onError(int error) {
                    if (getContext() instanceof MainActivity) {
                        ((MainActivity) getContext()).toast("Не удалось распознать речь");
                    }
                }

                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> list = results.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) {
                        input.setText(list.get(0));
                        submit();
                    }
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    ArrayList<String> list = partialResults.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) input.setText(list.get(0));
                }

                @Override
                public void onEvent(int eventType, Bundle params) {
                }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            recognizer.startListening(intent);
        } catch (Throwable t) {
            if (getContext() instanceof MainActivity) {
                ((MainActivity) getContext()).toast("Голосовой ввод недоступен");
            }
        }
    }

    public void applyVoice(String text) {
        if (text == null || text.trim().isEmpty()) return;
        input.setText(text.trim());
        input.setSelection(input.getText().length());
        submit();
    }

    public void destroy() {
        if (recognizer != null) {
            try {
                recognizer.destroy();
            } catch (Throwable ignored) {
            }
            recognizer = null;
        }
    }

    private void showKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            input.postDelayed(new Runnable() {
                @Override
                public void run() {
                    InputMethodManager m = (InputMethodManager) getContext()
                            .getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (m != null) m.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                }
            }, 60);
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    private FrameLayout.LayoutParams lp(int w, int h, int gravity, int l, int t, int r, int b) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(U.dp(w), U.dp(h), gravity);
        lp.setMargins(U.dp(l), U.dp(t), U.dp(r), U.dp(b));
        return lp;
    }

    private FrameLayout.LayoutParams lpMatch(int l, int t, int r, int b) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        lp.setMargins(U.dp(l), U.dp(t), U.dp(r), U.dp(b));
        return lp;
    }
}
