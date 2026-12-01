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

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import androidx.preference.EditTextPreference;
import androidx.preference.PreferenceFragmentCompat;
import org.xbill.DNS.Address;

public class SettingsFragment extends PreferenceFragmentCompat {
    public static final int VPN_REQUEST_CODE = 0x0F;
    public static final int SELECT_FILE_CODE = 0x05;
    public static final String HOSTS_URI = "HOST_URI";
    // Older installs can still use their last downloaded file until they change source.
    public static final String IS_NET = "IS_NET";
    public static final String NET_HOST_FILE = "net_hosts";
    public static final String IPV4_DNS = "IPV4_DNS";
    public static final String IS_CUS_DNS = "IS_CUS_DNS";

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.preferences, rootKey);
        findPreference("SUPPORT_PROJECT").setOnPreferenceClickListener(p -> {
            startActivity(new Intent(requireContext(), DonationActivity.class));
            return true;
        });
        EditTextPreference dns = (EditTextPreference) findPreference(IPV4_DNS);
        dns.setSummary(dns.getText());
        dns.setOnPreferenceChangeListener((preference, value) -> {
            String address = (String) value;
            try {
                Address.getByAddress(address);
                preference.setSummary(address);
                return true;
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.dns4_error, Toast.LENGTH_LONG).show();
                return false;
            }
        });
    }
}
