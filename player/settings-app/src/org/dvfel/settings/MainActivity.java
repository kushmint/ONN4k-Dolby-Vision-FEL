package org.dvfel.settings;

import android.app.Activity;
import android.content.ContentValues;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

/**
 * Settings for the onn 4K Pro Dolby Vision FEL module. The app has no root: it writes
 * request.conf in its own files folder, and the module's root monitor applies it and
 * writes status.txt back here.
 */
public class MainActivity extends Activity {
    static final int[] NITS = {320, 372, 499, 578, 775, 1037};
    static final String[] MODES = {"auto", "displayled", "lldv", "off"};
    static final String[] MODE_LABELS = {
        "Automatic (recommended)", "Display-led Dolby Vision", "LLDV sent as HDR10", "Off (HDR10 base layer)"};
    static final String[] META = {"A", "B", "C"};
    static final String[] META_LABELS = {
        "A: brightness target (default)", "B: movie's own values *", "C: movie's values, capped *"};

    // Colours of Google TV's own Settings app (TvSettingsTwoPanel, tp_* resources).
    static final int PANE = 0xFF1E232C, PANE2 = 0xFF222730, BUTTON = 0xFF263041, FOCUS = 0xFFE8EAED;
    static final int TEXT = 0xFFE8EAED, SUBTLE = 0x99E8EAED, DISABLED = 0x4DE8EAED, DARK = 0xFF0E0E0F;
    static final int ON = 0xFFABC7FA, ON_FOCUSED = 0xFF0B57D0, OFF = 0xFF8A8A8A, NOTE = 0xFFFDD663;
    static final int TOP = 68; // dp above the first choice and Apply, room for the title
    static final int APPLY_ID = 201; // the choices use 1-4 and 101-103

    final Handler ui = new Handler(Looper.getMainLooper());
    RadioGroup modeGroup, metaGroup;
    boolean autoLldv = true;
    SeekBar nitsBar;
    TextView nitsValue, statusView, messageView;
    CheckBox badgeBox, advancedBox, matchBox;
    LinearLayout advanced;
    Button applyButton, reportButton, stockButton;
    TextView stockWarning;
    LinearLayout stockRow;
    boolean loaded;
    long pendingReq, reqAsked, pendingAction, actionAsked;
    String pendingActionName;
    boolean reqLate, actionLate; // no answer after 30 s; a late answer still counts

