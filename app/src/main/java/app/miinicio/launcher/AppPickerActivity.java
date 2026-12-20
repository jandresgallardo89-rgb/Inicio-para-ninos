package app.miinicio.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Two uses: choose and order the child's apps (default), or with EXTRA_LAUNCH a plain list
 * of every app so the adult can open any of them.
 */
public class AppPickerActivity extends Activity {
    static final String EXTRA_LAUNCH = "launch";

    private Prefs prefs;
    private boolean launchMode;
    private final List<AppEntry> all = new ArrayList<>();
    private final Map<String, AppEntry> byFlat = new HashMap<>();
    private final ArrayList<String> selected = new ArrayList<>();
    private final List<Object> rows = new ArrayList<>();
    private final RowAdapter adapter = new RowAdapter();
    private String filter = "";
    private ProgressBar progress;
    private boolean loaded;

    private static final class Header {
        final String text;
        final boolean hint;

        Header(String text, boolean hint) {
            this.text = text;
            this.hint = hint;
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.lightBars(this);
        prefs = Prefs.get(this);
        launchMode = getIntent().getBooleanExtra(EXTRA_LAUNCH, false);
        selected.addAll(prefs.apps());
        setContentView(buildLayout());

        new Thread(() -> {
            List<AppEntry> list = AppEntry.loadAll(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                all.addAll(list);
                for (AppEntry e : list) byFlat.put(e.flat, e);
                loaded = true;
                progress.setVisibility(View.GONE);
                rebuild();
            });
        }, "load-apps").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!prefs.isAdultSessionActive()) {
            finish();
            return;
        }
        prefs.touchAdultSession();
    }

    private View buildLayout() {
        LinearLayout root = new Ui.MaxWidthLayout(this, Ui.readableWidth(this));
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.ADULT_BG);
        root.setPadding(dp(16), dp(16), dp(16), 0);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.title(this, launchMode ? "Todas las apps" : "Apps del niño");
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView done = Ui.smallButton(this, launchMode ? "Cerrar" : "Listo ✓");
        done.setTextSize(16);
        done.setOnClickListener(v -> {
            setResult(RESULT_OK);
            finish();
        });
        header.addView(done);
        root.addView(header);

        TextView sub = Ui.body(this, launchMode
                ? "Toca una app para abrirla en modo adulto."
                : "Toca una app para agregarla o quitarla del inicio. Usa las flechas para cambiar el orden.");
        root.addView(sub, Ui.lp(-1, -2, dp(6)));

        EditText search = Ui.input(this, "🔍  Buscar app…");
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filter = s.toString().trim().toLowerCase(Locale.ROOT);
                if (loaded) rebuild();
            }
        });
        root.addView(search, Ui.lp(-1, -2, dp(12)));

        progress = new ProgressBar(this);
        LinearLayout.LayoutParams pp = Ui.lp(-2, -2, dp(24));
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(progress, pp);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        list.setPadding(0, dp(8), 0, dp(28));
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        // On tablets and in landscape the list stays a readable column in the middle.
        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(Ui.ADULT_BG);
        outer.addView(root, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        return outer;
    }

    private void rebuild() {
        rows.clear();
        if (!launchMode) {
            int count = 0;
            List<AppEntry> chosen = new ArrayList<>();
            for (String flat : selected) {
                AppEntry e = byFlat.get(flat);
                if (e != null) chosen.add(e);
            }
            count = chosen.size();
            rows.add(new Header("EN EL INICIO DEL NIÑO · " + count, false));
            if (count == 0) rows.add(new Header("Todavía no hay apps. Toca una app de abajo para agregarla.", true));
            rows.addAll(chosen);
            rows.add(new Header("OTRAS APPS DEL TELÉFONO", false));
        }
        for (AppEntry e : all) {
            if (!launchMode && selected.contains(e.flat)) continue;
            if (!filter.isEmpty() && !e.label.toLowerCase(Locale.ROOT).contains(filter)) continue;
            rows.add(e);
        }
        adapter.notifyDataSetChanged();
    }

    private void toggle(AppEntry e) {
        prefs.touchAdultSession();
        if (selected.remove(e.flat)) {
            Toast.makeText(this, "Quitada: " + e.label, Toast.LENGTH_SHORT).show();
        } else {
            selected.add(e.flat);
            Toast.makeText(this, "Agregada al inicio: " + e.label, Toast.LENGTH_SHORT).show();
        }
        save();
        rebuild();
    }

    private void move(AppEntry e, int dir) {
        prefs.touchAdultSession();
        int i = selected.indexOf(e.flat);
        int j = i + dir;
        if (i < 0 || j < 0 || j >= selected.size()) return;
        Collections.swap(selected, i, j);
        save();
        rebuild();
    }

    private void save() {
        // Keep only apps that still exist on the phone.
        List<String> keep = new ArrayList<>();
        for (String f : selected) if (byFlat.containsKey(f)) keep.add(f);
        prefs.setApps(keep);
    }

    private void launch(AppEntry e) {
        prefs.touchAdultSession();
        try {
            startActivity(e.launchIntent());
        } catch (Exception ex) {
            Toast.makeText(this, "No se pudo abrir " + e.label, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    // ------------------------------------------------------------------ list rows

    private static final class RowHolder {
        LinearLayout row;
        ImageView icon, up, down;
        TextView label, sub, check;
    }

    private final class RowAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Object getItem(int p) {
            return rows.get(p);
        }

        @Override
        public long getItemId(int p) {
            return p;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int p) {
            return rows.get(p) instanceof Header ? 0 : 1;
        }

        @Override
        public boolean isEnabled(int p) {
            return false; // Rows handle their own clicks.
        }

        @Override
        public View getView(int p, View convert, ViewGroup parent) {
            Object item = rows.get(p);
            if (item instanceof Header) {
                Header h = (Header) item;
                TextView t = convert instanceof TextView ? (TextView) convert : new TextView(AppPickerActivity.this);
                t.setText(h.text);
                t.setTypeface(h.hint ? Ui.semi(AppPickerActivity.this) : Ui.black(AppPickerActivity.this));
                t.setTextSize(h.hint ? 14 : 13);
                t.setTextColor(h.hint ? Ui.TEXT_SOFT : Ui.ACCENT);
                t.setLetterSpacing(h.hint ? 0f : 0.06f);
                t.setPadding(dp(4), dp(h.hint ? 4 : 18), dp(4), dp(8));
                t.setLayoutParams(new AbsListView.LayoutParams(-1, -2));
                return t;
            }
            AppEntry e = (AppEntry) item;
            RowHolder h = convert == null ? null : (RowHolder) convert.getTag();
            if (h == null) {
                FrameLayout wrap = new FrameLayout(AppPickerActivity.this);
                wrap.setPadding(0, dp(4), 0, dp(4));
                wrap.setLayoutParams(new AbsListView.LayoutParams(-1, -2));
                h = createRow(wrap);
                wrap.setTag(h);
                convert = wrap;
            }
            boolean isSel = !launchMode && selected.contains(e.flat);
            int pos = selected.indexOf(e.flat);
            h.icon.setImageDrawable(e.icon);
            h.label.setText(e.label);
            h.sub.setText(launchMode ? "Toca para abrir"
                    : isSel ? "Posición " + (pos + 1) + " en el inicio" : "Toca para agregar");
            h.sub.setTextColor(isSel ? Ui.ACCENT : Ui.TEXT_SOFT);
            h.up.setVisibility(isSel ? View.VISIBLE : View.GONE);
            h.down.setVisibility(isSel ? View.VISIBLE : View.GONE);
            h.up.setAlpha(pos > 0 ? 1f : 0.25f);
            h.down.setAlpha(pos >= 0 && pos < selected.size() - 1 ? 1f : 0.25f);
            h.up.setOnClickListener(v -> move(e, -1));
            h.down.setOnClickListener(v -> move(e, +1));

            if (launchMode) {
                h.check.setVisibility(View.GONE);
            } else {
                h.check.setVisibility(View.VISIBLE);
                GradientDrawable g = Ui.oval(isSel ? Ui.ACCENT : Color.WHITE);
                if (!isSel) g.setStroke(dp(2), 0xFFC9CCDD);
                h.check.setBackground(g);
                h.check.setText(isSel ? "✓" : "");
            }
            h.row.setOnClickListener(v -> {
                if (launchMode) launch(e);
                else toggle(e);
            });
            return convert;
        }

        private RowHolder createRow(FrameLayout wrap) {
            RowHolder h = new RowHolder();
            h.row = new LinearLayout(AppPickerActivity.this);
            h.row.setOrientation(LinearLayout.HORIZONTAL);
            h.row.setGravity(Gravity.CENTER_VERTICAL);
            h.row.setPadding(dp(12), dp(10), dp(10), dp(10));
            h.row.setBackground(Ui.pressable(AppPickerActivity.this, Color.WHITE, 18, 0x155B5BD6));
            h.row.setClickable(true);

            h.icon = new ImageView(AppPickerActivity.this);
            h.row.addView(h.icon, new LinearLayout.LayoutParams(dp(46), dp(46)));

            LinearLayout texts = new LinearLayout(AppPickerActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, dp(6), 0);
            h.label = Ui.text(AppPickerActivity.this, "", 16, Ui.TEXT, Ui.bold(AppPickerActivity.this));
            h.label.setSingleLine(true);
            h.label.setEllipsize(TextUtils.TruncateAt.END);
            h.sub = Ui.text(AppPickerActivity.this, "", 13, Ui.TEXT_SOFT, Ui.semi(AppPickerActivity.this));
            texts.addView(h.label);
            texts.addView(h.sub);
            h.row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

            h.up = arrow(R.drawable.ic_up, "Subir");
            h.down = arrow(R.drawable.ic_down, "Bajar");
            h.row.addView(h.up, new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(40), dp(40));
            dl.leftMargin = dp(4);
            h.row.addView(h.down, dl);

            h.check = Ui.text(AppPickerActivity.this, "", 16, Color.WHITE, Ui.black(AppPickerActivity.this));
            h.check.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(28), dp(28));
            cl.leftMargin = dp(10);
            h.row.addView(h.check, cl);

            wrap.addView(h.row, new FrameLayout.LayoutParams(-1, -2));
            return h;
        }

        private ImageView arrow(int res, String desc) {
            ImageView iv = new ImageView(AppPickerActivity.this);
            iv.setImageResource(res);
            iv.setColorFilter(Ui.ACCENT);
            iv.setPadding(dp(8), dp(8), dp(8), dp(8));
            iv.setBackground(Ui.pressable(AppPickerActivity.this, Ui.ACCENT_SOFT, 12, 0x335B5BD6));
            iv.setContentDescription(desc);
            iv.setClickable(true);
            return iv;
        }
    }
}
