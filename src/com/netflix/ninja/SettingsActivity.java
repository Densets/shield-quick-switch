package com.netflix.ninja;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SettingsActivity extends Activity {

    private static final int MODE_TOGGLE = 0;
    private static final int MODE_SINGLE = 1;
    private static final int MODE_MUTE = 2;
    private static final int MODE_NONE = 3;

    private static final String[] MODE_LABELS = {
        "Toggle 2 Apps (App A \u2194 App B)",
        "Single App",
        "Mute / Unmute Audio",
        "Disabled (No Action)"
    };

    private static final class AppEntry {
        final String label;
        final String pkg;
        final Drawable icon;

        AppEntry(String label, String pkg, Drawable icon) {
            this.label = label;
            this.pkg = pkg;
            this.icon = icon;
        }
    }

    private static final class RowViews {
        LinearLayout container;
        ImageView icon;
        TextView title;
        TextView value;
    }

    private List<AppEntry> installedApps = new ArrayList<>();
    private Map<String, AppEntry> pkgToEntry = new HashMap<>();

    private int currentMode = MODE_NONE;
    private String appA = "none";
    private String appB = "none";
    private String bootApp = "none";

    private TextView statusPill;
    private LinearLayout rowOverlayPerm;
    private LinearLayout cardUsageHint;

    private RowViews rowMode;
    private RowViews rowAppA;
    private RowViews rowAppB;
    private RowViews rowBoot;

    private TextView footerText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        loadInstalledApps();
        loadCurrentPrefs();
        buildUi();
        refreshUi();

        if (rowOverlayPerm.getVisibility() == View.VISIBLE) {
            rowOverlayPerm.requestFocus();
        } else {
            rowMode.container.requestFocus();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        Map<String, AppEntry> map = new HashMap<>();

        Intent leanbackIntent = new Intent(Intent.ACTION_MAIN);
        leanbackIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        collectApps(pm, leanbackIntent, map);

        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        collectApps(pm, launcherIntent, map);

        installedApps = new ArrayList<>(map.values());
        Collections.sort(installedApps, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });

        pkgToEntry.clear();
        for (AppEntry e : installedApps) {
            pkgToEntry.put(e.pkg, e);
        }
    }

    private void collectApps(PackageManager pm, Intent intent, Map<String, AppEntry> out) {
        List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
        if (list == null) {
            return;
        }
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null) {
                continue;
            }
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || "com.netflix.ninja".equals(pkg) || out.containsKey(pkg)) {
                continue;
            }
            CharSequence cs = ri.loadLabel(pm);
            String label = cs != null && cs.length() > 0 ? cs.toString().trim() : pkg;
            Drawable icon = null;
            try {
                icon = ri.loadIcon(pm);
            } catch (Throwable ignored) {}
            out.put(pkg, new AppEntry(label, pkg, icon));
        }
    }

    private void loadCurrentPrefs() {
        String target = Prefs.getButtonTarget(this);
        if (target == null || target.trim().isEmpty() || "none".equalsIgnoreCase(target.trim())) {
            currentMode = MODE_NONE;
        } else if ("mute".equalsIgnoreCase(target.trim())) {
            currentMode = MODE_MUTE;
        } else if (target.trim().startsWith("toggle:")) {
            currentMode = MODE_TOGGLE;
            String pair = target.trim().substring(7);
            int comma = pair.indexOf(',');
            if (comma > 0) {
                appA = pair.substring(0, comma).trim();
                appB = pair.substring(comma + 1).trim();
            }
        } else {
            currentMode = MODE_SINGLE;
            appA = target.trim();
        }

        String boot = Prefs.getBootApp(this);
        bootApp = (boot == null || boot.trim().isEmpty()) ? "none" : boot.trim();
    }

    private void saveButtonPrefs() {
        String value;
        switch (currentMode) {
            case MODE_TOGGLE:
                value = "toggle:" + appA + "," + appB;
                break;
            case MODE_SINGLE:
                value = appA;
                break;
            case MODE_MUTE:
                value = "mute";
                break;
            case MODE_NONE:
            default:
                value = "none";
                break;
        }
        Prefs.setButtonTarget(this, value);
        refreshUi();
        Toast.makeText(this, "Saved Netflix button setting", Toast.LENGTH_SHORT).show();
    }

    private void saveBootPref() {
        Prefs.setBootApp(this, bootApp);
        refreshUi();
        Toast.makeText(this, "Saved auto-boot setting", Toast.LENGTH_SHORT).show();
    }

    private String formatApp(String pkg, String emptyLabel) {
        if (pkg == null || pkg.isEmpty() || "none".equalsIgnoreCase(pkg)) {
            return emptyLabel;
        }
        AppEntry e = pkgToEntry.get(pkg);
        if (e != null) {
            return e.label + "  \u2022  " + pkg;
        }
        return pkg;
    }

    private String shortAppName(String pkg) {
        if (pkg == null || pkg.isEmpty() || "none".equalsIgnoreCase(pkg)) {
            return "None";
        }
        AppEntry e = pkgToEntry.get(pkg);
        return e != null ? e.label : pkg;
    }

    private Drawable getAppIcon(String pkg) {
        if (pkg == null || pkg.isEmpty() || "none".equalsIgnoreCase(pkg)) {
            return null;
        }
        AppEntry e = pkgToEntry.get(pkg);
        return e != null ? e.icon : null;
    }

    private boolean hasUsageStatsPermission() {
        AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (appOps == null) {
            return false;
        }
        int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private void openOverlayPermissionSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Throwable t) {
            try {
                Intent fallback = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
                startActivity(fallback);
            } catch (Throwable ignored) {
                Toast.makeText(this, "Open Settings \u2192 Apps \u2192 Special app access \u2192 Display over other apps", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0D1017"));
        scroll.setFillViewport(true);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.setPadding(dp(44), dp(32), dp(44), dp(32));
        scroll.addView(outer, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Centered content column (keeps rows crisp on large 16:9 TVs)
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int maxColWidth = Math.min(getResources().getDisplayMetrics().widthPixels - dp(88), dp(780));
        outer.addView(root, new LinearLayout.LayoutParams(maxColWidth, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Top Header Bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(24);
        root.addView(header, hdrLp);

        ImageView appLogo = new ImageView(this);
        try {
            appLogo.setImageDrawable(getPackageManager().getApplicationIcon(getPackageName()));
        } catch (Throwable ignored) {}
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(46), dp(46));
        logoLp.rightMargin = dp(16);
        header.addView(appLogo, logoLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("Quick Switch");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("SHIELD Netflix Button & Auto-Boot  \u2022  Zero background service");
        subtitle.setTextColor(Color.parseColor("#94A3B8"));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        titleCol.addView(subtitle);

        statusPill = new TextView(this);
        statusPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusPill.setTypeface(Typeface.DEFAULT_BOLD);
        statusPill.setPadding(dp(12), dp(6), dp(12), dp(6));
        header.addView(statusPill);

        // Optional Overlay Permission Banner
        RowViews permRow = makeSettingRow(
            "Permission Required: Display Over Other Apps",
            "Needed to launch apps from the Netflix button & on boot. Click to enable.",
            false,
            true);
        rowOverlayPerm = permRow.container;
        rowOverlayPerm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOverlayPermissionSettings();
            }
        });
        root.addView(rowOverlayPerm);

        // Section 1: Netflix Button
        root.addView(makeSectionHeader("NETFLIX BUTTON"));

        rowMode = makeSettingRow("Button Mode", "", false, false);
        rowMode.container.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showModePicker();
            }
        });
        root.addView(rowMode.container);

        rowAppA = makeSettingRow("App A", "", true, false);
        rowAppA.container.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAppPicker(currentMode == MODE_TOGGLE ? "Choose App A" : "Choose Target App", appA, false, new AppSelectedCallback() {
                    @Override
                    public void onSelected(String pkg) {
                        appA = pkg;
                        saveButtonPrefs();
                    }
                });
            }
        });
        root.addView(rowAppA.container);

        rowAppB = makeSettingRow("App B", "", true, false);
        rowAppB.container.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAppPicker("Choose App B", appB, false, new AppSelectedCallback() {
                    @Override
                    public void onSelected(String pkg) {
                        appB = pkg;
                        saveButtonPrefs();
                    }
                });
            }
        });
        root.addView(rowAppB.container);

        // Optional Usage Stats Hint Card (for Toggle 2 Apps mode)
        cardUsageHint = new LinearLayout(this);
        cardUsageHint.setOrientation(LinearLayout.VERTICAL);
        cardUsageHint.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable hintBg = new GradientDrawable();
        hintBg.setColor(Color.parseColor("#2A2112"));
        hintBg.setCornerRadius(dp(10));
        hintBg.setStroke(dp(1), Color.parseColor("#92400E"));
        cardUsageHint.setBackground(hintBg);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(2);
        hintLp.bottomMargin = dp(6);
        cardUsageHint.setLayoutParams(hintLp);

        TextView hintTitle = new TextView(this);
        hintTitle.setText("2-App Toggle requires Usage Access (one-time ADB command):");
        hintTitle.setTextColor(Color.parseColor("#FDE68A"));
        hintTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hintTitle.setTypeface(Typeface.DEFAULT_BOLD);
        cardUsageHint.addView(hintTitle);

        TextView hintCmd = new TextView(this);
        hintCmd.setText("adb shell appops set com.netflix.ninja GET_USAGE_STATS allow");
        hintCmd.setTextColor(Color.parseColor("#FEF3C7"));
        hintCmd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hintCmd.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams cmdLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cmdLp.topMargin = dp(3);
        cardUsageHint.addView(hintCmd, cmdLp);
        root.addView(cardUsageHint);

        // Section 2: Auto-Boot
        TextView bootHeader = makeSectionHeader("AUTO-BOOT ON SHIELD RESTART");
        LinearLayout.LayoutParams bhLp = (LinearLayout.LayoutParams) bootHeader.getLayoutParams();
        bhLp.topMargin = dp(18);
        root.addView(bootHeader);

        rowBoot = makeSettingRow("Launch on Boot", "", true, false);
        rowBoot.container.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAppPicker("Choose Auto-Boot App", bootApp, true, new AppSelectedCallback() {
                    @Override
                    public void onSelected(String pkg) {
                        bootApp = pkg;
                        saveBootPref();
                    }
                });
            }
        });
        root.addView(rowBoot.container);

        // Footer Status
        footerText = new TextView(this);
        footerText.setTextColor(Color.parseColor("#64748B"));
        footerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(16);
        root.addView(footerText, stLp);

        setContentView(scroll);
    }

    private TextView makeSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#60A5FA"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.10f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        lp.leftMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private RowViews makeSettingRow(String label, String value, boolean withAppIcon, boolean warningStyle) {
        RowViews rv = new RowViews();

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(dp(18), dp(14), dp(18), dp(14));
        row.setBackground(makeRowBackground(warningStyle));

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = warningStyle ? dp(18) : dp(10);
        row.setLayoutParams(rowLp);

        if (withAppIcon) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(36), dp(36));
            ivLp.rightMargin = dp(16);
            row.addView(iv, ivLp);
            rv.icon = iv;
        }

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(label);
        tvTitle.setTextColor(Color.parseColor(warningStyle ? "#FDE68A" : "#F8FAFC"));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(tvTitle);

        TextView tvVal = new TextView(this);
        tvVal.setText(value);
        tvVal.setTextColor(Color.parseColor(warningStyle ? "#FEF3C7" : "#94A3B8"));
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvVal.setSingleLine(true);
        tvVal.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valLp.topMargin = dp(2);
        textCol.addView(tvVal, valLp);

        TextView chevron = new TextView(this);
        chevron.setText("\u203A");
        chevron.setTextColor(Color.parseColor(warningStyle ? "#FBBF24" : "#64748B"));
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        chevron.setPadding(dp(12), 0, 0, 0);
        row.addView(chevron);

        rv.container = row;
        rv.title = tvTitle;
        rv.value = tvVal;
        return rv;
    }

    private StateListDrawable makeRowBackground(boolean warningStyle) {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor(warningStyle ? "#453314" : "#1E2D45"));
        focused.setCornerRadius(dp(12));
        focused.setStroke(dp(2), Color.parseColor(warningStyle ? "#FBBF24" : "#60A5FA"));

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor(warningStyle ? "#2A2112" : "#161B26"));
        normal.setCornerRadius(dp(12));
        normal.setStroke(dp(1), Color.parseColor(warningStyle ? "#92400E" : "#242C3D"));

        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_focused}, focused);
        sld.addState(new int[]{android.R.attr.state_pressed}, focused);
        sld.addState(new int[]{}, normal);
        return sld;
    }

    private void updateStatusPill(boolean ready, String text) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        if (ready) {
            bg.setColor(Color.parseColor("#112E22"));
            bg.setStroke(dp(1), Color.parseColor("#15803D"));
            statusPill.setTextColor(Color.parseColor("#4ADE80"));
        } else {
            bg.setColor(Color.parseColor("#2E2311"));
            bg.setStroke(dp(1), Color.parseColor("#B45309"));
            statusPill.setTextColor(Color.parseColor("#FBBF24"));
        }
        statusPill.setBackground(bg);
        statusPill.setText(text);
    }

    private void setRowIcon(RowViews rv, String pkg) {
        if (rv.icon == null) {
            return;
        }
        Drawable d = getAppIcon(pkg);
        if (d != null) {
            rv.icon.setImageDrawable(d);
            rv.icon.setVisibility(View.VISIBLE);
        } else {
            rv.icon.setImageDrawable(null);
            rv.icon.setVisibility(View.GONE);
        }
    }

    private void refreshUi() {
        boolean canOverlay = Settings.canDrawOverlays(this);
        boolean needsUsage = (currentMode == MODE_TOGGLE) && !hasUsageStatsPermission();

        rowOverlayPerm.setVisibility(canOverlay ? View.GONE : View.VISIBLE);
        cardUsageHint.setVisibility(needsUsage ? View.VISIBLE : View.GONE);

        if (!canOverlay) {
            updateStatusPill(false, "Overlay Permission Needed");
        } else if (needsUsage) {
            updateStatusPill(false, "Usage Access Needed");
        } else {
            updateStatusPill(true, "\u2713 Active");
        }

        rowMode.value.setText(MODE_LABELS[currentMode]);

        if (currentMode == MODE_TOGGLE) {
            rowAppA.container.setVisibility(View.VISIBLE);
            rowAppA.title.setText("App A (Primary)");
            rowAppA.value.setText(formatApp(appA, "Select an app"));
            setRowIcon(rowAppA, appA);

            rowAppB.container.setVisibility(View.VISIBLE);
            rowAppB.value.setText(formatApp(appB, "Select an app"));
            setRowIcon(rowAppB, appB);
        } else if (currentMode == MODE_SINGLE) {
            rowAppA.container.setVisibility(View.VISIBLE);
            rowAppA.title.setText("Target App");
            rowAppA.value.setText(formatApp(appA, "Select an app"));
            setRowIcon(rowAppA, appA);

            rowAppB.container.setVisibility(View.GONE);
        } else {
            rowAppA.container.setVisibility(View.GONE);
            rowAppB.container.setVisibility(View.GONE);
        }

        rowBoot.value.setText(formatApp(bootApp, "Default Launcher (Off)"));
        setRowIcon(rowBoot, bootApp);

        String btnSummary;
        if (currentMode == MODE_TOGGLE) {
            btnSummary = shortAppName(appA) + " \u2194 " + shortAppName(appB);
        } else if (currentMode == MODE_SINGLE) {
            btnSummary = shortAppName(appA);
        } else if (currentMode == MODE_MUTE) {
            btnSummary = "Mute Toggle";
        } else {
            btnSummary = "Disabled";
        }

        footerText.setText("Netflix Button: " + btnSummary
            + "   \u2022   Auto-Boot: " + shortAppName(bootApp)
            + "   \u2022   Press Back or Home to exit");
    }

    private void showModePicker() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Netflix Button Mode")
            .setSingleChoiceItems(MODE_LABELS, currentMode, (dialog, which) -> {
                currentMode = which;
                dialog.dismiss();
                saveButtonPrefs();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private interface AppSelectedCallback {
        void onSelected(String pkg);
    }

    private void showAppPicker(String title, final String currentPkg, boolean includeNone, final AppSelectedCallback cb) {
        final List<AppEntry> items = new ArrayList<>();
        if (includeNone) {
            items.add(new AppEntry("Default Launcher (Off)", "none", null));
        }
        items.addAll(installedApps);

        ArrayAdapter<AppEntry> adapter = new ArrayAdapter<AppEntry>(this, 0, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout row = new LinearLayout(SettingsActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(20), dp(12), dp(20), dp(12));

                AppEntry entry = items.get(position);
                boolean isSelected = entry.pkg.equalsIgnoreCase(currentPkg);

                if (entry.icon != null) {
                    ImageView iv = new ImageView(SettingsActivity.this);
                    iv.setImageDrawable(entry.icon);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(32), dp(32));
                    ivLp.rightMargin = dp(14);
                    row.addView(iv, ivLp);
                }

                LinearLayout col = new LinearLayout(SettingsActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView t1 = new TextView(SettingsActivity.this);
                t1.setText(entry.label);
                t1.setTextColor(Color.parseColor(isSelected ? "#60A5FA" : "#F8FAFC"));
                t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                t1.setTypeface(isSelected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                col.addView(t1);

                if (!"none".equals(entry.pkg)) {
                    TextView t2 = new TextView(SettingsActivity.this);
                    t2.setText(entry.pkg);
                    t2.setTextColor(Color.parseColor("#94A3B8"));
                    t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    col.addView(t2);
                }

                if (isSelected) {
                    TextView check = new TextView(SettingsActivity.this);
                    check.setText("\u2713");
                    check.setTextColor(Color.parseColor("#60A5FA"));
                    check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
                    check.setTypeface(Typeface.DEFAULT_BOLD);
                    row.addView(check);
                }

                return row;
            }
        };

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setAdapter(adapter, (dialog, which) -> {
                dialog.dismiss();
                cb.onSelected(items.get(which).pkg);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}
