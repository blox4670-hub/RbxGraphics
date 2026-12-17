package com.zertax.rbxgraphics;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.EnumMap;

/** Navigation and layout only. The same section views stay mounted when the window rotates. */
final class Dashboard extends LinearLayout {
    enum Section {
        HOME("nav.home", "nav.home"),
        GRAPHICS("Gráficos", "Gráficos y perfiles JSON"),
        PERFORMANCE("Rendimiento", "Rendimiento y benchmark"),
        AUDIO("Audio", "Audio y personalización"),
        COMPATIBILITY("Compatibilidad", "Compatibilidad y Shizuku"),
        SETTINGS("Ajustes", "Ajustes");

        final String label, title;

        Section(String label, String title) {
            this.label = label;
            this.title = title;
        }
    }

    private final EnumMap<Section, ScrollView> pages = new EnumMap<>(Section.class);
    private final EnumMap<Section, Button> tabs = new EnumMap<>(Section.class);
    private final LinearLayout body;
    private final FrameLayout content;
    private final TextView feedback;
    private View navigation;
    private boolean sideNavigation;
    private Section active = Section.HOME;

    Dashboard(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(MainActivity.BG);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(6), dp(16), dp(6));
        header.setMinimumHeight(dp(48));
        TextView name = text("RbxGraphics", 21, MainActivity.INK);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(name, new LayoutParams(0, -2, 1));
        header.addView(text(BuildConfig.VERSION_NAME, 12, MainActivity.MUTED));
        addView(header, new LayoutParams(-1, -2));

        View divider = new View(context);
        divider.setBackgroundColor(0xff293449);
        addView(divider, new LayoutParams(-1, dp(1)));

        body = new LinearLayout(context);
        addView(body, new LayoutParams(-1, 0, 1));
        content = new FrameLayout(context);
        body.addView(content);

        feedback = text("", 13, MainActivity.MUTED);
        feedback.setPadding(dp(16), dp(6), dp(16), dp(6));
        feedback.setMaxLines(2);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        feedback.setVisibility(GONE);
        addView(feedback, new LayoutParams(-1, -2));
    }

    LinearLayout page(Section section) {
        ScrollView scroll = new ScrollView(getContext());
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        scroll.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        TextView title = text(Lang.t(section.title), 22, MainActivity.INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        title.setPadding(0, 0, 0, dp(12));
        column.addView(title, new LayoutParams(-1, -2));
        scroll.addView(column, new FrameLayout.LayoutParams(-1, -2));
        scroll.setVisibility(GONE);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        pages.put(section, scroll);
        return column;
    }

    Section section() { return active; }

    void show(Section section) {
        if (section == active && pages.get(active).getVisibility() == VISIBLE) return;
        pages.get(active).setVisibility(GONE);
        active = section;
        pages.get(active).setVisibility(VISIBLE);
        highlight();
    }

    void feedback(String value) {
        feedback.setText(value);
        feedback.setVisibility(value.isEmpty() ? GONE : VISIBLE);
    }

    void adapt(Configuration config) {
        boolean wide = config.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int railWidth = dp(config.screenWidthDp > 0
                ? Math.max(112, Math.min(154, config.screenWidthDp / 3)) : 154);
        if (navigation != null && wide == sideNavigation) {
            if (wide && navigation.getLayoutParams().width != railWidth) {
                navigation.setLayoutParams(new LayoutParams(railWidth, -1));
            }
            return;
        }
        if (navigation != null) body.removeView(navigation);
        sideNavigation = wide;
        tabs.clear();
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(VERTICAL);
        list.setPadding(dp(6), dp(4), dp(6), dp(4));
        list.setBackgroundColor(0xff131b29);

        if (wide) {
            for (Section section : Section.values()) {
                Button tab = tab(section);
                tab.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                list.addView(tab, tabParams(-1, 0));
            }
            ScrollView rail = new ScrollView(getContext());
            rail.setFillViewport(true);
            rail.addView(list, new FrameLayout.LayoutParams(-1, -2));
            body.setOrientation(HORIZONTAL);
            body.addView(rail, 0, new LayoutParams(railWidth, -1));
            content.setLayoutParams(new LayoutParams(0, -1, 1));
            navigation = rail;
        } else {
            Section[] sections = Section.values();
            for (int offset = 0; offset < sections.length; offset += 3) {
                LinearLayout row = new LinearLayout(getContext());
                for (int index = offset; index < Math.min(offset + 3, sections.length); index++) {
                    row.addView(tab(sections[index]), tabParams(0, 1));
                }
                list.addView(row, new LayoutParams(-1, -2));
            }
            body.setOrientation(VERTICAL);
            content.setLayoutParams(new LayoutParams(-1, 0, 1));
            body.addView(list, new LayoutParams(-1, -2));
            navigation = list;
        }
        highlight();
    }

    private Button tab(Section section) {
        Button button = new Button(getContext());
        button.setAllCaps(false);
        button.setText(Lang.t(section.label));
        button.setTextSize(13);
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinimumHeight(dp(48));
        button.setMinHeight(dp(48));
        button.setMaxLines(2);
        button.setPadding(dp(4), 0, dp(4), 0);
        button.setOnClickListener(v -> show(section));
        tabs.put(section, button);
        return button;
    }

    private void highlight() {
        for (Section section : tabs.keySet()) {
            Button tab = tabs.get(section);
            boolean selected = section == active;
            tab.setSelected(selected);
            tab.setTextColor(selected ? MainActivity.MINT : MainActivity.INK);
            tab.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            tab.setBackground(new RippleDrawable(ColorStateList.valueOf(0x4078e0b1),
                    MainActivity.rounded(selected ? 0xff25384a : 0xff131b29, dp(9)), null));
        }
    }

    private LayoutParams tabParams(int width, int weight) {
        LayoutParams params = new LayoutParams(width, -2, weight);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        return params;
    }

    private TextView text(String value, int size, int color) {
        TextView label = new TextView(getContext());
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        return label;
    }

    private int dp(int size) { return MainActivity.dp(getContext(), size); }
}
