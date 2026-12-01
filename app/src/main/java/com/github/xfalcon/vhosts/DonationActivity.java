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

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.github.xfalcon.vhosts.util.SystemBarInsets;

public class DonationActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_donation);
        SystemBarInsets.apply(this);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        RadioGroup methods = findViewById(R.id.donation_methods);
        ImageView code = findViewById(R.id.donation_qr);
        View openAlipay = findViewById(R.id.open_alipay);
        methods.setOnCheckedChangeListener((group, id) -> {
            boolean alipay = id == R.id.bt_alipay;
            code.setImageResource(alipay ? R.drawable.donation_alipay : R.drawable.donation_wechat);
            code.setContentDescription(getString(alipay ? R.string.alipay : R.string.wechat));
            openAlipay.setVisibility(alipay ? View.VISIBLE : View.GONE);
        });
        methods.check(R.id.bt_weixin);
        openAlipay.setOnClickListener(v -> {
            Uri uri = new Uri.Builder().scheme("alipays").authority("platformapi").path("/startapp")
                    .appendQueryParameter("appId", "10000007")
                    .appendQueryParameter("qrcode", getString(R.string.donation_alipay_url)).build();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri).setPackage("com.eg.android.AlipayGphone"));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, R.string.alipay_unavailable, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
