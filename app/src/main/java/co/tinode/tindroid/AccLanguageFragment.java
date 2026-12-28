package co.tinode.tindroid;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;

public class AccLanguageFragment extends Fragment {
    private static final String[][] LANGUAGES = {
            {"", "Follow system"},
            {"en", "English"},
            {"de", "Deutsch"},
            {"es", "Español"},
            {"fr", "Français"},
            {"hi", "हिन्दी"},
            {"id", "Bahasa Indonesia"},
            {"it", "Italiano"},
            {"ko", "한국어"},
            {"pt", "Português"},
            {"ro", "Română"},
            {"ru", "Русский"},
            {"uk", "Українська"},
            {"zh", "简体中文"},
            {"zh-TW", "繁體中文"}
    };

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        AppCompatActivity activity = (AppCompatActivity) requireActivity();
        View view = inflater.inflate(R.layout.fragment_acc_language, container, false);

        ActionBar bar = activity.getSupportActionBar();
        if (bar != null) bar.setDisplayHomeAsUpEnabled(true);
        Toolbar toolbar = activity.findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.language);
        toolbar.setNavigationOnClickListener(v ->
                activity.getSupportFragmentManager().popBackStack());

        RadioGroup options = view.findViewById(R.id.languageOptions);
        String activeTag = AppCompatDelegate.getApplicationLocales().toLanguageTags();
        if (activeTag == null || activeTag.isEmpty()) activeTag = "";

        for (String[] language : LANGUAGES) {
            String tag = language[0];
            RadioButton button = new RadioButton(activity);
            button.setText(language[1]);
            button.setTextSize(16);
            button.setTextColor(0xFF202A3C);
            button.setTag(tag);
            button.setMinHeight((int) (52 * getResources().getDisplayMetrics().density + 0.5f));
            button.setPadding(8, 6, 8, 6);
            button.setChecked(tag.equalsIgnoreCase(activeTag));
            options.addView(button, new RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            button.setOnClickListener(v -> AppCompatDelegate.setApplicationLocales(
                    LocaleListCompat.forLanguageTags(tag)));
        }
        return view;
    }
}