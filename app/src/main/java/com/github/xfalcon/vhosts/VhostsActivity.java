/*
 **Copyright (C) 2017  xfalcon
 **
 **This program is free software: you can redistribute it and/or modify
 **it under the terms of the GNU General Public License as published by
 **the Free Software Foundation, either version 3 of the License, or
 **(at your option) any later version.
 **
 **This program is distributed in the hope that it will be useful,
 **but WITHOUT ANY WARRANTY; without even the implied warranty of
 **MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 **GNU General Public License for more details.
 **
 **You should have received a copy of the GNU General Public License
 **along with this program.  If not, see <http://www.gnu.org/licenses/>.
 **
 */

package com.github.xfalcon.vhosts;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import androidx.appcompat.app.AlertDialog;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.preference.PreferenceManager;
import com.github.xfalcon.vhosts.util.LogUtils;
import com.github.xfalcon.vhosts.vservice.VhostsService;
import com.google.firebase.analytics.FirebaseAnalytics;

public class VhostsActivity extends HostsGroupsActivity {
    private final BroadcastReceiver vpnStateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refreshVpn(); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LogUtils.context = getApplicationContext();
        FirebaseAnalytics.getInstance(this);
        Uri command = getIntent().getData();
        if (command != null && ("on".equals(command.toString()) || "off".equals(command.toString()))) {
            if ("off".equals(command.toString())) VhostsService.stopVService(this);
            else if (!VhostsService.isRunning()) VhostsService.startVService(this, 1);
            finish();
        }
        vpnButton.setOnClickListener(v -> {
            if (VhostsService.isRunning()) VhostsService.stopVService(this);
            else if (hasSource()) {
                Intent permission = VhostsService.prepare(this);
                if (permission == null) VhostsService.startVService(this, 1);
                else startActivityForResult(permission, SettingsFragment.VPN_REQUEST_CODE);
            } else chooseSource();
        });
        source.setOnClickListener(v -> chooseSource());
        LocalBroadcastManager.getInstance(this).registerReceiver(vpnStateReceiver,
                new IntentFilter(VhostsService.BROADCAST_VPN_STATE));
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, R.id.activity_settings, Menu.NONE, R.string.action_settings)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.activity_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void chooseSource() {
        new AlertDialog.Builder(this).setTitle(R.string.source).setItems(new String[]{
                getString(R.string.groups_title), getString(R.string.select_hosts)
        }, (d, which) -> {
            if (which == 0) addGroup();
            else {
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(pick, SettingsFragment.SELECT_FILE_CODE); }
                catch (android.content.ActivityNotFoundException e) { showError(e); }
            }
        }).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK) return;
        if (request == SettingsFragment.VPN_REQUEST_CODE) VhostsService.startVService(this, 1);
        if (request == SettingsFragment.SELECT_FILE_CODE && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                PreferenceManager.getDefaultSharedPreferences(this).edit()
                        .putString(SettingsFragment.HOSTS_URI, uri.toString()).putBoolean(SettingsFragment.IS_NET, false).apply();
                loadGroups();
            } catch (SecurityException e) { showError(e); }
        }
    }

    @Override protected void onRestart() {
        super.onRestart();
        loadGroups();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshVpn();
    }

    @Override protected void onDestroy() {
        LocalBroadcastManager.getInstance(this).unregisterReceiver(vpnStateReceiver);
        super.onDestroy();
    }
}
