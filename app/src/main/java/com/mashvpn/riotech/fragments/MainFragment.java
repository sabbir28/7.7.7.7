package com.mashvpn.riotech.fragments;

import static android.app.Activity.RESULT_OK;

import android.animation.ObjectAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.VpnService;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.databinding.DataBindingUtil;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.bumptech.glide.Glide;
import com.mashvpn.riotech.MainActivity;
import com.mashvpn.riotech.R;
import com.mashvpn.riotech.databinding.FragmentMainBinding;
import com.mashvpn.riotech.interfaces.ChangeServer;
import com.mashvpn.riotech.model.CustomConfig;
import com.mashvpn.riotech.model.Server;
import com.mashvpn.riotech.pro.PremiumActivity;
import com.mashvpn.riotech.pro.ProConfig;
import com.mashvpn.riotech.utils.CheckInternetConnection;
import com.mashvpn.riotech.utils.CustomConfigManager;

import java.util.List;

import de.blinkt.openvpn.OpenVpnApi;
import de.blinkt.openvpn.core.LogItem;
import de.blinkt.openvpn.core.OpenVPNService;
import de.blinkt.openvpn.core.OpenVPNThread;
import de.blinkt.openvpn.core.VpnStatus;

public class MainFragment extends Fragment implements ChangeServer {

    private static final int REQUEST_VPN_PERMISSION = 1;

