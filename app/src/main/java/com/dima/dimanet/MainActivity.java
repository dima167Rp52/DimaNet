package com.dima.dimanet;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG=0xFF101218, PANEL=0xFF191C24, ACCENT=0xFF5C7EFF, WHITE=0xFFF2F4FA, MUTED=0xFF979EAE;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ApiClient api;
    private LocalStore store;
    private String token="", nick="", displayName="";
    private int activePeer=-1;
    private JSONArray contacts=new JSONArray();
    private LinearLayout root, list, chatMessages;
    private EditText serverField,nickField,passField,nameField,addField,messageField;
    private TextView status, headerTitle;
    private boolean showingRegister=false, chatOpen=false, polling=false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store=new LocalStore(this);
        android.content.SharedPreferences p=getSharedPreferences("dnet",MODE_PRIVATE);
        String savedBase=p.getString("server","");
        token=p.getString("token","");
        nick=p.getString("nick","");
        api=new ApiClient(savedBase);
        if(!token.isEmpty()&&!savedBase.isEmpty()) restoreSession(); else showAuth();
    }

    private void baseRoot() {
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(18),dp(18),dp(18),dp(12)); root.setBackgroundColor(BG);
        setContentView(root);
    }
    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;
    }
    private EditText field(String hint, boolean secret) {
        EditText e=new EditText(this); e.setSingleLine(true); e.setTextColor(WHITE); e.setHintTextColor(MUTED); e.setHint(hint); e.setTextSize(15);
        e.setPadding(dp(13),dp(10),dp(13),dp(10)); e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        if(secret)e.setInputType(129); LinearLayout.LayoutParams lp=match(); lp.topMargin=dp(10); root.addView(e,lp); return e;
    }
    private Button button(String label) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT)); return b;
    }
    private LinearLayout.LayoutParams match(){return new LinearLayout.LayoutParams(-1,-2);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    private void showAuth() {
        polling=false; showingRegister=false; baseRoot();
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView logo=text("DIMA NET",30,WHITE,true); logo.setGravity(Gravity.CENTER); root.addView(logo,match());
        TextView sub=text("Мессенджер в локальной сети и через интернет",13,MUTED,false); sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp=match(); sp.topMargin=dp(6); sp.bottomMargin=dp(28); root.addView(sub,sp);
        TextView title=text("Вход в аккаунт",22,WHITE,true); root.addView(title,match());
        serverField=field("Адрес сервера (https://...)",false);
        serverField.setText(getSharedPreferences("dnet",MODE_PRIVATE).getString("server",""));
        nickField=field("Никнейм",false); if(!nick.isEmpty())nickField.setText(nick);
        passField=field("Пароль",true);
        nameField=field("Имя для регистрации",false); nameField.setVisibility(View.GONE);
        TextView error=text("",13,0xFFFF8585,false); LinearLayout.LayoutParams ep=match();ep.topMargin=dp(10);root.addView(error,ep);
        Button submit=button("Войти"); LinearLayout.LayoutParams bp=match();bp.topMargin=dp(16);root.addView(submit,bp);
        TextView toggle=text("Нет аккаунта? Зарегистрироваться",14,ACCENT,true); toggle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp=match();tp.topMargin=dp(18);root.addView(toggle,tp);
        toggle.setOnClickListener(v->{showingRegister=!showingRegister;nameField.setVisibility(showingRegister?View.VISIBLE:View.GONE);title.setText(showingRegister?"Регистрация":"Вход в аккаунт");submit.setText(showingRegister?"Создать аккаунт":"Войти");toggle.setText(showingRegister?"Уже есть аккаунт? Войти":"Нет аккаунта? Зарегистрироваться");error.setText("");});
        submit.setOnClickListener(v->{
            String base=serverField.getText().toString().trim();
            String n=nickField.getText().toString().trim();
            String pass=passField.getText().toString();
            String name=nameField.getText().toString().trim();
            if(base.isEmpty()||n.isEmpty()||pass.isEmpty()||(showingRegister&&name.isEmpty())){error.setText("Заполни все необходимые поля.");return;}
            api=new ApiClient(base);
            submit.setEnabled(false); error.setText("Подключение...");
            io.execute(()->{
                try {
                    if(showingRegister){
                        JSONObject body=new JSONObject();body.put("nick",n);body.put("pass",pass);body.put("name",name);
                        api.post("/api/register",body,null);
                        runOnUiThread(()->{error.setText("Аккаунт создан. Теперь войди.");showingRegister=false;nameField.setVisibility(View.GONE);title.setText("Вход в аккаунт");submit.setText("Войти");toggle.setText("Нет аккаунта? Зарегистрироваться");submit.setEnabled(true);});
                    } else {
                        JSONObject body=new JSONObject();body.put("nick",n);body.put("pass",pass);
                        JSONObject result=api.post("/api/login",body,null);
                        String newToken=result.getString("token");
                        JSONObject me=api.get("/api/me",newToken);
                        token=newToken;nick=n;displayName=me.getJSONObject("user").optString("name",n);
                        getSharedPreferences("dnet",MODE_PRIVATE).edit().putString("server",base).putString("token",token).putString("nick",nick).apply();
                        runOnUiThread(()->{hideKeyboard();showHome();});
                    }
                }catch(Exception ex){runOnUiThread(()->{error.setText(message(ex));submit.setEnabled(true);});}
            });
        });
    }

    private void restoreSession(){
        io.execute(()->{try{JSONObject me=api.get("/api/me",token);displayName=me.getJSONObject("user").optString("name",nick);runOnUiThread(this::showHome);}
            catch(Exception e){token="";getSharedPreferences("dnet",MODE_PRIVATE).edit().remove("token").apply();runOnUiThread(this::showAuth);}});
    }

    private void showHome(){
        polling=true;chatOpen=false;activePeer=-1;baseRoot();
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,match());
        TextView brand=text("DIMA NET",22,WHITE,true);top.addView(brand,new LinearLayout.LayoutParams(0,dp(44),1));
        status=text("● ПОДКЛЮЧЕНО",11,0xFF70D69A,true);top.addView(status);
        TextView welcome=text(displayName+"  ·  @"+nick,13,MUTED,false);LinearLayout.LayoutParams wp=match();wp.topMargin=dp(3);root.addView(welcome,wp);
        TextView section=text("Сообщения",21,WHITE,true);LinearLayout.LayoutParams sec=match();sec.topMargin=dp(22);root.addView(section,sec);
        LinearLayout add=new LinearLayout(this);add.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams ap=match();ap.topMargin=dp(12);root.addView(add,ap);
        addField=new EditText(this);addField.setSingleLine(true);addField.setHint("@ник контакта");addField.setTextColor(WHITE);addField.setHintTextColor(MUTED);addField.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));add.addView(addField,new LinearLayout.LayoutParams(0,dp(48),1));
        Button addBtn=button("Добавить");add.addView(addBtn);addBtn.setOnClickListener(v->addContact());
        ScrollView scroll=new ScrollView(this);LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1,0,1);slp.topMargin=dp(10);root.addView(scroll,slp);
        list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);
        Button logout=button("Выйти из аккаунта");LinearLayout.LayoutParams lp=match();lp.topMargin=dp(8);root.addView(logout,lp);logout.setOnClickListener(v->logout());
        refreshContacts(true);startPolling();
    }

    private void renderContacts(){
        if(list==null)return;list.removeAllViews();
        if(contacts.length()==0){TextView empty=text("Контактов пока нет. Добавь пользователя по нику.",14,MUTED,false);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(30),dp(16),dp(30));list.addView(empty);return;}
        for(int i=0;i<contacts.length();i++){JSONObject c=contacts.optJSONObject(i);if(c==null)continue;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(12),dp(12),dp(12),dp(12));row.setBackgroundColor(PANEL);
            LinearLayout.LayoutParams rp=match();rp.bottomMargin=dp(7);list.addView(row,rp);
            TextView avatar=text("●",20,ACCENT,true);row.addView(avatar);
            LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-2,1);ip.leftMargin=dp(12);row.addView(info,ip);
            info.addView(text(c.optString("name"),16,WHITE,true));info.addView(text("@"+c.optString("nick"),12,MUTED,false));
            TextView open=text("Открыть  ›",13,ACCENT,true);row.addView(open);
            int id=c.optInt("id");row.setOnClickListener(v->openChat(id));
        }
    }

    private void refreshContacts(boolean showError){
        io.execute(()->{try{JSONObject d=api.get("/api/contacts",token);contacts=d.optJSONArray("contacts");if(contacts==null)contacts=new JSONArray();store.saveContacts(nick,contacts);
                runOnUiThread(()->{renderContacts();if(status!=null)status.setText("● ПОДКЛЮЧЕНО");});}
            catch(Exception e){JSONArray cached=store.getContacts(nick);runOnUiThread(()->{contacts=cached;renderContacts();if(status!=null)status.setText("● ОФЛАЙН · СОХРАНЕНО");if(showError&&cached.length()==0)toast("Нет соединения: "+message(e));});}});
    }

    private void addContact(){
        String value=addField.getText().toString().trim().replace("@","");if(value.isEmpty())return;
        io.execute(()->{try{JSONObject b=new JSONObject();b.put("nick",value);api.post("/api/contacts",b,token);runOnUiThread(()->addField.setText(""));refreshContacts(true);}
            catch(Exception e){runOnUiThread(()->toast(message(e)));}});
    }

    private void openChat(int peer){
        activePeer=peer;chatOpen=true;baseRoot();
        JSONObject contact=findContact(peer);String name=contact==null?"Чат":contact.optString("name","Чат");
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,match());
        TextView back=text("‹  Чаты",16,ACCENT,true);top.addView(back);back.setOnClickListener(v->showHome());
        headerTitle=text(name,20,WHITE,true);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,dp(46),1);hp.leftMargin=dp(18);top.addView(headerTitle,hp);
        TextView hint=text("@"+(contact==null?"":contact.optString("nick","")),12,MUTED,false);root.addView(hint,match());
        ScrollView scroll=new ScrollView(this);LinearLayout.LayoutParams sc= new LinearLayout.LayoutParams(-1,0,1);sc.topMargin=dp(12);root.addView(scroll,sc);
        chatMessages=new LinearLayout(this);chatMessages.setOrientation(LinearLayout.VERTICAL);scroll.addView(chatMessages);
        LinearLayout composer=new LinearLayout(this);composer.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams cp=match();cp.topMargin=dp(10);root.addView(composer,cp);
        messageField=new EditText(this);messageField.setSingleLine(false);messageField.setMaxLines(4);messageField.setHint("Сообщение...");messageField.setTextColor(WHITE);messageField.setHintTextColor(MUTED);messageField.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));composer.addView(messageField,new LinearLayout.LayoutParams(0,dp(52),1));
        Button send=button("➤");composer.addView(send);send.setOnClickListener(v->sendMessage());
        loadChat(true);startPolling();
    }

    private JSONObject findContact(int id){for(int i=0;i<contacts.length();i++){JSONObject c=contacts.optJSONObject(i);if(c!=null&&c.optInt("id")==id)return c;}return null;}
    private void loadChat(boolean report){
        if(activePeer<0)return;int peer=activePeer;
        io.execute(()->{try{JSONObject d=api.get("/api/messages?with="+peer,token);JSONArray parsed=d.optJSONArray("messages");final JSONArray msgs=parsed==null?new JSONArray():parsed;store.saveMessages(nick,peer,msgs);
                runOnUiThread(()->{if(chatOpen&&activePeer==peer)renderMessages(msgs);});}
            catch(Exception e){JSONArray cached=store.getMessages(nick,peer);runOnUiThread(()->{if(chatOpen&&activePeer==peer){renderMessages(cached);if(report)toast("Показана сохранённая переписка: нет интернета.");}});}});
    }
    private void renderMessages(JSONArray msgs){
        if(chatMessages==null)return;chatMessages.removeAllViews();
        if(msgs.length()==0){TextView empty=text("Пока нет сообщений",14,MUTED,false);empty.setGravity(Gravity.CENTER);empty.setPadding(0,dp(35),0,dp(35));chatMessages.addView(empty);return;}
        for(int i=0;i<msgs.length();i++){JSONObject m=msgs.optJSONObject(i);if(m==null)continue;
            boolean mine=m.optBoolean("mine");LinearLayout line=new LinearLayout(this);line.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);
            LinearLayout.LayoutParams lp=match();lp.bottomMargin=dp(7);chatMessages.addView(line,lp);
            TextView bubble=text(m.optString("text",m.optString("name","Файл")),14,WHITE,false);bubble.setPadding(dp(12),dp(9),dp(12),dp(9));bubble.setMaxWidth(getResources().getDisplayMetrics().widthPixels*3/4);bubble.setBackgroundColor(mine?0xFF354A8C:PANEL);line.addView(bubble);
            TextView time=text(m.optString("time",""),10,MUTED,false);LinearLayout.LayoutParams tp=match();chatMessages.addView(time,tp);
        }
    }
    private void sendMessage(){
        String value=messageField.getText().toString().trim();if(value.isEmpty()||activePeer<0)return;int peer=activePeer;messageField.setText("");
        io.execute(()->{try{JSONObject b=new JSONObject();b.put("to",peer);b.put("text",value);api.post("/api/messages",b,token);loadChat(false);}
            catch(Exception e){runOnUiThread(()->{messageField.setText(value);toast("Не отправлено: "+message(e));});}});
    }
    private void startPolling(){
        handler.removeCallbacks(pollTask);if(!polling)return;handler.postDelayed(pollTask,3500);
    }
    private final Runnable pollTask=new Runnable(){public void run(){if(!polling)return;if(chatOpen)loadChat(false);else refreshContacts(false);handler.postDelayed(this,3500);}};
    private void logout(){
        polling=false;handler.removeCallbacks(pollTask);io.execute(()->{try{api.post("/api/logout",new JSONObject(),token);}catch(Exception ignored){}
            token="";getSharedPreferences("dnet",MODE_PRIVATE).edit().remove("token").apply();runOnUiThread(this::showAuth);});
    }
    private void hideKeyboard(){try{((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);}catch(Exception ignored){}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private String message(Exception e){String s=e.getMessage();return s==null?"Ошибка подключения":s;}
    @Override protected void onDestroy(){polling=false;handler.removeCallbacksAndMessages(null);io.shutdownNow();super.onDestroy();}
}