    final Runnable poll = new Runnable() {
        public void run() {
            readStatus();
            ui.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.HORIZONTAL);
        page.setBackgroundColor(PANE);

        LinearLayout left = column();
        LinearLayout right = column();
        // The left column scrolls, so the Advanced choices stay reachable with the D-pad on any screen.
        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setVerticalScrollBarEnabled(false);
        leftScroll.addView(left);
        leftScroll.setPadding(dp(40), 0, 0, dp(16));
        // The title is as large as in Google TV's Settings and stays put above the choices.
        TextView title = text("Dolby Vision FEL", 32, false);
        title.setIncludeFontPadding(false);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(40), dp(12), 0, 0);
        LinearLayout leftPane = column();
        leftPane.addView(title, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(TOP)));
        leftPane.addView(leftScroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        page.addView(leftPane, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.1f));
        page.addView(right, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        right.setPadding(dp(32), dp(TOP), dp(40), dp(16));
        right.setBackgroundColor(PANE2);

        TextView modeHeader = header("Output mode");
        modeHeader.setPadding(0, 0, 0, dp(2));
        left.addView(modeHeader);
        modeGroup = new RadioGroup(this);
        for (int i = 0; i < MODES.length; i++) modeGroup.addView(radio(MODE_LABELS[i], 1 + i));
        modeGroup.setOnCheckedChangeListener((g, id) -> updateEnabled());
        left.addView(modeGroup);
        left.addView(small("Automatic uses display-led when the display reports Dolby Vision, otherwise LLDV. "
            + "With Match content, only Dolby Vision video goes out as LLDV."));

        left.addView(header("LLDV brightness target"));
        nitsBar = new SeekBar(this);
        styleSlider(nitsBar);
        nitsBar.setMax(NITS.length - 1);
        nitsBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { nitsValue.setText(NITS[p] + " nits"); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        barLp.rightMargin = dp(12);
        left.addView(nitsBar, barLp);
        nitsValue = text("", 16, true);
        nitsValue.setGravity(Gravity.CENTER_HORIZONTAL);
        left.addView(nitsValue);

        matchBox = new CheckBox(this);
        matchBox.setText("Match content (LLDV only for Dolby Vision video)");
        matchBox.setTextSize(13);
        styleChoice(matchBox);
        left.addView(matchBox, hug());

        badgeBox = new CheckBox(this);
        badgeBox.setText("Show a badge when Dolby Vision playback starts");
        badgeBox.setTextSize(13);
        styleChoice(badgeBox);
        left.addView(badgeBox, hug());

        advancedBox = new CheckBox(this);
        advancedBox.setText("Advanced: HDR10 metadata for LLDV");
        advancedBox.setTextSize(13);
        styleChoice(advancedBox);
        left.addView(advancedBox, hug());
        advanced = new LinearLayout(this);
        advanced.setOrientation(LinearLayout.VERTICAL);
        metaGroup = new RadioGroup(this);
        metaGroup.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0; i < META.length; i++) metaGroup.addView(radio(META_LABELS[i], 101 + i));
        advanced.addView(metaGroup);
        advanced.addView(small("* needs the player to send the movie's values; until then it reports the target."));
        advanced.setVisibility(View.GONE);
        advancedBox.setOnCheckedChangeListener((b, on) -> advanced.setVisibility(on ? View.VISIBLE : View.GONE));
        left.addView(advanced);

        applyButton = new Button(this);
        applyButton.setText("Apply");
        applyButton.setId(APPLY_ID);
        applyButton.setTextSize(11.2f);
        styleApply(applyButton);
        applyButton.setOnClickListener(v -> apply());
        // 80% of the column width, left-aligned with the status table.
        LinearLayout applyRow = new LinearLayout(this);
        applyRow.setOrientation(LinearLayout.HORIZONTAL);
        applyRow.setWeightSum(1f);
        applyRow.addView(applyButton, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
        right.addView(applyRow);
        reportButton = new Button(this);
        reportButton.setText("Save bug report");
        reportButton.setTextSize(11.2f);
        styleApply(reportButton);
        reportButton.setOnClickListener(v -> sendAction("report", "Collecting the bug report..."));
        LinearLayout reportRow = new LinearLayout(this);
        reportRow.setOrientation(LinearLayout.HORIZONTAL);
        reportRow.setWeightSum(1f);
        reportRow.setPadding(0, dp(6), 0, 0);
        reportRow.addView(reportButton, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
        right.addView(reportRow);
        // Shown only while the box's own Dolby Vision setting is off on a Dolby Vision display.
        stockRow = column();
        stockWarning = text("Android's own Dolby Vision setting is OFF, so this Dolby Vision TV gets no Dolby Vision "
            + "(also not from this module). It stays off even if the module is removed.", 11, false);
        stockWarning.setTextColor(NOTE);
        stockWarning.setPadding(0, dp(6), 0, 0);
        stockRow.addView(stockWarning);
        stockButton = new Button(this);
        stockButton.setText("Turn stock Dolby Vision on");
        stockButton.setTextSize(11.2f);
        styleApply(stockButton);
        stockButton.setOnClickListener(v -> sendAction("stockdv_on", "Turning stock Dolby Vision on..."));
        LinearLayout stockButtonRow = new LinearLayout(this);
        stockButtonRow.setOrientation(LinearLayout.HORIZONTAL);
        stockButtonRow.setWeightSum(1f);
        stockButtonRow.setPadding(0, dp(4), 0, 0);
        stockButtonRow.addView(stockButton, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
        stockRow.addView(stockButtonRow);
        stockRow.setVisibility(View.GONE);
        right.addView(stockRow);
        messageView = text("Waiting for the module...", 13, false);
        messageView.setTextColor(NOTE);
        right.addView(messageView);
        right.addView(header("Status"));
        LinearLayout table = column();
        for (String[] r : ROWS) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, dp(2));
            TextView name = text(r[1], 9.6f, false);
            name.setTypeface(Typeface.MONOSPACE);
            name.setTextColor(TEXT);
            row.addView(name, new LinearLayout.LayoutParams(dp(94), LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout cell = column();
            TextView value = text("-", 9.6f, false);
            value.setTypeface(Typeface.MONOSPACE);
            value.setTextColor(ON);
            statusValues.put(r[0], value);
            cell.addView(value);
            TextView hint = text(r[2], 7.2f, false);
            hint.setTextColor(SUBTLE);
            cell.addView(hint);
            row.addView(cell, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            table.addView(row);
        }
        right.addView(table);
        statusView = small("");
        right.addView(statusView);

        setContentView(page);
        modeGroup.check(1);
        metaGroup.check(101);
        nitsBar.setProgress(2);
        matchBox.setChecked(true);
        badgeBox.setChecked(true);
        modeGroup.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(poll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(poll);
    }

    // A busy button is dimmed, not disabled: disabling it would move the highlight to another control.
    // apply() and sendAction() ignore presses while they wait.
    static void setBusy(Button b, boolean busy) { b.setAlpha(busy ? 0.5f : 1f); }

    void apply() {
        if (pendingReq != 0 && !reqLate) return;
        int mode = Math.max(0, modeGroup.getCheckedRadioButtonId() - 1);
        int meta = Math.max(0, metaGroup.getCheckedRadioButtonId() - 101);
        pendingReq = System.currentTimeMillis();
        reqAsked = now();
        reqLate = false;
        String req = "MODE=" + MODES[mode] + "\nNITS=" + NITS[nitsBar.getProgress()] + "\nMETA=" + META[meta]
            + "\nBADGE=" + (badgeBox.isChecked() ? 1 : 0)
            + "\nWHEN=" + (matchBox.isChecked() ? "content" : "always") + "\nREQ=" + pendingReq + "\n";
        try {
            File tmp = new File(getFilesDir(), "request.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(req.getBytes(StandardCharsets.UTF_8)); }
            if (!tmp.renameTo(new File(getFilesDir(), "request.conf"))) throw new Exception("rename failed");
            setBusy(applyButton, true);
            messageView.setText("Applying...");
        } catch (Exception e) {
            pendingReq = 0;
            messageView.setText("Could not save: " + e.getMessage());
        }
    }

    // Buttons that need root: the module's monitor runs a fixed action named in action.req and answers
    // in status.txt (action=<our number>, action_result=...). For "report" it puts the report in our
    // files folder as report.txt and we save it in Download, where file managers and shares see it.
    void sendAction(String name, String waiting) {
        if (pendingAction != 0 && !actionLate) return;
        pendingAction = System.currentTimeMillis();
        pendingActionName = name;
        actionAsked = now();
        actionLate = false;
        try {
            File tmp = new File(getFilesDir(), "action.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(("ACTION=" + name + "\nREQ=" + pendingAction + "\n").getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(new File(getFilesDir(), "action.req"))) throw new Exception("rename failed");
            setBusy(reportButton, true);
            setBusy(stockButton, true);
            messageView.setText(waiting);
        } catch (Exception e) {
            pendingAction = 0;
            messageView.setText("Could not ask the module: " + e.getMessage());
        }
    }

    void actionDone(String result) {
        String name = pendingActionName;
        pendingAction = 0;
        setBusy(reportButton, false);
        setBusy(stockButton, false);
        if ("report".equals(name)) saveReport();
        else if ("1".equals(result) || "dv_enable=1".equals(result)) messageView.setText("Stock Dolby Vision is on again.");
        else messageView.setText("Stock Dolby Vision: " + result);
    }

    static long now() { return android.os.SystemClock.elapsedRealtime(); }

    void saveReport() {
        String name = "dvfel-report-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
        try {
            byte[] data = Files.readAllBytes(new File(getFilesDir(), "report.txt").toPath());
            if (Build.VERSION.SDK_INT < 29) throw new Exception("needs Android 10 or newer");
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/");
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new Exception("Download folder not available");
            try (OutputStream out = getContentResolver().openOutputStream(uri)) { out.write(data); }
            messageView.setText("Bug report saved: Download/" + name);
        } catch (Exception e) {
            messageView.setText("Could not save the report: " + e.getMessage());
        }
    }

    void readStatus() {
        File f = new File(getFilesDir(), "status.txt");
        if (!f.exists()) {
            messageView.setText("Waiting for the module. Is the onn 4K Pro Dolby Vision FEL Magisk module installed?");
            return;
        }
        Map<String, String> s = new HashMap<>();
        try {
            for (String line : new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\n")) {
                int i = line.indexOf('=');
                if (i > 0) s.put(line.substring(0, i), line.substring(i + 1).trim());
            }
        } catch (Exception e) {
            return;
        }
        // Automatic uses LLDV only when the TV has no Dolby Vision but can take LLDV (as dvfelctl's auto).
        boolean al = !"1".equals(s.get("display_dv")) && "1".equals(s.get("display_lldv"));
        if (al != autoLldv) { autoLldv = al; updateEnabled(); }
        if (!loaded) {
            loaded = true;
            modeGroup.check(1 + indexOf(MODES, s.get("MODE")));
            metaGroup.check(101 + indexOf(META, s.get("META")));
            for (int i = 0; i < NITS.length; i++) if (String.valueOf(NITS[i]).equals(s.get("NITS"))) nitsBar.setProgress(i);
            nitsValue.setText(NITS[nitsBar.getProgress()] + " nits");
            badgeBox.setChecked(!"0".equals(s.get("BADGE")));
            matchBox.setChecked("content".equals(s.get("WHEN")));
            updateEnabled();
            messageView.setText("");
        }
        if (pendingReq != 0 && String.valueOf(pendingReq).equals(s.get("req"))) {
            pendingReq = 0;
            setBusy(applyButton, false);
            messageView.setText("Applied.");
        } else if (pendingReq != 0 && !reqLate && now() - reqAsked > 30000) {
            reqLate = true;
            setBusy(applyButton, false);
            messageView.setText("No answer from the module yet. This shows \"Applied\" once it answers.");
        }
        if (pendingAction != 0) {
            if (String.valueOf(pendingAction).equals(s.get("action"))) actionDone(s.get("action_result"));
            else if (!actionLate && now() - actionAsked > 30000) {
                actionLate = true;
                setBusy(reportButton, false);
                setBusy(stockButton, false);
                messageView.setText("No answer from the module yet. The result shows here once it answers.");
            }
        }
        showStatus(s);
    }

    // key, name, what the line means
    static final String[][] ROWS = {
        {"module", "Module", "installed release and its kernel driver"},
        {"now", "Current Mode", "how the box is outputting right now"},
        {"fel", "FEL playing", "FEL video composing"},
        {"display_dv", "Display DV", "TV supports Dolby Vision"},
        {"display_lldv", "LLDV Supported", "TV can support LLDV (Player LED DV)"},
        {"hdmi", "HDMI", "current mode and colour format"},
        {"hdr", "Signal", "HDR format the TV receives"},
        {"dv", "DV Engine", "status of DV engine"},
        {"stock_dv", "Stock DV", "Android's own Dolby Vision setting"},
        {"firmware", "Firmware", "box firmware build"},
    };
    final Map<String, TextView> statusValues = new HashMap<>();

    void showStatus(Map<String, String> s) {
        // The driver keeps its own version: many releases ship the same one.
        String rel = s.get("release");
        boolean hasRel = rel != null && !rel.isEmpty();
        if ("1".equals(s.get("loaded")))
            set("module", hasRel ? rel + " (driver " + s.get("version") + ")" : "driver " + s.get("version"));
        else
            set("module", hasRel ? rel + ", driver NOT LOADED" : "NOT LOADED");
        String now = nowLabel(s.get("active"));
        // Display-led needs the box's own Dolby Vision setting: with it off the TV gets no Dolby Vision.
        // Display-led is idle until Dolby Vision video plays (the TV then switches itself).
        if ("idle".equals(s.get("active")) && "displayled".equals(s.get("desired")))
            now = "Display-led DV, ready for DV video";
        else if ("idle".equals(s.get("active")) && "off".equals(s.get("desired")))
            now = nowLabel("off");
        boolean dl = "displayled".equals(s.get("active")) || "displayled".equals(s.get("desired"));
        if (dl && "0".equals(s.get("stock_dv")))
            now = "No Dolby Vision (stock DV is off)";
        set("now", now);
        set("fel", yes(s.get("fel")));
        set("display_dv", yes(s.get("display_dv")));
        set("display_lldv", yes(s.get("display_lldv")));
        set("hdmi", s.get("output") + ", " + s.get("link"));
        set("hdr", s.get("hdr"));
        set("dv", s.get("dv"));
        String sdv = s.get("stock_dv");
        set("stock_dv", "0".equals(sdv) ? "off" : "1".equals(sdv) || "unset".equals(sdv) ? "on" : sdv);
        boolean stockOff = "0".equals(sdv) || "mixed".equals(sdv);
        stockRow.setVisibility(stockOff && "1".equals(s.get("display_dv")) ? View.VISIBLE : View.GONE);
        set("firmware", s.get("firmware"));
        statusView.setText("1".equals(s.get("asleep")) ? "Display asleep" : "");
    }

    void set(String key, String v) {
        statusValues.get(key).setText(v == null || v.isEmpty() ? "-" : v);
    }

    // Highlighted controls are near white with dark text, as in the TV's Settings.
    void styleApply(Button b) {
        b.setBackground(background(BUTTON));
        b.setTextColor(ink());
        b.setAllCaps(false);
        b.setStateListAnimator(null);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(13), dp(8), dp(13), dp(8));
    }

    // Radio buttons and checkboxes.
    void styleChoice(CompoundButton b) {
        int c = android.R.attr.state_checked, f = android.R.attr.state_focused;
        b.setBackground(background(Color.TRANSPARENT));
        b.setTextColor(ink());
        b.setButtonTintList(new ColorStateList(new int[][] {{-android.R.attr.state_enabled}, {c, f}, {f}, {c}, {}},
            new int[] {0xFF616161, ON_FOCUSED, 0xFF5F6368, ON, OFF}));
        b.setNextFocusRightId(APPLY_ID);
        // Low rows, so the whole column fits on the screen with Advanced open (the platform's are 32 dp).
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setHeight(dp(28));
        b.setGravity(Gravity.CENTER_VERTICAL);
        // The highlight ends just after the text.
        b.setPadding(b.getPaddingLeft(), b.getPaddingTop(), dp(12), b.getPaddingBottom());
    }

    static LinearLayout.LayoutParams hug() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    void styleSlider(SeekBar b) {
        ColorStateList on = new ColorStateList(
            new int[][] {{-android.R.attr.state_enabled}, {android.R.attr.state_focused}, {}},
            new int[] {0xFF616161, ON_FOCUSED, ON});
        b.setProgressTintList(on);
        b.setThumbTintList(on);
        b.setProgressBackgroundTintList(ColorStateList.valueOf(OFF));
        b.setBackground(background(Color.TRANSPARENT));
        b.setSplitTrack(false);
    }

    static ColorStateList ink() {
        return new ColorStateList(new int[][] {{-android.R.attr.state_enabled}, {android.R.attr.state_focused}, {}},
            new int[] {DISABLED, DARK, TEXT});
    }

    StateListDrawable background(int rest) {
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, box(FOCUS));
        bg.addState(new int[] {}, box(rest));
        return bg;
    }

    GradientDrawable box(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(8));
        return d;
    }

    static String nowLabel(String v) {
        if ("idle".equals(v)) return "Standard (no Dolby Vision)";
        if ("lldv".equals(v)) return "LLDV (Dolby Vision as HDR10)";
        if ("displayled".equals(v)) return "Display-led Dolby Vision";
        if ("off".equals(v)) return "HDR10 only (FEL off)";
        if ("restoring".equals(v)) return "Switching to standard...";
        return v == null || v.isEmpty() ? "-" : v;
    }


    void updateEnabled() {
        int mode = modeGroup.getCheckedRadioButtonId() - 1;
        boolean lldv = (mode == 0 && autoLldv) || mode == 2;
        nitsBar.setEnabled(lldv);
        nitsValue.setAlpha(lldv ? 1f : 0.4f);
        matchBox.setEnabled(lldv);
    }

    static String yes(String v) { return "1".equals(v) ? "yes" : "no"; }

    static int indexOf(String[] a, String v) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
        return 0;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    RadioButton radio(String label, int id) {
        RadioButton r = new RadioButton(this);
        r.setText(label);
        r.setId(id);
        r.setTextSize(14);
        styleChoice(r);
        return r;
    }

    TextView header(String s) {
        TextView t = text(s, 15, true);
        t.setPadding(0, dp(10), 0, dp(2));
        t.setTextColor(ON);
        return t;
    }

    TextView small(String s) {
        TextView t = text(s, 11, false);
        t.setTextColor(SUBTLE);
        return t;
    }

    TextView text(String s, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(TEXT);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
