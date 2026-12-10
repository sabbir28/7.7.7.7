package com.mashvpn.riotech.activity;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.tabs.TabLayout;
import com.mashvpn.riotech.MainActivity;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.adapter.TabAdapter;
import com.mashvpn.riotech.fragments.CustomConfigsFragment;
import com.mashvpn.riotech.fragments.FreeServersFragment;
import com.mashvpn.riotech.fragments.VipServersFragment;
import com.mashvpn.riotech.utils.Utils;

public class ServersActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_servers);

        ViewPager viewPager = findViewById(R.id.viewPager);
        TabLayout tabLayout = findViewById(R.id.tabLayout);
        TabAdapter adapter = new TabAdapter(getSupportFragmentManager());

        adapter.addFragment(new FreeServersFragment(), getString(R.string.tab_free));
        adapter.addFragment(new VipServersFragment(), getString(R.string.tab_premium));
        adapter.addFragment(new CustomConfigsFragment(), getString(R.string.tab_custom));
        viewPager.setAdapter(adapter);
        tabLayout.setupWithViewPager(viewPager);

        Utils.setTools(getString(R.string.servers_title), ServersActivity.this);
    }

    public void openCustomConfigManager() {
        Intent intent = new Intent(this, CustomConfigActivity.class);
        startActivityForResult(intent, MainActivity.REQUEST_CODE_CUSTOM);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == MainActivity.REQUEST_CODE_CUSTOM && resultCode == RESULT_OK && data != null) {
            setResult(RESULT_OK, data);
            finish();
        }
    }
}
