package com.focuslock.app;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.AsyncTask;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AppPickerActivity extends AppCompatActivity {

    public static final String RESULT_ALLOWED_APPS = "allowed_apps_result";
    public static final int MAX_APPS = 5;

    private List<AppInfo> allApps = new ArrayList<>();
    private List<AppInfo> filteredApps = new ArrayList<>();
    private AppPickerAdapter adapter;
    private TextView tvCounter, tvHint;
    private MaterialButton btnConfirm;
    private CircularProgressIndicator progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_picker);

        tvCounter   = findViewById(R.id.tv_selected_count);
        tvHint      = findViewById(R.id.tv_hint);
        btnConfirm  = findViewById(R.id.btn_confirm_apps);
        progressBar = findViewById(R.id.progress_loading);

        RecyclerView rv = findViewById(R.id.rv_apps);
        rv.setLayoutManager(new LinearLayoutManager(this));

        adapter = new AppPickerAdapter(filteredApps, MAX_APPS, count -> {
            tvCounter.setText(count + " / " + MAX_APPS + " selected");
            btnConfirm.setEnabled(count > 0);
            tvHint.setVisibility(count >= MAX_APPS ? View.VISIBLE : View.GONE);
        });
        rv.setAdapter(adapter);

        TextInputEditText etSearch = findViewById(R.id.et_search_app);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                filterApps(s.toString().toLowerCase());
            }
        });

        btnConfirm.setOnClickListener(v -> {
            Set<String> selected = new HashSet<>();
            for (AppInfo a : allApps) if (a.isSelected) selected.add(a.packageName);
            Intent result = new Intent();
            result.putStringArrayListExtra(RESULT_ALLOWED_APPS, new ArrayList<>(selected));
            setResult(RESULT_OK, result);
            finish();
        });

        findViewById(R.id.btn_back_picker).setOnClickListener(v -> finish());

        loadApps();
    }

    private void loadApps() {
        progressBar.setVisibility(View.VISIBLE);
        new AsyncTask<Void, Void, List<AppInfo>>() {
            @Override
            protected List<AppInfo> doInBackground(Void... v) {
                PackageManager pm = getPackageManager();
                List<ApplicationInfo> installed = pm.getInstalledApplications(PackageManager.GET_META_DATA);
                List<AppInfo> list = new ArrayList<>();
                for (ApplicationInfo ai : installed) {
                    // Skip system packages without launcher intent
                    Intent launcher = new Intent(Intent.ACTION_MAIN, null);
                    launcher.addCategory(Intent.CATEGORY_LAUNCHER);
                    launcher.setPackage(ai.packageName);
                    if (pm.resolveActivity(launcher, 0) == null) continue;
                    // Skip our own package
                    if (ai.packageName.equals(getPackageName())) continue;

                    AppInfo info = new AppInfo(
                            ai.packageName,
                            pm.getApplicationLabel(ai).toString(),
                            pm.getApplicationIcon(ai)
                    );
                    list.add(info);
                }
                Collections.sort(list, (a, b) -> a.appName.compareToIgnoreCase(b.appName));
                return list;
            }

            @Override
            protected void onPostExecute(List<AppInfo> result) {
                progressBar.setVisibility(View.GONE);
                allApps.clear();
                allApps.addAll(result);
                filterApps("");
            }
        }.execute();
    }

    private void filterApps(String query) {
        filteredApps.clear();
        for (AppInfo a : allApps) {
            if (query.isEmpty()
                    || a.appName.toLowerCase().contains(query)
                    || a.packageName.toLowerCase().contains(query)) {
                filteredApps.add(a);
            }
        }
        adapter.notifyDataSetChanged();
    }
}
