package com.mashvpn.riotech.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.mashvpn.riotech.R;
import com.mashvpn.riotech.adapter.VipServerAdapter;
import com.mashvpn.riotech.api.Const;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.utils.Pref;
import com.mashvpn.riotech.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;



public class VipServersFragment extends Fragment implements VipServerAdapter.OnSelectListener {


    RecyclerView recyclerView;
    VipServerAdapter serverAdapter;
    View layout;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        layout = inflater.inflate(R.layout.fragment_vip_server, container, false);

        recyclerView = layout.findViewById(R.id.recycler_vip);

        serverAdapter = new VipServerAdapter(getActivity());

        serverAdapter.setOnSelectListener(this);
        recyclerView.setAdapter(serverAdapter);

        loadServers();

        return layout;
    }

    private void loadServers() {
        ArrayList<Server> servers = new ArrayList<>();
        try {
            JSONArray jsonArray = new JSONArray(Const.SERVERS);
            for (int i = 0; i < jsonArray.length(); i++) {

                JSONObject object = (JSONObject) jsonArray.get(i);

                if (object.getString("type").contains("0")) {

                    Log.d("dddddddddddd", "loadServers: " + Utils.imgUrl("flag/", object.getString("flagURL")));

                    servers.add(new Server(object.getString("name"),
                            Utils.imgUrl("flag/", object.getString("flagURL")),
                            object.getString("configFile"),
                            object.getString("username"),
                            object.getString("password")
                    ));
                    Log.v("Servers", object.getString("configFile"));

                }
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        serverAdapter.setData(servers);
    }


    @Override
    public void onSelected(Server server) {
        if (getActivity() != null) {
            Intent mIntent = new Intent();
            mIntent.putExtra("server", server);

            Pref pref = new Pref(getActivity());
            pref.saveServer(server);

            getActivity().setResult(getActivity().RESULT_OK, mIntent);
            getActivity().finish();
        }
    }
}