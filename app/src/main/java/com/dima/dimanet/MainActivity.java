package com.dima.dimanet;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(16, 18, 24);
    private static final int PANEL = Color.rgb(25, 28, 36);
    private static final int ACCENT = Color.rgb(92, 126, 255);
    private static final int TEXT = Color.rgb(242, 244, 250);
    private static final int MUTED = Color.rgb(151, 158, 174);

    private LinearLayout root;
    private EditText serverInput;
    private EditText nicknameInput;
    private EditText passwordInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showLogin();
    }

    private void prepareRoot() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(24));
        root.setBackgroundColor(BACKGROUND);
        setContentView(root);
    }

    private void showLogin() {
        prepareRoot();

        TextView logo = new TextView(this);
        logo.setText("DIMA NET");
        logo.setTextColor(TEXT);
        logo.setTextSize(30);
        logo.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        logo.setGravity(Gravity.CENTER);
        root.addView(logo, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Мессенджер в локальной сети и через интернет");
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(14);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(8);
        subtitleParams.bottomMargin = dp(34);
        root.addView(subtitle, subtitleParams);

        TextView heading = new TextView(this);
        heading.setText("Вход в аккаунт");
        heading.setTextColor(TEXT);
        heading.setTextSize(22);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(heading, matchWrap());

        serverInput = addInput("Адрес сервера", "https://ваш-сервер/");
        nicknameInput = addInput("Никнейм", "Ваш никнейм");
        passwordInput = addInput("Пароль", "Пароль");
        passwordInput.setInputType(129);
        passwordInput.setImeOptions(EditorInfo.IME_ACTION_DONE);

        Button login = new Button(this);
        login.setText("Войти");
        login.setTextColor(Color.WHITE);
        login.setTextSize(16);
        login.setAllCaps(false);
        login.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams buttonParams = matchWrap();
        buttonParams.topMargin = dp(18);
        root.addView(login, buttonParams);

        TextView note = new TextView(this);
        note.setText("Первая версия приложения. Подключение к серверу и синхронизация будут добавлены следующим этапом.");
        note.setTextColor(MUTED);
        note.setTextSize(12);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams noteParams = matchWrap();
        noteParams.topMargin = dp(22);
        root.addView(note, noteParams);

        login.setOnClickListener(v -> showChatsPreview());
    }

    private EditText addInput(String label, String hint) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setHint(hint);
        input.setTextSize(15);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL));
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(12);
        root.addView(input, params);
        return input;
    }

    private void showChatsPreview() {
        prepareRoot();

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(header, matchWrap());

        TextView title = new TextView(this);
        title.setText("DIMA NET");
        title.setTextColor(TEXT);
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));

        TextView status = new TextView(this);
        status.setText("ОФЛАЙН");
        status.setTextColor(MUTED);
        status.setTextSize(11);
        header.addView(status, wrapWrap());

        TextView section = new TextView(this);
        section.setText("Сообщения");
        section.setTextColor(TEXT);
        section.setTextSize(21);
        section.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams sectionParams = matchWrap();
        sectionParams.topMargin = dp(26);
        sectionParams.bottomMargin = dp(14);
        root.addView(section, sectionParams);

        TextView empty = new TextView(this);
        empty.setText("Здесь появятся твои чаты и контакты.\n\nПриложение будет хранить их на телефоне и показывать сохранённую историю даже без интернета.");
        empty.setTextColor(MUTED);
        empty.setTextSize(14);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(20), dp(28), dp(20), dp(28));
        empty.setBackgroundColor(PANEL);
        root.addView(empty, matchWrap());

        Button back = new Button(this);
        back.setText("Назад ко входу");
        back.setAllCaps(false);
        LinearLayout.LayoutParams backParams = matchWrap();
        backParams.topMargin = dp(18);
        root.addView(back, backParams);
        back.setOnClickListener(v -> showLogin());
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
