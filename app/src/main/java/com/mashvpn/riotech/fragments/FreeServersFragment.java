package com.mashvpn.riotech.fragments;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.mashvpn.riotech.MainActivity;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.activity.CustomConfigActivity;
import com.mashvpn.riotech.adapter.FreeServerAdapter;
import com.mashvpn.riotech.api.Const;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.utils.Pref;
import com.mashvpn.riotech.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

public class FreeServersFragment extends Fragment implements FreeServerAdapter.OnSelectListener {

    private RecyclerView recyclerView;
    private FreeServerAdapter serverAdapter;
    private View emptyState;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View layout = inflater.inflate(R.layout.fragment_free_server, container, false);

        recyclerView = layout.findViewById(R.id.recycler_free);
        emptyState = layout.findViewById(R.id.empty_free_state);
        View btnImportCustom = layout.findViewById(R.id.btn_empty_import_custom);

        serverAdapter = new FreeServerAdapter(getActivity());
        serverAdapter.setOnSelectListener(this);
        recyclerView.setAdapter(serverAdapter);

        if (btnImportCustom != null) {
            btnImportCustom.setOnClickListener(v -> {
                if (getActivity() instanceof com.mashvpn.riotech.activity.ServersActivity) {
                    ((com.mashvpn.riotech.activity.ServersActivity) getActivity()).openCustomConfigManager();
                } else if (getActivity() != null) {
                    startActivity(new Intent(getActivity(), CustomConfigActivity.class));
                }
            });
        }

        loadServers();
        return layout;
    }

    private void loadServers() {
        ArrayList<Server> servers = new ArrayList<>();
        if (!TextUtils.isEmpty(Const.SERVERS)) {
            try {
                JSONArray jsonArray = new JSONArray(Const.SERVERS);
                for (int i = 0; i < jsonArray.length(); i++) {
                    JSONObject object = (JSONObject) jsonArray.get(i);
                    if (object.optString("type").contains("1")) {
                        servers.add(new Server(
                                object.getString("name"),
                                Utils.imgUrl("flag/", object.getString("flagURL")),
                                object.getString("configFile"),
                                object.getString("username"),
                                object.getString("password")
                        ));
                    }
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        serverAdapter.setData(servers);
        if (emptyState != null) {
            emptyState.setVisibility(servers.isEmpty() ? View.VISIBLE : View.GONE);
            recyclerView.setVisibility(servers.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    @Override
    public void onSelected(Server server) {
        if (getActivity() != null) {
            Intent mIntent = new Intent();
            mIntent.putExtra(MainActivity.EXTRA_SERVER, server);
            mIntent.putExtra(MainActivity.EXTRA_CONNECT_NOW, true);

            Pref pref = new Pref(getActivity());
            pref.saveServer(server);

            getActivity().setResult(Activity.RESULT_OK, mIntent);
            getActivity().finish();
        }
    }
}
