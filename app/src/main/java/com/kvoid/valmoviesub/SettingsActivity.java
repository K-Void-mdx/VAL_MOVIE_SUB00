package com.kvoid.valmoviesub;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.Spinner;

import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    private static final int[] SEEK = {10, 20, 30};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        final SharedPreferences sp = getSharedPreferences("val", MODE_PRIVATE);

        CheckBox auto = findViewById(R.id.set_autoplay);
        auto.setChecked(sp.getBoolean("autoplay", true));
        auto.setOnCheckedChangeListener((v, c) ->
                sp.edit().putBoolean("autoplay", c).apply());

        Spinner seek = findViewById(R.id.set_seek);
        ArrayAdapter<CharSequence> ad = ArrayAdapter.createFromResource(
                this, R.array.seek_options, android.R.layout.simple_spinner_item);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        seek.setAdapter(ad);

        int cur = sp.getInt("seek", 10);
        int sel = 0;
        for (int i = 0; i < SEEK.length; i++) {
            if (SEEK[i] == cur) sel = i;
        }
        seek.setSelection(sel);
        seek.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                sp.edit().putInt("seek", SEEK[pos]).apply();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        findViewById(R.id.set_done).setOnClickListener(v -> finish());
    }
}
