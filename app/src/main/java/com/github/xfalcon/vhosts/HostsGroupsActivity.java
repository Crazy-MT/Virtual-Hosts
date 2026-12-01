package com.github.xfalcon.vhosts;

import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;
import com.github.xfalcon.vhosts.groups.HostsGroupStore;
import com.github.xfalcon.vhosts.groups.HostsGroups;
import com.github.xfalcon.vhosts.groups.HostsGroups.Group;
import com.github.xfalcon.vhosts.util.SystemBarInsets;
import com.github.xfalcon.vhosts.vservice.DnsChange;
import com.github.xfalcon.vhosts.vservice.VhostsService;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Group management shared with the launcher's VPN controls. */
public abstract class HostsGroupsActivity extends AppCompatActivity {
    private static final int IMPORT = 71;
    private HostsGroupStore store;
    private List<Group> groups = new ArrayList<>();
    private final List<Group> visible = new ArrayList<>();
    private final GroupAdapter adapter = new GroupAdapter();
    private HostsGroups.Snapshot snapshot;
    private EditText search;
    private RadioButton all, active;
    private Button add, preview;
    protected Button source, vpnButton;
    private TextView vpnStatus;
    private TextView notice, previewStatus;
    private boolean grouped, locked, importing;
    private int sourceNotice;
    private AlertDialog editor;
    private EditText name, content;
    private String editingId;
    private String draftFile;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new HostsGroupStore(this);
        ListView list = new ListView(this);
        list.setItemsCanFocus(true);
        int pad = dp(16);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(pad, 0, pad, dp(8));
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        list.setClipToPadding(false);
        View header = getLayoutInflater().inflate(R.layout.activity_vhosts, list, false);
        list.addHeaderView(header, null, false);
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        notice = new TextView(this);
        notice.setPadding(0, dp(8), 0, dp(8));
        footer.addView(notice);
        preview = footerButton(page, R.string.preview);
        preview.setBackgroundResource(R.drawable.field_panel);
        preview.setTextColor(ContextCompat.getColor(this, R.color.primary));
        preview.setOnClickListener(v -> previewRules());
        source = footerButton(footer, R.string.source);
        list.addFooterView(footer, null, false);
        list.setAdapter(adapter);
        setContentView(page);
        vpnStatus = header.findViewById(R.id.vpn_status);
        vpnButton = header.findViewById(R.id.button_start_vpn);
        SystemBarInsets.apply(this);
        add = header.findViewById(R.id.add_group);
        add.setOnClickListener(v -> addGroup());
        all = header.findViewById(R.id.filter_all);
        active = header.findViewById(R.id.filter_active);
        search = header.findViewById(R.id.search_groups);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { render(); }
            public void afterTextChanged(Editable s) { }
        });
        ((RadioGroup)header.findViewById(R.id.groups_filter)).setOnCheckedChangeListener((g, id) -> render());
        if (saved != null) {
            search.setText(saved.getString("search", ""));
            if (saved.getBoolean("active_only")) active.setChecked(true);
        }
        loadGroups();
        if (saved != null && saved.containsKey("editor_file") && !locked) {
            draftFile = saved.getString("editor_file");
            try {
                JSONObject draft = new JSONObject(new String(draftStorage().readFully(), StandardCharsets.UTF_8));
                String id = draft.optString("id");
                if (id.isEmpty() || findGroup(id) != null)
                    edit(findGroup(id), draft.getString("name"), draft.getString("content"));
            } catch (Exception e) { showError(e); }
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private Button footerButton(LinearLayout footer, int label) {
        Button button = new Button(this, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        footer.addView(button);
        return button;
    }

    protected final void loadGroups() {
        if (importing) return;
        sourceNotice = 0;
        locked = false;
        groups = new ArrayList<>();
        snapshot = null;
        grouped = true;
        try {
            List<Group> saved = store.load();
            grouped = saved != null;
            if (grouped) groups = saved;
            else {
                // Preview the legacy source. Only an explicit group change converts it to a copy.
                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
                String uri = prefs.getString(SettingsFragment.HOSTS_URI, "");
                boolean remote = prefs.getBoolean(SettingsFragment.IS_NET, false);
                if (remote || !uri.isEmpty()) {
                    try (InputStream in = remote ? openFileInput(SettingsFragment.NET_HOST_FILE)
                            : getContentResolver().openInputStream(Uri.parse(uri))) {
                        groups.add(new Group("legacy", getString(R.string.legacy), HostsGroupStore.readText(in), true));
                        sourceNotice = R.string.legacy_notice;
                    }
                }
            }
            snapshot = HostsGroups.merge(groups);
        } catch (Exception e) {
            if (grouped) {
                locked = true;
                sourceNotice = R.string.store_error;
            } else {
                groups.clear();
                sourceNotice = R.string.legacy_error;
            }
        }
        render();
    }

    protected final boolean hasSource() { return !locked && (grouped || !groups.isEmpty()); }

    protected final void refreshVpn() {
        boolean running = VhostsService.isRunning();
        vpnStatus.setText(running ? R.string.vpn_on : R.string.vpn_off);
        vpnButton.setText(running ? R.string.vpn_stop : R.string.vpn_start);
        vpnButton.setEnabled(running || !locked);
        source.setEnabled(!running && !importing && !locked);
        if (previewStatus != null) previewStatus.setText(running ? R.string.preview_on : R.string.preview_off);
    }

    private void render() {
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int enabled = 0;
        visible.clear();
        for (Group g : groups) {
            if (g.enabled) enabled++;
            if ((!active.isChecked() || g.enabled) && (query.isEmpty()
                    || g.name.toLowerCase(Locale.ROOT).contains(query)
                    || g.content.toLowerCase(Locale.ROOT).contains(query))) visible.add(g);
        }
        all.setText(getString(R.string.all_groups, groups.size()));
        active.setText(getString(R.string.active_groups, enabled));
        adapter.notifyDataSetChanged();
        add.setEnabled(!locked && !importing);
        int message = importing ? R.string.importing : sourceNotice;
        if (message == 0 && visible.isEmpty()) message = groups.isEmpty() ? R.string.empty_groups : R.string.no_matches;
        notice.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) notice.setText(message);
        preview.setText(getString(R.string.preview) + "  ·  " + getString(R.string.rule_count, snapshot == null ? 0 : snapshot.size()));
        preview.setEnabled(!locked);
        source.setVisibility(grouped || locked ? View.GONE : View.VISIBLE);
        refreshVpn();
    }

    private class GroupAdapter extends BaseAdapter {
        public int getCount() { return visible.size(); }
        public Group getItem(int i) { return visible.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int index, View view, ViewGroup parent) {
            if (view == null) view = getLayoutInflater().inflate(R.layout.hosts_group_row, parent, false);
            Group group = getItem(index);
            ((TextView)view.findViewById(R.id.group_name)).setText(group.name);
            ((TextView)view.findViewById(R.id.group_state)).setText(group.enabled ? R.string.enabled : R.string.disabled);
            View detail = view.findViewById(R.id.group_detail);
            detail.setEnabled(!importing && !locked);
            detail.setOnClickListener(v -> edit(group, group.name, group.content));
            SwitchCompat toggle = view.findViewById(R.id.group_switch);
            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(group.enabled);
            toggle.setEnabled(!importing && !locked);
            toggle.setContentDescription(getString(R.string.toggle_group, group.name));
            toggle.setOnCheckedChangeListener((button, checked) -> {
                List<Group> next = new ArrayList<>(groups);
                int position = groups.indexOf(findGroup(group.id));
                if (position < 0) { render(); return; }
                next.set(position, group.withEnabled(checked));
                if (!apply(next)) {
                    toggle.setOnCheckedChangeListener(null);
                    toggle.setChecked(group.enabled);
                }
            });
            return view;
        }
    }

    private void previewRules() {
        List<HostsGroups.Rule> rules = HostsGroups.preview(groups);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(8), dp(20), dp(8));
        previewStatus = new TextView(this);
        panel.addView(previewStatus);
        refreshVpn();
        if (rules.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.empty_preview);
            panel.addView(empty);
        } else {
            ListView rows = new ListView(this);
            rows.setAdapter(new ArrayAdapter<HostsGroups.Rule>(this, android.R.layout.simple_list_item_2,
                    android.R.id.text1, rules) {
                @Override public View getView(int i, View view, ViewGroup parent) {
                    if (view == null) view = getLayoutInflater().inflate(android.R.layout.simple_list_item_2, parent, false);
                    HostsGroups.Rule rule = getItem(i);
                    ((TextView)view.findViewById(android.R.id.text1)).setText(rule.domain);
                    TextView value = view.findViewById(android.R.id.text2);
                    value.setText(rule.ip + "  ·  " + TextUtils.join("、", rule.sources()));
                    value.setSingleLine(false);
                    return view;
                }
            });
            panel.addView(rows);
        }
        new AlertDialog.Builder(this).setTitle(getString(R.string.preview_title, rules.size()))
                .setView(panel).setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener(d -> previewStatus = null).show();
    }

    protected final void addGroup() {
        if (locked || importing) return;
        new AlertDialog.Builder(this).setTitle(R.string.groups_title)
                .setItems(new String[]{getString(R.string.import_hosts), getString(R.string.new_group)}, (d, item) -> {
                    if (item == 1) { edit(null, "", ""); return; }
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    try { startActivityForResult(intent, IMPORT); }
                    catch (Exception e) { showError(e); }
                }).show();
    }

    private Group findGroup(String id) {
        for (Group g : groups) if (g.id.equals(id)) return g;
        return null;
    }

    private void edit(Group original, String initialName, String initialText) {
        editingId = original == null ? "" : original.id;
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(12), dp(20), dp(8));
        name = new EditText(this);
        name.setSingleLine(true);
        name.setHint(R.string.group_name);
        name.setContentDescription(getString(R.string.group_name));
        name.setText(initialName);
        fields.addView(name);
        TextView label = new TextView(this);
        label.setText(R.string.group_rules);
        label.setPadding(0, dp(12), 0, dp(6));
        fields.addView(label);
        content = new EditText(this);
        content.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        content.setTypeface(Typeface.MONOSPACE);
        content.setTextSize(14);
        content.setGravity(Gravity.TOP | Gravity.START);
        content.setMinLines(5);
        content.setMaxLines(12);
        content.setPadding(dp(12), dp(12), dp(12), dp(12));
        content.setBackgroundResource(R.drawable.status_panel);
        content.setTextColor(ContextCompat.getColor(this, R.color.surface));
        content.setHintTextColor(0xffccdbd0);
        content.setHint("192.0.2.10 api.example.test");
        content.setContentDescription(getString(R.string.group_rules));
        content.setText(initialText);
        fields.addView(content);
        TextView hint = new TextView(this);
        hint.setText(R.string.edit_hint);
        fields.addView(hint);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(fields);
        editor = new AlertDialog(this) {
            @Override public void cancel() { closeEditor(original); }
        };
        editor.setTitle(original == null ? R.string.new_group : R.string.edit_group);
        editor.setView(scroll);
        editor.setButton(AlertDialog.BUTTON_POSITIVE, getString(R.string.save_group),
                (android.content.DialogInterface.OnClickListener) null);
        editor.setButton(AlertDialog.BUTTON_NEGATIVE, getString(android.R.string.cancel),
                (android.content.DialogInterface.OnClickListener) null);
        if (original != null) editor.setButton(AlertDialog.BUTTON_NEUTRAL, getString(R.string.delete_group),
                (android.content.DialogInterface.OnClickListener) null);
        editor.setCanceledOnTouchOutside(false);
        editor.setOnDismissListener(d -> {
            editor = null;
            name = null;
            content = null;
            if (draftFile != null && !isChangingConfigurations()) draftStorage().delete();
        });
        TextWatcher dirtyState = new TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            public void afterTextChanged(Editable text) { }
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                boolean dirty = !name.getText().toString().equals(original == null ? "" : original.name)
                        || !content.getText().toString().equals(original == null ? "" : original.content);
                label.setText(dirty ? R.string.unsaved : R.string.group_rules);
            }
        };
        name.addTextChangedListener(dirtyState);
        content.addTextChangedListener(dirtyState);
        dirtyState.onTextChanged("", 0, 0, 0);
        editor.show();
        editor.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> closeEditor(original));
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty() || title.length() > 80) { name.setError(getString(R.string.invalid_name)); return; }
            Group edited = new Group(original == null ? UUID.randomUUID().toString() : original.id,
                    title, content.getText().toString(), original != null && original.enabled);
            try {
                HostsGroups.requireValidContent(edited);
                List<Group> next = new ArrayList<>(groups);
                if (original == null) next.add(edited);
                else next.set(groups.indexOf(findGroup(original.id)), edited);
                if (apply(next)) {
                    editor.dismiss();
                    if (original == null) revealGroups();
                    Toast.makeText(this, R.string.group_saved, Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) { showError(e); }
        });
        if (original != null) editor.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                new AlertDialog.Builder(this).setTitle(R.string.delete_group)
                        .setMessage(getString(R.string.delete_confirm, original.name))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.delete_group, (d, w) -> {
                            List<Group> next = new ArrayList<>(groups);
                            next.remove(findGroup(original.id));
                            if (apply(next)) editor.dismiss();
                        }).show());
    }

    private void closeEditor(Group original) {
        if (name.getText().toString().equals(original == null ? "" : original.name)
                && content.getText().toString().equals(original == null ? "" : original.content)) editor.dismiss();
        else new AlertDialog.Builder(this).setMessage(R.string.discard_confirm)
                .setNegativeButton(R.string.keep_editing, null)
                .setPositiveButton(R.string.discard, (d, w) -> editor.dismiss()).show();
    }

    private AtomicFile draftStorage() {
        return new AtomicFile(new File(getCacheDir(), draftFile));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("search", search.getText().toString());
        state.putBoolean("active_only", active.isChecked());
        if (editor != null && editor.isShowing()) {
            // Hosts text may exceed Binder's transaction limit.
            if (draftFile == null) draftFile = "hosts-draft-" + UUID.randomUUID() + ".json";
            AtomicFile file = draftStorage();
            FileOutputStream stream = null;
            try {
                JSONObject json = new JSONObject().put("id", editingId).put("name", name.getText().toString())
                        .put("content", content.getText().toString());
                stream = file.startWrite();
                stream.write(json.toString().getBytes(StandardCharsets.UTF_8));
                file.finishWrite(stream);
                state.putString("editor_file", draftFile);
            } catch (Exception e) {
                if (stream != null) file.failWrite(stream);
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
        super.onSaveInstanceState(state);
    }

    private void revealGroups() {
        all.setChecked(true);
        search.setText("");
    }

    private boolean apply(List<Group> next) {
        if (locked) return false;
        try {
            HostsGroups.Snapshot updated = store.save(next);
            boolean changed = snapshot == null || !snapshot.sameMappings(updated);
            groups = next;
            grouped = true;
            sourceNotice = 0;
            snapshot = updated;
            DnsChange.installHosts(updated);
            if (changed) VhostsService.restartIfRunning(this);
            render();
            return true;
        } catch (Exception e) {
            render();
            showError(e);
            return false;
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMPORT || resultCode != RESULT_OK || data == null || locked || importing) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        importing = true;
        render();
        List<Group> next = new ArrayList<>(groups);
        new Thread(() -> {
            try {
                long importedBytes = 0;
                for (Uri uri : uris) {
                    String name = "hosts";
                    try (Cursor cursor = getContentResolver().query(uri,
                            new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                        if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
                    }
                    if (name == null || name.trim().isEmpty()) name = "hosts";
                    String content;
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        content = HostsGroupStore.readText(in);
                    }
                    importedBytes += content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                    if (importedBytes > 2 * 1024 * 1024)
                        throw new IllegalArgumentException("本次导入合计不能超过 2 MB");
                    HostsGroups.Group group = new HostsGroups.Group(UUID.randomUUID().toString(), name, content, true);
                    HostsGroups.requireValidContent(group);
                    // New imports start off so mutually exclusive environments can be imported together.
                    next.add(group.withEnabled(false));
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    importing = false;
                    if (apply(next)) {
                        revealGroups();
                        Toast.makeText(this, R.string.import_done, Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    importing = false;
                    render();
                    showError(e);
                });
            }
        }, "hosts-import").start();
    }

    protected final void showError(Exception e) {
        new AlertDialog.Builder(this).setTitle(R.string.not_applied)
                .setMessage(e.getMessage() == null ? e.toString() : e.getMessage())
                .setPositiveButton(android.R.string.ok, null).show();
    }
}
