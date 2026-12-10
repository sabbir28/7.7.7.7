package com.mashvpn.riotech.pro;

import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.mashvpn.riotech.R;
import com.mashvpn.riotech.utils.Utils;

public class PremiumActivity extends AppCompatActivity {

    RecyclerView recyclerView;
    ProgressBar loader;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.pro_activity_premium);

        recyclerView = findViewById(R.id.recycler_premium);
        loader = findViewById(R.id.loader_premium);
        if (loader != null) {
            loader.setVisibility(View.GONE);
        }

        TextView infotext = findViewById(R.id.infopro);
        if (infotext != null) {
            infotext.setText("7.7.7.7+ Benefits\n\n" +
                    "• Priority access to all global 7.7.7.7+ edge locations\n" +
                    "• Unlimited encrypted OpenVPN & custom .ovpn throughput\n" +
                    "• Strict zero-log private routing\n\n" +
                    "Current Status: " + (ProConfig.isPremium(this) ? "7.7.7.7+ Active" : "Standard (Free & Custom Configs Enabled)"));
        }

        Utils.setTools(getString(R.string.app_plus_name), PremiumActivity.this);
    }
}
