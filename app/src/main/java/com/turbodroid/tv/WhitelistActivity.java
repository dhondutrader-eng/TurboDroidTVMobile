package com.turbodroid.tv;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public class WhitelistActivity extends Activity {

    private final List<String> packageNames = new ArrayList<String>();
    private final List<String> displayLabels = new ArrayList<String>();
    private Set<String> whitelist;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_whitelist);

        ListView listView = findViewById(R.id.list_whitelist);
        listView.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        whitelist = GuardConfig.getWhitelist(this);

        PackageManager pm = getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);
        Collections.sort(apps, new Comparator<ApplicationInfo>() {
            @Override
            public int compare(ApplicationInfo a, ApplicationInfo b) {
                return pm.getApplicationLabel(a).toString()
                        .compareToIgnoreCase(pm.getApplicationLabel(b).toString());
            }
        });

        for (ApplicationInfo app : apps) {
            boolean isUserApp = (app.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
            if (!isUserApp && !whitelist.contains(app.packageName)) continue;
            if (app.packageName.equals(getPackageName())) continue;
            packageNames.add(app.packageName);
            displayLabels.add(pm.getApplicationLabel(app).toString() + "\n" + app.packageName);
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this,
                android.R.layout.simple_list_item_multiple_choice,
                displayLabels
        );
        listView.setAdapter(adapter);

        for (int i = 0; i < packageNames.size(); i++) {
            listView.setItemChecked(i, whitelist.contains(packageNames.get(i)));
        }

        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                String pkg = packageNames.get(position);
                if (listView.isItemChecked(position)) {
                    whitelist.add(pkg);
                } else {
                    whitelist.remove(pkg);
                }
                GuardConfig.setWhitelist(WhitelistActivity.this, whitelist);
                Toast.makeText(WhitelistActivity.this, "Whitelist saved", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
