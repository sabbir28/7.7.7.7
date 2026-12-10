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
            infotext.setText("Subscription Information\n\n" +
                    "Unlock all VIP servers and enjoy unlimited high-speed secure VPN access.\n\n" +
                    "Status: " + (ProConfig.isPremium(this) ? "VIP Premium Active" : "Free Version"));
        }

        Utils.setTools("Premium Plan", PremiumActivity.this);
    }
}
