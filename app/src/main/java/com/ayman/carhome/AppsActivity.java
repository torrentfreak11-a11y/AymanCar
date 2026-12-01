package com.ayman.carhome;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** All installed apps — a launcher must always give access to every app. */
public class AppsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float d = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        root.setLayoutDirection(LinearLayout.LAYOUT_DIRECTION_LTR);
        int pad = (int) (20 * d);
        root.setPadding(pad, pad, pad, 0);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("All apps");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(28);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView back = new TextView(this);
        back.setText("✕  Close");
        back.setTextColor(0xFFFFFFFF);
        back.setTextSize(20);
        back.setBackgroundResource(R.drawable.bg_chip);
        back.setPadding((int) (24 * d), (int) (12 * d), (int) (24 * d), (int) (12 * d));
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        root.addView(bar);

        List<AppPicker.App> apps = AppPicker.load(this);
        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth((int) (130 * d));
        grid.setVerticalSpacing((int) (12 * d));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setAdapter(new AppPicker.AppsAdapter(this, apps, 64, 15, false));
        grid.setOnItemClickListener((p, v, pos, id) -> {
            AppPicker.launch(this, apps.get(pos).pkg);
            finish();
        });
        grid.setOnItemLongClickListener((p, v, pos, id) -> {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + apps.get(pos).pkg)));
            return true;
        });
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        gl.topMargin = (int) (16 * d);
        root.addView(grid, gl);
        setContentView(root);
    }
}
