package com.mashvpn.riotech;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.MutableLiveData;

import com.google.android.material.navigation.NavigationView;
import com.mashvpn.riotech.activity.CustomConfigActivity;
import com.mashvpn.riotech.activity.ServersActivity;
import com.mashvpn.riotech.fragments.MainFragment;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.pro.PremiumActivity;
import com.mashvpn.riotech.utils.Pref;

public class MainActivity extends AppCompatActivity implements NavigationView.OnNavigationItemSelectedListener {

    public static final String TAG = "MainActivity";
    public static final int REQUEST_CODE_SERVER = 101;
    public static final int REQUEST_CODE_CUSTOM = 102;
    public static final String EXTRA_SERVER = "server";
    public static final String EXTRA_CONNECT_NOW = "connect_now";

    public MutableLiveData<Server> defaultServer = new MutableLiveData<>();
    private Fragment fragment;
    private DrawerLayout drawer;
    private Pref preference;
    private boolean activateServer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main_drawer);

        preference = new Pref(this);
        initializeAll();
        openScreen(fragment, false);
    }

    private void initializeAll() {
        drawer = findViewById(R.id.drawer_layout);
        NavigationView navigationView = findViewById(R.id.nav_view);
        navigationView.setNavigationItemSelectedListener(this);

        fragment = new MainFragment();
        defaultServer.setValue(preference.getServer());
    }

    public void openCloseDrawer() {
        if (drawer.isDrawerOpen(GravityCompat.START)) {
            drawer.closeDrawer(GravityCompat.START, true);
        } else {
            drawer.openDrawer(GravityCompat.START, true);
        }
    }

    public void openServersScreen() {
        Intent intent = new Intent(this, ServersActivity.class);
        startActivityForResult(intent, REQUEST_CODE_SERVER);
    }

    public void openCustomConfigScreen() {
        Intent intent = new Intent(this, CustomConfigActivity.class);
        startActivityForResult(intent, REQUEST_CODE_CUSTOM);
    }

    void openScreen(Fragment fragmentClass, boolean addToBackStack) {
        FragmentManager manager = getSupportFragmentManager();
        try {
            FragmentTransaction transaction = manager.beginTransaction();
            if (addToBackStack) transaction.addToBackStack(fragmentClass.getTag());
            transaction.replace(R.id.container, fragmentClass);
            transaction.commitAllowingStateLoss();
            manager.executePendingTransactions();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onStop() {
        if (defaultServer.getValue() != null) {
            preference.saveServer(defaultServer.getValue());
        } else {
            defaultServer.setValue(preference.getServer());
        }
        super.onStop();
    }

    @Override
    public boolean onNavigationItemSelected(MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.nav_custom_config) {
            openCustomConfigScreen();
        } else if (id == R.id.nav_servers) {
            openServersScreen();
        } else if (id == R.id.nav_pro) {
            startActivity(new Intent(this, PremiumActivity.class));
        } else if (id == R.id.nav_share) {
            Intent sharingIntent = new Intent(Intent.ACTION_SEND);
            sharingIntent.setType("text/plain");
            sharingIntent.putExtra(Intent.EXTRA_TEXT, getString(R.string.share_message));
            sharingIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name));
            startActivity(Intent.createChooser(sharingIntent, getString(R.string.app_name)));
        } else if (id == R.id.nav_rate) {
            final String appPackageName = getPackageName();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + appPackageName)));
            } catch (android.content.ActivityNotFoundException anfe) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + appPackageName)));
            }
        } else if (id == R.id.nav_policy) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_policy_link))));
        }

        drawer.closeDrawer(GravityCompat.START);
        return true;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode == RESULT_OK && data != null) {
            if (requestCode == REQUEST_CODE_SERVER || requestCode == REQUEST_CODE_CUSTOM) {
                Server server = data.getParcelableExtra(EXTRA_SERVER);
                if (server != null) {
                    activateServer = data.getBooleanExtra(EXTRA_CONNECT_NOW, true);
                    preference.saveServer(server);
                    defaultServer.postValue(server);
                }
            }
        }
    }

    public boolean consumeActivateServer() {
        boolean shouldActivate = activateServer;
        activateServer = false;
        return shouldActivate;
    }
}
