package com.mashvpn.riotech;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.android.volley.RequestQueue;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;
import com.mashvpn.riotech.api.Const;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.utils.Pref;
import com.mashvpn.riotech.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;


public class SplashActivity extends AppCompatActivity {

    Pref pref;
    private static final String LOG_TAG = "SplashActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash_screen);

        pref = new Pref(SplashActivity.this);
        getAll();
    }

    public void getAll() {
        StringRequest request = new StringRequest(Const.api + "?pkg=", response -> {
            try {
                JSONArray jsonArray = new JSONArray(response);
                if (jsonArray.length() > 0) {
                    JSONObject object = (JSONObject) jsonArray.get(0);
                    Const.SERVERS = object.optString("servers", "");
                    if (pref.getServer().getOvpn() == null || pref.getServer().getOvpn().length() < 5) {
                        setSingleServer();
                    }
                }
                startActivity(new Intent(SplashActivity.this, MainActivity.class));
                finish();
            } catch (Exception e) {
                Log.d(LOG_TAG, "Error parsing json: " + e.getMessage());
                // Fallback to offline/default
                startActivity(new Intent(SplashActivity.this, MainActivity.class));
                finish();
            }
        }, error -> {
            Log.d(LOG_TAG, "Network error: " + error.toString());
            // Fallback to offline/default
            startActivity(new Intent(SplashActivity.this, MainActivity.class));
            finish();
        });

        RequestQueue queue = Volley.newRequestQueue(SplashActivity.this);
        queue.add(request);
    }

    private void setSingleServer() {
        try {
            if (Const.SERVERS != null && !Const.SERVERS.isEmpty()) {
                JSONArray jsonArray = new JSONArray(Const.SERVERS);
                if (jsonArray.length() > 0) {
                    JSONObject object = (JSONObject) jsonArray.get(0);
                    Server server = new Server(
                            object.getString("name"),
                            Utils.imgUrl("flag/", object.getString("flagURL")),
                            object.getString("configFile"),
                            object.getString("username"),
                            object.getString("password")
                    );
                    pref.saveServer(server);
                }
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }
}
