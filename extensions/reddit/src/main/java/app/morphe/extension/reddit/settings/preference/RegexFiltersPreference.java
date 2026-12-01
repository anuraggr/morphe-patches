/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.reddit.settings.preference;

import static app.morphe.extension.shared.StringRef.str;

import android.app.Dialog;
import android.content.Context;
import android.preference.Preference;
import android.text.InputType;
import android.util.Pair;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.regex.PatternSyntaxException;

import app.morphe.extension.reddit.utils.RegexFilters;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.settings.StringSetting;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.shared.ui.CustomDialog;
import app.morphe.extension.shared.ui.Dim;

/**
 * Lists regular-expression filter rules stored in a {@link StringSetting}.
 * Each filter is added, edited or removed in its own dialog.
 */
@SuppressWarnings("deprecation")
public final class RegexFiltersPreference extends Preference {
    /**
     * Index of a new filter.
     */
    private static final int NEW_RULE = -1;

    private final StringSetting setting;

    public RegexFiltersPreference(Context context, StringSetting setting) {
        super(context);
        this.setting = setting;

        setPersistent(false);
        setTitle(str(setting.key + "_title"));
        setSummary(str(setting.key + "_summary"));
        setOnPreferenceClickListener(preference -> {
            showRulesDialog();
            return true;
        });
    }

    private void showRulesDialog() {
        Context context = getContext();
        List<String> rules = RegexFilters.getRules(setting.get());

        Pair<Dialog, LinearLayout> dialogPair = CustomDialog.create(
                context,
                str(setting.key + "_title"),
                rules.isEmpty() ? str(setting.key + "_empty") : null,
                null,
                str("morphe_settings_add"),
                () -> showRuleDialog(rules, NEW_RULE, ""),
                null,
                str("morphe_settings_close"),
                () -> {},
                true
        );
        Dialog dialog = dialogPair.first;

        if (!rules.isEmpty()) {
            ListView listView = createListView(context, rules, dialog);

            LinearLayout mainLayout = dialogPair.second;
            mainLayout.addView(listView, mainLayout.getChildCount() - 1,
                    new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));
        }

        dialog.show();
    }

    @NonNull
    private ListView createListView(Context context, List<String> rules, Dialog dialog) {
        ListView listView = new ListView(context);
        listView.setAdapter(new ArrayAdapter<>(context, 0, rules) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                TextView row = convertView instanceof TextView textView ? textView : new TextView(context);
                row.setText(rules.get(position));
                row.setTextSize(16);
                row.setTextColor(ThemeUtils.getAppForegroundColor());
                row.setPadding(Dim.dp8, Dim.dp12, Dim.dp8, Dim.dp12);
                return row;
            }
        });
        listView.setDivider(null);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            dialog.dismiss();
            showRuleDialog(rules, position, rules.get(position));
        });
        return listView;
    }

    /**
     * @param index Index of the edited filter, or {@link #NEW_RULE}.
     * @param text  Text to show in the editor.
     */
    private void showRuleDialog(List<String> rules, int index, String text) {
        Context context = getContext();
        EditText editText = CustomDialog.createEditText(context);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editText.setSingleLine(true);
        editText.setHint(str(setting.key + "_hint"));
        editText.setText(text);
        editText.setSelection(text.length());

        CustomDialog.create(
                context,
                str(setting.key + "_title"),
                null,
                editText,
                str("morphe_settings_save"),
                () -> {
                    String rule = editText.getText().toString().trim();
                    if (rule.isEmpty()) {
                        showRulesDialog();
                        return;
                    }

                    try {
                        RegexFilters.compile(rule);
                    } catch (PatternSyntaxException ex) {
                        Utils.showToastLong(str(setting.key + "_invalid", ex.getDescription()));
                        showRuleDialog(rules, index, rule);
                        return;
                    }

                    if (index == NEW_RULE) {
                        rules.add(rule);
                    } else {
                        rules.set(index, rule);
                    }
                    saveRules(rules);
                },
                this::showRulesDialog,
                index == NEW_RULE ? null : str("morphe_settings_remove"),
                () -> {
                    rules.remove(index);
                    saveRules(rules);
                },
                true
        ).first.show();
    }

    private void saveRules(List<String> rules) {
        setting.save(String.join("\n", rules));
        Utils.showToastShort(str("morphe_filters_saved"));
        showRulesDialog();
    }
}
