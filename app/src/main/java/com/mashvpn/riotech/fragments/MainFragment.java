package com.mashvpn.riotech.fragments;

import static android.app.Activity.RESULT_OK;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.VpnService;
import android.os.Bundle;
import android.os.RemoteException;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.databinding.DataBindingUtil;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.bumptech.glide.Glide;
import com.mashvpn.riotech.MainActivity;
import com.mashvpn.riotech.pro.PremiumActivity;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.activity.ServersActivity;
import com.mashvpn.riotech.databinding.FragmentMainBinding;
import com.mashvpn.riotech.interfaces.ChangeServer;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.pro.ProConfig;
import com.mashvpn.riotech.utils.CheckInternetConnection;

import de.blinkt.openvpn.OpenVpnApi;
import de.blinkt.openvpn.core.OpenVPNService;
import de.blinkt.openvpn.core.OpenVPNThread;
import de.blinkt.openvpn.core.VpnStatus;


public class MainFragment extends Fragment implements ChangeServer {

    Server server;
    CheckInternetConnection connection;
    OpenVPNThread vpnThread = new OpenVPNThread();
    OpenVPNService vpnService = new OpenVPNService();
    boolean vpnStart = false;
    FragmentMainBinding binding;
    View mView;
    static final int REQUEST_CODE = 101;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        if (mView == null) {
            binding = DataBindingUtil.inflate(inflater, R.layout.fragment_main, container, false);
            mView = binding.getRoot();

            initializeAll();

            if (ProConfig.isPremium(mView.getContext())) {
                binding.purchaseLayout.setVisibility(View.GONE);
            } else {
                binding.purchaseLayout.setVisibility(View.VISIBLE);
            }

            binding.purchaseLayout.setOnClickListener(view -> {
                Intent intent = new Intent(getActivity(), PremiumActivity.class);
                startActivity(intent);
            });

            binding.category.setOnClickListener(view -> {
                if (getActivity() != null) ((MainActivity) getActivity()).openCloseDrawer();
            });

        } else {
            if (mView.getParent() != null) {
                ((ViewGroup) mView.getParent()).removeView(mView);
            }
        }

        return mView;
    }

    private void initializeAll() {
        ((MainActivity) getActivity()).defaultServer.observe(getActivity(), currentServer -> {
            server = currentServer;
            if (vpnStart) {
                setStatus("CONNECTED");
            } else {
                setStatus("DISCONNECTED");
            }

            binding.countryName.setText(server.getCountry());
            updateCurrentVipServerIcon(server.getFlagUrl());

            if (((MainActivity) getActivity()).isActivateServer()) {
                prepareVpn();
            }
        });

        connection = new CheckInternetConnection();
        LocalBroadcastManager.getInstance(getActivity()).registerReceiver(broadcastReceiver, new IntentFilter("connectionState"));
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        binding.btnConnect.setOnClickListener(v -> {
            if (vpnStart) {
                confirmDisconnect();
            } else {
                prepareVpn();
            }
        });

        binding.currentConnectionLayout.setOnClickListener(v -> {
            if (getActivity() != null) {
                Intent mIntent = new Intent(getActivity(), ServersActivity.class);
                getActivity().startActivityForResult(mIntent, REQUEST_CODE);
            }
        });

        isServiceRunning();

        VpnStatus.initLogCache(getActivity().getCacheDir());
    }

    public void confirmDisconnect() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getActivity());
        builder.setMessage(getActivity().getString(R.string.connection_close_confirm));
        builder.setPositiveButton(getActivity().getString(R.string.yes), (dialog, id) -> stopVpn());
        builder.setNegativeButton(getActivity().getString(R.string.no), (dialog, id) -> {});
        AlertDialog dialog = builder.create();
        dialog.show();
    }

    private void prepareVpn() {
        if (!vpnStart) {
            if (getInternetStatus()) {
                Intent intent = VpnService.prepare(getContext());
                if (intent != null) {
                    startActivityForResult(intent, 1);
                } else {
                    startVpn();
                }
                setStatus("connecting");
            } else {
                showToast("You have no internet connection!");
            }
        } else if (stopVpn()) {
            showToast("Disconnected successfully");
        }
    }

    public boolean stopVpn() {
        try {
            vpnThread.stop();
            setStatus("DISCONNECTED");
            vpnStart = false;
            return true;
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK) {
            startVpn();
        } else {
            showToast("Permission Denied!");
        }
    }

    public boolean getInternetStatus() {
        return connection.netCheck(getActivity());
    }

    public void isServiceRunning() {
        setStatus(vpnService.getStatus());
    }

    private void startVpn() {
        try {
            OpenVpnApi.startVpn(getContext(), server.getOvpn(), server.getCountry(), server.getOvpnUserName(), server.getOvpnUserPassword());
            binding.logTv.setText("Connecting...");
            vpnStart = true;
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void setStatus(String connectionState) {
        if (connectionState != null) {
            switch (connectionState) {
                case "DISCONNECTED":
                    vpnStart = false;
                    vpnService.setDefaultStatus();
                    binding.logTv.setText("Tap to connect");
                    binding.btnConnect.setBackgroundResource(R.drawable.stop);
                    binding.mainBack.setBackgroundResource(R.drawable.connected);
                    binding.lottie.setVisibility(View.INVISIBLE);
                    break;

                case "CONNECTED":
                    vpnStart = true;
                    binding.logTv.setText("Connected");
                    binding.btnConnect.setBackgroundResource(R.drawable.start);
                    binding.mainBack.setBackgroundResource(R.drawable.disconnect);
                    binding.lottie.setVisibility(View.VISIBLE);
                    break;

                case "WAIT":
                case "AUTH":
                case "NONETWORK":
                    binding.logTv.setText("Connecting...");
                    break;

                case "RECONNECTING":
                    binding.logTv.setText("Reconnecting...");
                    break;
            }
        }
    }

    BroadcastReceiver broadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                setStatus(intent.getStringExtra("state"));
            } catch (Exception e) {
                e.printStackTrace();
            }

            try {
                String duration = intent.getStringExtra("duration");
                String lastPacketReceive = intent.getStringExtra("lastPacketReceive");
                String byteIn = intent.getStringExtra("byteIn");
                String byteOut = intent.getStringExtra("byteOut");

                if (duration == null) duration = "00:00:00";
                if (lastPacketReceive == null) lastPacketReceive = "0";
                if (byteIn == null) byteIn = "00.00KB";
                if (byteOut == null) byteOut = "00.00KB";
                updateConnectionStatus(duration, byteIn, byteOut);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    };

    public void updateConnectionStatus(String duration, String byteIn, String byteOut) {
        binding.durationTv.setText("Time: " + duration);
        String byteinKb = byteIn.split("-")[0];
        String byteoutKb = byteOut.split("-")[0];
        binding.byteInTv.setText(byteinKb);
        binding.byteOutTv.setText(byteoutKb);
    }

    public void showToast(String message) {
        Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
    }

    public void updateCurrentVipServerIcon(String serverIcon) {
        Glide.with(getActivity()).load(serverIcon).into(binding.selectedServerIcon);
    }

    @Override
    public void newServer(Server server) {
        this.server = server;
        if (vpnStart) {
            stopVpn();
        }
        prepareVpn();
    }
}