    private Server server;
    private CheckInternetConnection connection;
    private boolean vpnStart = false;
    private boolean useProxyMode = false;
    private com.mashvpn.riotech.proxy.LocalTlsSniProxy activeSniProxy;
    private boolean userInitiatedDisconnect = false;
    private boolean hadConnectionAttempt = false;
    private final java.util.LinkedList<String> vpnLogBuffer = new java.util.LinkedList<>();
    private final VpnStatus.LogListener vpnLogListener = logItem -> {
        if (logItem == null || getContext() == null) return;
        String msg = logItem.getString(getContext());
        if (TextUtils.isEmpty(msg)) return;
        synchronized (vpnLogBuffer) {
            vpnLogBuffer.add(msg);
            while (vpnLogBuffer.size() > 100) {
                vpnLogBuffer.removeFirst();
            }
        }
    };
    private FragmentMainBinding binding;
    private View mView;
    private boolean receiverRegistered = false;
    private CustomConfigManager customConfigManager;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        if (mView == null) {
            binding = DataBindingUtil.inflate(inflater, R.layout.fragment_main, container, false);
            mView = binding.getRoot();
            customConfigManager = new CustomConfigManager(requireContext());

            initializeAll();

            if (ProConfig.isPremium(mView.getContext())) {
                binding.purchaseLayout.setVisibility(View.GONE);
            } else {
                binding.purchaseLayout.setVisibility(View.VISIBLE);
            }

            binding.purchaseLayout.setOnClickListener(view ->
                    startActivity(new Intent(getActivity(), PremiumActivity.class)));

            binding.category.setOnClickListener(view -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openCloseDrawer();
                }
            });
        } else {
            if (mView.getParent() != null) {
                ((ViewGroup) mView.getParent()).removeView(mView);
            }
        }

        return mView;
    }

    private void initializeAll() {
        MainActivity activity = (MainActivity) getActivity();
        if (activity != null) {
            activity.defaultServer.observe(getViewLifecycleOwner(), currentServer -> {
                server = currentServer;
                bindServerCard(server);

                if (activity.consumeActivateServer()) {
                    if (vpnStart) {
                        stopVpn();
                    }
                    prepareVpn();
                } else {
                    setStatus(OpenVPNService.getStatus());
                }
            });
        }

        connection = new CheckInternetConnection();
        if (getActivity() != null && !receiverRegistered) {
            LocalBroadcastManager.getInstance(getActivity())
                    .registerReceiver(broadcastReceiver, new IntentFilter("connectionState"));
            receiverRegistered = true;
        }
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
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openServersScreen();
            }
        });

        binding.btnCustomConfig.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openCustomConfigScreen();
            }
        });

        isServiceRunning();
        refreshCustomConfigSummary();
        if (getActivity() != null) {
            VpnStatus.initLogCache(getActivity().getCacheDir());
            VpnStatus.addLogListener(vpnLogListener);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshCustomConfigSummary();
        refreshProxySummary();
    }

    @Override
    public void onDestroy() {
        if (getActivity() != null && receiverRegistered) {
            LocalBroadcastManager.getInstance(getActivity()).unregisterReceiver(broadcastReceiver);
            VpnStatus.removeLogListener(vpnLogListener);
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    private void refreshProxySummary() {
        // Proxy selection is now managed under Custom VPN Profiles
    }

    private void refreshCustomConfigSummary() {
        if (customConfigManager == null || binding == null) return;
        List<CustomConfig> configs = customConfigManager.getAll();
        if (configs.isEmpty()) {
            binding.customConfigCountTv.setText(R.string.custom_config_subtitle);
        } else {
            int count = configs.size();
            binding.customConfigCountTv.setText(count == 1
                    ? "1 custom .ovpn profile saved"
                    : count + " custom .ovpn profiles saved");
        }
    }

    private void bindServerCard(Server current) {
        if (binding == null || getContext() == null) return;
        if (current == null || !current.hasValidConfig()) {
            binding.countryName.setText("No Config Selected");
            binding.serverSubtitle.setText(R.string.select_server_hint);
            binding.modeBadge.setText(R.string.mode_warp_badge);
            binding.modeBadge.setBackgroundResource(R.drawable.bg_pill_neutral);
            binding.modeBadge.setTextColor(ContextCompat.getColor(getContext(), R.color.ink_secondary));
            binding.selectedServerIcon.setImageResource(R.drawable.ic_globe);
            return;
        }

        binding.countryName.setText(TextUtils.isEmpty(current.getCountry()) ? "7.7.7.7 Tunnel" : current.getCountry());

        if (current.isCustom()) {
            binding.modeBadge.setText(R.string.mode_custom_badge);
            binding.modeBadge.setBackgroundResource(R.drawable.bg_pill_orange_soft);
            binding.modeBadge.setTextColor(ContextCompat.getColor(getContext(), R.color.brand_orange_dark));

            String endpoint = current.getEndpoint();
            if (TextUtils.isEmpty(endpoint)) {
                endpoint = CustomConfigManager.extractEndpointSummary(current.getOvpn());
            }
            binding.serverSubtitle.setText("Custom .ovpn · " + endpoint);
            binding.selectedServerIcon.setImageResource(R.drawable.ic_custom_config);
        } else {
            binding.modeBadge.setText(R.string.mode_warp_badge);
            binding.modeBadge.setBackgroundResource(R.drawable.bg_pill_neutral);
            binding.modeBadge.setTextColor(ContextCompat.getColor(getContext(), R.color.ink_secondary));
            binding.serverSubtitle.setText("7.7.7.7 Encrypted Node");
            updateCurrentServerIcon(current.getFlagUrl());
        }
    }

    public void confirmDisconnect() {
        if (getActivity() == null) return;
        new AlertDialog.Builder(getActivity())
                .setTitle(R.string.app_name)
                .setMessage(getString(R.string.connection_close_confirm))
                .setPositiveButton(getString(R.string.yes), (dialog, id) -> stopVpn())
                .setNegativeButton(getString(R.string.no), null)
                .show();
    }

    private void showNoConfigPrompt() {
        if (getActivity() == null) return;
        new AlertDialog.Builder(getActivity())
                .setTitle("Select a VPN Profile")
                .setMessage("Choose a server location or import your own custom .ovpn configuration file to connect.")
                .setPositiveButton("Import .ovpn", (d, w) -> {
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).openCustomConfigScreen();
                    }
                })
                .setNeutralButton("Proxy Settings", (d, w) -> showProxyConfigDialog())
                .setNeutralButton("Locations", (d, w) -> {
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).openServersScreen();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private boolean hasActiveProxy() {
        if (getContext() == null) return false;
        com.mashvpn.riotech.proxy.ProxyConfig active =
                new com.mashvpn.riotech.proxy.ProxyManager(getContext()).getActiveProxy();
        return active != null && active.isValid();
    }

    private void prepareVpn() {
        if (useProxyMode) {
            if (!hasActiveProxy()) {
                showProxyConfigDialog();
                return;
            }
        } else if (server == null || !server.hasValidConfig()) {
            showNoConfigPrompt();
            return;
        }

        if (!vpnStart) {
            if (getInternetStatus()) {
                Intent intent = VpnService.prepare(getContext());
                if (intent != null) {
                    startActivityForResult(intent, REQUEST_VPN_PERMISSION);
                } else {
                    startVpn();
                }
                setStatus("CONNECTING");
            } else {
                showToast("No internet connection detected");
            }
        } else if (stopVpn()) {
            showToast("Disconnected");
        }
    }

    public boolean stopVpn() {
        try {
            userInitiatedDisconnect = true;
            hadConnectionAttempt = false;
            OpenVPNThread.stop();
            if (activeSniProxy != null) {
                activeSniProxy.stop();
                activeSniProxy = null;
            }
            if (getContext() != null) {
                Intent stopProxy = new Intent(getContext(), com.mashvpn.riotech.proxy.ProxyVpnService.class);
                stopProxy.setAction(com.mashvpn.riotech.proxy.ProxyVpnService.ACTION_DISCONNECT);
                getContext().startService(stopProxy);
            }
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
        if (requestCode == REQUEST_VPN_PERMISSION) {
            if (resultCode == RESULT_OK) {
                startVpn();
            } else {
                setStatus("DISCONNECTED");
                showToast("VPN permission denied");
            }
        }
    }

    public boolean getInternetStatus() {
        return getActivity() != null && connection.netCheck(getActivity());
    }

    public void isServiceRunning() {
        setStatus(OpenVPNService.getStatus());
    }

    private void startVpn() {
        if (getContext() == null) {
            setStatus("DISCONNECTED");
            return;
        }
        if (useProxyMode) {
            if (hasActiveProxy()) {
                Intent proxyIntent = new Intent(getContext(), com.mashvpn.riotech.proxy.ProxyVpnService.class);
                proxyIntent.setAction(com.mashvpn.riotech.proxy.ProxyVpnService.ACTION_CONNECT);
                androidx.core.content.ContextCompat.startForegroundService(getContext(), proxyIntent);
                vpnStart = true;
                setStatus("CONNECTING");
                return;
            }
            setStatus("DISCONNECTED");
            showProxyConfigDialog();
            return;
        }
        if (server == null || !server.hasValidConfig()) {
            setStatus("DISCONNECTED");
            showNoConfigPrompt();
            return;
        }

        try {
            userInitiatedDisconnect = false;
            hadConnectionAttempt = true;
            synchronized (vpnLogBuffer) {
                vpnLogBuffer.clear();
            }
            String profileName = TextUtils.isEmpty(server.getCountry()) ? "7.7.7.7 VPN" : server.getCountry();
            String username = server.getOvpnUserName() == null ? "" : server.getOvpnUserName();
            String password = server.getOvpnUserPassword() == null ? "" : server.getOvpnUserPassword();

            String preparedOvpn = CustomConfigManager.prepareOvpnConfig(server.getOvpn());
            String effectiveSni = "";
            if (server != null && !TextUtils.isEmpty(server.getSniHost())) {
                effectiveSni = server.getSniHost();
            } else {
                com.mashvpn.riotech.proxy.SniConfig sniConfig =
                        com.mashvpn.riotech.proxy.SniConfig.load(getContext());
                if (sniConfig.isEnabled() && sniConfig.isValid() && !TextUtils.isEmpty(sniConfig.getHostname())) {
                    effectiveSni = sniConfig.getHostname();
                }
            }

            if (!TextUtils.isEmpty(effectiveSni)) {
                String[] endpoint = extractRemoteHostPort(preparedOvpn);
                if (endpoint != null) {
                    if (activeSniProxy != null) {
                        activeSniProxy.stop();
                    }
                    activeSniProxy = new com.mashvpn.riotech.proxy.LocalTlsSniProxy(
                            endpoint[0], Integer.parseInt(endpoint[1]), effectiveSni);
                    int localPort = activeSniProxy.start();
                    preparedOvpn = rewriteRemoteForLocalSniProxy(preparedOvpn, localPort);
                }
            }
            OpenVpnApi.startVpn(getContext(), preparedOvpn, profileName, username, password);
            vpnStart = true;
            setStatus("CONNECTING");
        } catch (Exception e) {
            e.printStackTrace();
            vpnStart = false;
            setStatus("DISCONNECTED");
            String msg = e.getMessage();
            showToast(TextUtils.isEmpty(msg) ? "Failed to start VPN config" : msg);
        }
    }

    public void setStatus(String connectionState) {
        if (binding == null || getContext() == null) return;
        if (connectionState == null) connectionState = "DISCONNECTED";

        switch (connectionState) {
            case "DISCONNECTED":
            case "EXITING":
                vpnStart = false;
                OpenVPNService.setDefaultStatus();
                binding.btnConnect.setBackgroundResource(R.drawable.bg_warp_track_off);
                binding.statusTitle.setText(R.string.status_disconnected);
                binding.logTv.setText(R.string.status_disconnected_desc);
                binding.logTv.setOnClickListener(null);
                binding.logTv.setTextColor(ContextCompat.getColor(getContext(), R.color.ink_secondary));
                binding.statusShieldIcon.setImageResource(R.drawable.ic_shield_off);
                binding.connectingSpinner.setVisibility(View.GONE);
                binding.knobIcon.setVisibility(View.VISIBLE);
                if (hadConnectionAttempt && !userInitiatedDisconnect) {
                    hadConnectionAttempt = false;
                    showDisconnectErrorDialog();
                }
                userInitiatedDisconnect = false;
                binding.durationTv.setText("00:00:00");
                binding.byteInTv.setText("0.00 KB");
                binding.byteOutTv.setText("0.00 KB");
                animateToggleKnob(false);
                break;

            case "CONNECTED":
                vpnStart = true;
                binding.btnConnect.setBackgroundResource(R.drawable.bg_warp_track_on);
                binding.statusTitle.setText(R.string.status_connected);
                binding.logTv.setText(R.string.status_connected_desc);
                binding.logTv.setTextColor(ContextCompat.getColor(getContext(), R.color.status_connected));
                binding.statusShieldIcon.setImageResource(R.drawable.ic_shield_on);
                binding.connectingSpinner.setVisibility(View.GONE);
                binding.knobIcon.setVisibility(View.VISIBLE);
                animateToggleKnob(true);
                com.mashvpn.riotech.utils.IpInfoFetcher.fetch(new com.mashvpn.riotech.utils.IpInfoFetcher.Callback() {
                    @Override
                    public void onResult(com.mashvpn.riotech.utils.IpInfoFetcher.IpInfo info) {
                        if (binding != null && vpnStart && info != null) {
                            String shortInfo = !TextUtils.isEmpty(info.ip)
                                    ? info.ip + (TextUtils.isEmpty(info.isp) ? "" : " · " + info.isp) + " (Tap for details)"
                                    : getString(R.string.status_connected_desc);
                            binding.logTv.setText(shortInfo);
                            binding.logTv.setOnClickListener(v -> showIpDetailsDialog(info));
                        }
                    }

                    @Override
                    public void onError(String error) {
                        // Keep default connected description on network lookup failure
                    }
                });
                break;

            case "RECONNECTING":
                vpnStart = true;
                binding.btnConnect.setBackgroundResource(R.drawable.bg_warp_track_connecting);
                binding.statusTitle.setText(R.string.status_reconnecting);
                binding.logTv.setText(R.string.status_connecting_desc);
                binding.logTv.setTextColor(ContextCompat.getColor(getContext(), R.color.brand_orange_dark));
                binding.statusShieldIcon.setImageResource(R.drawable.ic_shield_off);
                binding.connectingSpinner.setVisibility(View.VISIBLE);
                binding.knobIcon.setVisibility(View.VISIBLE);
                animateToggleKnob(true);
                break;

            case "CONNECTING":
            case "WAIT":
            case "AUTH":
            case "NONETWORK":
            case "GET_CONFIG":
            case "ASSIGN_IP":
            case "RESOLVE":
                vpnStart = true;
                binding.btnConnect.setBackgroundResource(R.drawable.bg_warp_track_connecting);
                binding.statusTitle.setText(R.string.status_connecting);
                switch (connectionState) {
                    case "WAIT":
                        binding.logTv.setText("Waiting for server response...");
                        break;
                    case "AUTH":
                        binding.logTv.setText("Authenticating...");
                        break;
                    case "NONETWORK":
                        binding.logTv.setText("Waiting for network...");
                        break;
                    case "GET_CONFIG":
                        binding.logTv.setText("Fetching VPN configuration...");
                        break;
                    case "ASSIGN_IP":
                        binding.logTv.setText("Assigning tunnel IP...");
                        break;
                    case "RESOLVE":
                        binding.logTv.setText("Resolving server address...");
                        break;
                    default:
                        binding.logTv.setText(R.string.status_connecting_desc);
                        break;
                }
                binding.logTv.setTextColor(ContextCompat.getColor(getContext(), R.color.brand_orange_dark));
                binding.statusShieldIcon.setImageResource(R.drawable.ic_shield_off);
                binding.connectingSpinner.setVisibility(View.VISIBLE);
                binding.knobIcon.setVisibility(View.VISIBLE);
                animateToggleKnob(true);
                break;
        }
    }

    private void animateToggleKnob(boolean on) {
        if (binding == null) return;
        binding.btnConnect.post(() -> {
            if (binding == null) return;
            float travel = binding.btnConnect.getWidth()
                    - binding.btnConnect.getPaddingStart()
                    - binding.btnConnect.getPaddingEnd()
                    - binding.toggleKnob.getWidth();
            if (travel <= 0) {
                float density = getResources().getDisplayMetrics().density;
                travel = 108f * density;
            }
            float targetX = on ? travel : 0f;
            ObjectAnimator animator = ObjectAnimator.ofFloat(binding.toggleKnob, "translationX", targetX);
            animator.setDuration(240);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.start();
        });
    }

    private final BroadcastReceiver broadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                String state = intent.getStringExtra("state");
                if (state != null) {
                    setStatus(state);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

            try {
                String duration = intent.getStringExtra("duration");
                String byteIn = intent.getStringExtra("byteIn");
                String byteOut = intent.getStringExtra("byteOut");

                if (duration == null) duration = "00:00:00";
                if (byteIn == null) byteIn = "0.00 KB";
                if (byteOut == null) byteOut = "0.00 KB";
                updateConnectionStatus(duration, byteIn, byteOut);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    };

    public void updateConnectionStatus(String duration, String byteIn, String byteOut) {
        if (binding == null) return;
        binding.durationTv.setText(duration);
        String byteinKb = byteIn.split("-")[0].trim();
        String byteoutKb = byteOut.split("-")[0].trim();
        binding.byteInTv.setText(byteinKb);
        binding.byteOutTv.setText(byteoutKb);
    }

    private void showProxyConfigDialog() {
        if (getContext() == null) return;
        com.mashvpn.riotech.proxy.ProxyManager proxyManager =
                new com.mashvpn.riotech.proxy.ProxyManager(getContext());
        java.util.List<com.mashvpn.riotech.proxy.ProxyConfig> allProxies = proxyManager.getAll();
        if (allProxies.isEmpty()) {
            showAddEditProxyDialog(null);
            return;
        }

        String activeId = proxyManager.getActiveProxyId();
        String[] items = new String[allProxies.size()];
        int checked = -1;
        for (int i = 0; i < allProxies.size(); i++) {
            com.mashvpn.riotech.proxy.ProxyConfig p = allProxies.get(i);
            items[i] = (TextUtils.isEmpty(p.getName()) ? "Proxy" : p.getName()) + "\n" + p.getEndpointSummary();
            if (p.getId().equals(activeId)) {
                checked = i;
            }
        }

        new AlertDialog.Builder(getContext())
                .setTitle("Proxy Profiles")
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    com.mashvpn.riotech.proxy.ProxyConfig selected = allProxies.get(which);
                    proxyManager.setActiveProxyId(selected.getId());
                    useProxyMode = true;
                    refreshProxySummary();
                    if (binding != null) {
                        binding.serverSubtitle.setText("Mode: Proxy · " + selected.getEndpointSummary());
                    }
                    d.dismiss();
                    showToast("Selected: " + selected.getEndpointSummary());
                })
                .setPositiveButton("+ Add New", (d, w) -> showAddEditProxyDialog(null))
                .setNeutralButton("Turn Off", (d, w) -> {
                    proxyManager.setActiveProxyId("");
                    useProxyMode = false;
                    refreshProxySummary();
                    showToast("Switched to OpenVPN mode");
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showAddEditProxyDialog(com.mashvpn.riotech.proxy.ProxyConfig existing) {
        if (getContext() == null) return;
        com.mashvpn.riotech.proxy.ProxyManager proxyManager =
                new com.mashvpn.riotech.proxy.ProxyManager(getContext());

        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        android.widget.ScrollView scrollView = new android.widget.ScrollView(getContext());
        android.widget.LinearLayout container = new android.widget.LinearLayout(getContext());
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        scrollView.addView(container);

        android.widget.Spinner typeSpinner = new android.widget.Spinner(getContext());
        com.mashvpn.riotech.proxy.ProxyType[] types = com.mashvpn.riotech.proxy.ProxyType.values();
        String[] typeNames = new String[types.length];
        int selectedIdx = 0;
        for (int i = 0; i < types.length; i++) {
            typeNames[i] = types[i].getDisplayName();
            if (existing != null && existing.getType() == types[i]) {
                selectedIdx = i;
            }
        }
        typeSpinner.setAdapter(new android.widget.ArrayAdapter<>(
                getContext(), android.R.layout.simple_spinner_dropdown_item, typeNames));
        typeSpinner.setSelection(selectedIdx);
        container.addView(typeSpinner);

        android.widget.EditText nameEt = new android.widget.EditText(getContext());
        nameEt.setHint("Profile Name (e.g. My SOCKS5)");
        if (existing != null) nameEt.setText(existing.getName());
        container.addView(nameEt);

        android.widget.EditText hostEt = new android.widget.EditText(getContext());
        hostEt.setHint("Proxy Host / IP (e.g. 127.0.0.1)");
        if (existing != null) hostEt.setText(existing.getHost());
        container.addView(hostEt);

        android.widget.EditText portEt = new android.widget.EditText(getContext());
        portEt.setHint("Port (e.g. 8080 or 1080)");
        portEt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (existing != null) portEt.setText(String.valueOf(existing.getPort()));
        container.addView(portEt);

        android.widget.EditText userEt = new android.widget.EditText(getContext());
        userEt.setHint("Username (optional)");
        if (existing != null) userEt.setText(existing.getUsername());
        container.addView(userEt);

        android.widget.EditText passEt = new android.widget.EditText(getContext());
        passEt.setHint("Password (optional)");
        passEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (existing != null) passEt.setText(existing.getPassword());
        container.addView(passEt);

        android.widget.EditText sniEt = new android.widget.EditText(getContext());
        sniEt.setHint("SNI Host (optional, e.g. bug.host.com)");
        if (existing != null) sniEt.setText(existing.getSni());
        container.addView(sniEt);

        android.widget.EditText payloadEt = new android.widget.EditText(getContext());
        payloadEt.setHint("Custom Payload (optional, e.g. GET / HTTP/1.1[crlf]Host: [host][crlf][crlf])");
        payloadEt.setMinLines(2);
        if (existing != null) payloadEt.setText(existing.getCustomPayload());
        container.addView(payloadEt);

        new AlertDialog.Builder(getContext())
                .setTitle("Custom Proxy Settings")
                .setView(scrollView)
                .setPositiveButton("Save & Enable", (d, w) -> {
                    String host = hostEt.getText().toString().trim();
                    String portStr = portEt.getText().toString().trim();
                    int port = 0;
                    try {
                        port = Integer.parseInt(portStr);
                    } catch (NumberFormatException ignored) {
                    }
                    com.mashvpn.riotech.proxy.ProxyType type = types[typeSpinner.getSelectedItemPosition()];
                    String sni = sniEt.getText().toString().trim();
                    String payload = payloadEt.getText().toString();
                    String profileName = nameEt.getText().toString().trim();
                    if (TextUtils.isEmpty(profileName)) {
                        profileName = type.getDisplayName() + " Proxy";
                    }
                    String id = existing != null ? existing.getId() : java.util.UUID.randomUUID().toString();
                    com.mashvpn.riotech.proxy.ProxyConfig cfg = new com.mashvpn.riotech.proxy.ProxyConfig(
                            id,
                            profileName,
                            type,
                            host,
                            port,
                            userEt.getText().toString(),
                            passEt.getText().toString(),
                            sni,
                            !TextUtils.isEmpty(sni),
                            payload,
                            !TextUtils.isEmpty(payload),
                            System.currentTimeMillis()
                    );
                    if (!cfg.isValid()) {
                        showToast("Invalid proxy host or port");
                        return;
                    }
                    proxyManager.save(cfg);
                    proxyManager.setActiveProxyId(cfg.getId());
                    useProxyMode = true;
                    refreshProxySummary();
                    if (binding != null) {
                        binding.serverSubtitle.setText("Mode: Proxy · " + cfg.getEndpointSummary());
                    }
                    showToast("Proxy profile active: " + cfg.getEndpointSummary());
                })
                .setNeutralButton("Clear Proxy", (d, w) -> {
                    proxyManager.setActiveProxyId("");
                    refreshProxySummary();
                    showToast("Proxy cleared");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addDetailRow(android.widget.LinearLayout parent, String label, String value) {
        if (getContext() == null || TextUtils.isEmpty(value)) return;
        float d = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout row = new android.widget.LinearLayout(getContext());
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setPadding(0, (int) (10 * d), 0, (int) (10 * d));

        android.widget.TextView labelTv = new android.widget.TextView(getContext());
        labelTv.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        labelTv.setText(label);
        labelTv.setTextSize(13f);
        labelTv.setTextColor(ContextCompat.getColor(getContext(), R.color.ink_secondary));

        android.widget.TextView valueTv = new android.widget.TextView(getContext());
        valueTv.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        valueTv.setText(value);
        valueTv.setTextSize(13f);
        valueTv.setTypeface(null, android.graphics.Typeface.BOLD);
        valueTv.setGravity(android.view.Gravity.END);
        valueTv.setTextColor(ContextCompat.getColor(getContext(), R.color.ink_primary));

        row.addView(labelTv);
        row.addView(valueTv);
        parent.addView(row);

        android.view.View divider = new android.view.View(getContext());
        divider.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, (int) Math.max(1, d)));
        divider.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.border_hairline));
        parent.addView(divider);
    }

    private void showIpDetailsDialog(com.mashvpn.riotech.utils.IpInfoFetcher.IpInfo info) {
        if (getContext() == null || info == null) return;
        float d = getResources().getDisplayMetrics().density;
        int pad = (int) (20 * d);

        android.widget.LinearLayout root = new android.widget.LinearLayout(getContext());
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, (int) (8 * d));

        android.widget.TextView badge = new android.widget.TextView(getContext());
        badge.setText("● PROTECTED TUNNEL");
        badge.setTextSize(11f);
        badge.setTypeface(null, android.graphics.Typeface.BOLD);
        badge.setTextColor(ContextCompat.getColor(getContext(), R.color.status_connected));
        badge.setPadding(0, 0, 0, (int) (8 * d));
        root.addView(badge);

        String location = "";
        if (!TextUtils.isEmpty(info.city)) location += info.city + ", ";
        if (!TextUtils.isEmpty(info.region)) location += info.region + ", ";
        if (!TextUtils.isEmpty(info.country)) location += info.country;

        addDetailRow(root, "Public IP", info.ip);
        addDetailRow(root, "ISP", info.isp);
        if (!TextUtils.isEmpty(info.org) && !info.org.equals(info.isp)) {
            addDetailRow(root, "Organization", info.org);
        }
        addDetailRow(root, "ASN", info.asn);
        addDetailRow(root, "Location", location);
        addDetailRow(root, "Timezone", info.timezone);

        String details = info.formatSummary();
        new AlertDialog.Builder(getContext())
                .setTitle("Connection Details")
                .setView(root)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy", (dlg, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Connection Details", details));
                        showToast("Connection details copied");
                    }
                })
                .show();
    }

    private String extractDisconnectReason(String logText) {
        if (TextUtils.isEmpty(logText)) {
            return "Disconnected before establishing a tunnel.";
        }
        String lower = logText.toLowerCase(java.util.Locale.US);
        if (lower.contains("auth_failed") || lower.contains("auth-failure")) {
            return "Authentication failed from server (server rejected auth or is busy — try connecting again).";
        }
        if (lower.contains("options error")) {
            return "Configuration option error in .ovpn file.";
        }
        if (lower.contains("connection refused") || lower.contains("econnrefused")) {
            return "Connection refused by server.";
        }
        if (lower.contains("network is unreachable") || lower.contains("enetunreach")) {
            return "Network is unreachable.";
        }
        if (lower.contains("tls error") || lower.contains("tls handshake failed")) {
            return "TLS handshake failed.";
        }
        if (lower.contains("timed out") || lower.contains("etimedout")) {
            return "Connection timed out.";
        }
        return "VPN disconnected unexpectedly.";
    }

    private String[] extractRemoteHostPort(String ovpn) {
        if (TextUtils.isEmpty(ovpn)) return null;
        for (String rawLine : ovpn.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length >= 3 && "remote".equalsIgnoreCase(parts[0])) {
                return new String[]{parts[1], parts[2]};
            }
        }
        return null;
    }

    private String rewriteRemoteForLocalSniProxy(String ovpn, int localPort) {
        StringBuilder sb = new StringBuilder();
        boolean replacedRemote = false;
        boolean replacedProto = false;
        for (String rawLine : ovpn.split("\n")) {
            String line = rawLine.trim();
            if (!line.startsWith("#") && !line.startsWith(";")) {
                String lower = line.toLowerCase(java.util.Locale.US);
                if (lower.startsWith("remote ")) {
                    if (!replacedRemote) {
                        sb.append("remote 127.0.0.1 ").append(localPort).append("\n");
                        replacedRemote = true;
                    }
                    continue;
                }
                if (lower.startsWith("proto ")) {
                    if (!replacedProto) {
                        sb.append("proto tcp\n");
                        replacedProto = true;
                    }
                    continue;
                }
            }
            sb.append(rawLine).append("\n");
        }
        if (!replacedProto) {
            sb.append("proto tcp\n");
        }
        return sb.toString().trim();
    }

    private void showDisconnectErrorDialog() {
        if (getContext() == null) return;
        StringBuilder sb = new StringBuilder();
        synchronized (vpnLogBuffer) {
            if (vpnLogBuffer.isEmpty()) {
                sb.append("VPN disconnected before establishing a tunnel. No OpenVPN log lines were captured.");
            } else {
                for (String line : vpnLogBuffer) {
                    sb.append(line).append("\n");
                }
            }
        }
        String logText = sb.toString().trim();
        String reason = extractDisconnectReason(logText);
        String displayText = "Reason: " + reason + "\n\n--- OpenVPN Logs ---\n" + logText;

        android.widget.ScrollView scrollView = new android.widget.ScrollView(getContext());
        android.widget.TextView tv = new android.widget.TextView(getContext());
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setText(displayText);
        tv.setTextSize(12f);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        scrollView.addView(tv);

        new AlertDialog.Builder(getContext())
                .setTitle("VPN Disconnected")
                .setView(scrollView)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy Logs", (d, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("OpenVPN Logs", logText));
                        showToast("Logs copied to clipboard");
                    }
                })
                .show();
    }

    public void showToast(String message) {
        if (getContext() != null) {
            Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
        }
    }

    public void updateCurrentServerIcon(String serverIcon) {
        if (getActivity() == null || binding == null) return;
        if (TextUtils.isEmpty(serverIcon)) {
            binding.selectedServerIcon.setImageResource(R.drawable.ic_globe);
        } else {
            Glide.with(getActivity())
                    .load(serverIcon)
                    .placeholder(R.drawable.ic_globe)
                    .error(R.drawable.ic_globe)
                    .into(binding.selectedServerIcon);
        }
    }

    @Override
    public void newServer(Server server) {
        this.server = server;
        bindServerCard(server);
        if (vpnStart) {
            stopVpn();
        }
        prepareVpn();
    }
}
