package com.dima.dimanet;

import android.app.Activity;
import android.app.DownloadManager;
import android.os.Environment;
import android.content.Intent;
import android.net.Uri;
import android.media.MediaRecorder;
import android.media.MediaPlayer;
import android.graphics.BitmapFactory;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.app.AlertDialog;
import android.widget.PopupMenu;
import android.Manifest;
import android.content.pm.PackageManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;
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
    private static final String SERVER_URL="https://desktop-q90p2td.tail81c66d.ts.net/";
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
    private LinearLayout searchResults;
    private MediaRecorder voiceRecorder;
    private MediaPlayer audioPlayer;
    private File voiceFile;
    private Uri cameraPhotoUri;
    private static final int PICK_FILE=4101, PICK_GALLERY=4103, TAKE_PHOTO=4104;
    private boolean recordingVoice=false;
    private TextView status, headerTitle;
    private boolean showingRegister=false, chatOpen=false, polling=false;
    private String lastRenderedMessages="";
    private int lastRenderedPeer=-1;
    private volatile boolean checkingIncomingCall=false;
    private String shownIncomingCallId="";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store=new LocalStore(this);
        android.content.SharedPreferences p=getSharedPreferences("dnet",MODE_PRIVATE);
        String savedBase=SERVER_URL;
        p.edit().putString("server",SERVER_URL).apply();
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
        nickField=field("Никнейм",false); if(!nick.isEmpty())nickField.setText(nick);
        passField=field("Пароль",true);
        nameField=field("Имя для регистрации",false); nameField.setVisibility(View.GONE);
        TextView error=text("",13,0xFFFF8585,false); LinearLayout.LayoutParams ep=match();ep.topMargin=dp(10);root.addView(error,ep);
        Button submit=button("Войти"); LinearLayout.LayoutParams bp=match();bp.topMargin=dp(16);root.addView(submit,bp);
        TextView toggle=text("Нет аккаунта? Зарегистрироваться",14,ACCENT,true); toggle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp=match();tp.topMargin=dp(18);root.addView(toggle,tp);
        toggle.setOnClickListener(v->{showingRegister=!showingRegister;nameField.setVisibility(showingRegister?View.VISIBLE:View.GONE);title.setText(showingRegister?"Регистрация":"Вход в аккаунт");submit.setText(showingRegister?"Создать аккаунт":"Войти");toggle.setText(showingRegister?"Уже есть аккаунт? Войти":"Нет аккаунта? Зарегистрироваться");error.setText("");});
        submit.setOnClickListener(v->{
            String base=SERVER_URL;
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
            catch(Exception e){displayName=nick;runOnUiThread(()->{showHome();if(status!=null)status.setText("● ОФЛАЙН · СОХРАНЕНО");});}});
    }

    private void showHome(){
        polling=true;chatOpen=false;activePeer=-1;baseRoot();
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,match());
        TextView brand=text("DIMA NET",22,WHITE,true);top.addView(brand,new LinearLayout.LayoutParams(0,dp(44),1));
        status=text("● ПОДКЛЮЧЕНО",11,0xFF70D69A,true);top.addView(status);
        TextView welcome=text(displayName+"  ·  @"+nick,13,MUTED,false);LinearLayout.LayoutParams wp=match();wp.topMargin=dp(3);root.addView(welcome,wp);
        TextView section=text("Сообщения",21,WHITE,true);LinearLayout.LayoutParams sec=match();sec.topMargin=dp(22);root.addView(section,sec);
        Button searchBtn=button("⌕  Найти контакт");LinearLayout.LayoutParams ap=match();ap.topMargin=dp(12);root.addView(searchBtn,ap);searchBtn.setOnClickListener(v->openContactSearch());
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
        activePeer=peer;chatOpen=true;lastRenderedPeer=-1;lastRenderedMessages="";baseRoot();
        JSONObject contact=findContact(peer);String name=contact==null?"Чат":contact.optString("name","Чат");
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,match());
        TextView back=text("‹  Чаты",16,ACCENT,true);top.addView(back);back.setOnClickListener(v->showHome());
        headerTitle=text(name,18,WHITE,true);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,dp(46),1);hp.leftMargin=dp(12);top.addView(headerTitle,hp);
        Button voiceCall=button("☎");voiceCall.setTextSize(15);top.addView(voiceCall);
        Button videoCall=button("▣");videoCall.setTextSize(15);top.addView(videoCall);
        voiceCall.setOnClickListener(v->startOutgoingCall(peer,false));
        videoCall.setOnClickListener(v->startOutgoingCall(peer,true));
        TextView hint=text("@"+(contact==null?"":contact.optString("nick","")),12,MUTED,false);root.addView(hint,match());
        ScrollView scroll=new ScrollView(this);LinearLayout.LayoutParams sc= new LinearLayout.LayoutParams(-1,0,1);sc.topMargin=dp(12);root.addView(scroll,sc);
        chatMessages=new LinearLayout(this);chatMessages.setOrientation(LinearLayout.VERTICAL);scroll.addView(chatMessages);
        LinearLayout composer=new LinearLayout(this);composer.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams cp=match();cp.topMargin=dp(10);root.addView(composer,cp);
        Button attach=button("＋");composer.addView(attach);attach.setOnClickListener(v->pickFile());
        messageField=new EditText(this);messageField.setSingleLine(false);messageField.setMaxLines(4);messageField.setHint("Сообщение...");messageField.setTextColor(WHITE);messageField.setHintTextColor(MUTED);messageField.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));composer.addView(messageField,new LinearLayout.LayoutParams(0,dp(52),1));
        Button voice=button("🎙");composer.addView(voice);voice.setOnClickListener(v->toggleVoiceRecording(voice));
        Button send=button("➤");composer.addView(send);send.setOnClickListener(v->sendMessage());
        loadChat(true);startPolling();
    }

    private JSONObject findContact(int id){for(int i=0;i<contacts.length();i++){JSONObject c=contacts.optJSONObject(i);if(c!=null&&c.optInt("id")==id)return c;}return null;}
    private void loadChat(boolean report){
        if(activePeer<0)return;int peer=activePeer;
        io.execute(()->{try{JSONObject d=api.get("/api/messages?with="+peer,token);JSONArray parsed=d.optJSONArray("messages");final JSONArray msgs=parsed==null?new JSONArray():parsed;store.saveMessages(nick,peer,msgs);
                runOnUiThread(()->{if(chatOpen&&activePeer==peer)renderMessagesIfChanged(msgs,peer);});}
            catch(Exception e){JSONArray cached=store.getMessages(nick,peer);runOnUiThread(()->{if(chatOpen&&activePeer==peer){renderMessagesIfChanged(cached,peer);if(report)toast("Показана сохранённая переписка: нет интернета.");}});}});
    }
    private void renderMessagesIfChanged(JSONArray msgs,int peer){
        String key=msgs.toString();if(lastRenderedPeer==peer&&lastRenderedMessages.equals(key))return;
        lastRenderedPeer=peer;lastRenderedMessages=key;renderMessages(msgs);
    }

    private void renderMessages(JSONArray msgs){
        if(chatMessages==null)return;
        chatMessages.removeAllViews();
        if(msgs.length()==0){
            TextView empty=text("Пока нет сообщений",14,MUTED,false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0,dp(35),0,dp(35));
            chatMessages.addView(empty,match());
            return;
        }
        for(int i=0;i<msgs.length();i++){
            JSONObject m=msgs.optJSONObject(i);
            if(m==null)continue;
            boolean mine=m.optBoolean("mine");
            String kind=m.optString("kind","text");

            LinearLayout line=new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);
            LinearLayout.LayoutParams lineParams=match();
            lineParams.bottomMargin=dp(7);
            chatMessages.addView(line,lineParams);

            LinearLayout column=new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);
            line.addView(column,new LinearLayout.LayoutParams(-2,-2));

            LinearLayout bubble=new LinearLayout(this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(dp(12),dp(9),dp(12),dp(7));
            bubble.setBackgroundColor(mine?0xFF354A8C:PANEL);
            bubble.setMinimumWidth(dp(110));
            column.addView(bubble,new LinearLayout.LayoutParams(-2,-2));

            String filename=m.optString("name","Файл");
            if(kind.equals("image")||kind.equals("gif")){
                TextView label=text("▧  "+filename,12,MUTED,false);
                bubble.addView(label);
                ImageView image=new ImageView(this);
                image.setAdjustViewBounds(true);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                bubble.addView(image,new LinearLayout.LayoutParams(dp(230),dp(190)));
                image.setOnClickListener(v->downloadMessage(m));
                String mediaUrl=m.optString("url","");
                io.execute(()->{
                    File cached=new File(getCacheDir(),"media_"+m.optInt("id")+".img");
                    try{
                        if(!cached.exists())api.downloadMedia(mediaUrl,cached,token);
                        android.graphics.Bitmap bitmap=BitmapFactory.decodeFile(cached.getAbsolutePath());
                        runOnUiThread(()->{if(bitmap!=null)image.setImageBitmap(bitmap);else label.setText("Не удалось открыть изображение");});
                    }catch(Exception e){runOnUiThread(()->label.setText("Ошибка загрузки изображения"));}
                });
                TextView download=text("Скачать изображение ↓",12,0xFFB9C8FF,true);
                bubble.addView(download);
                download.setOnClickListener(v->downloadMessage(m));
                if(!m.optString("text","").isEmpty())bubble.addView(text(m.optString("text"),14,WHITE,false));
            }else if(kind.equals("audio")){
                addVoicePlayer(bubble,m);
            }else if(kind.equals("file")){
                bubble.addView(text("📎  "+filename,14,WHITE,true));
                TextView download=text("Скачать: "+filename,12,0xFFB9C8FF,true);
                bubble.addView(download);
                download.setOnClickListener(v->downloadMessage(m));
            }else{
                TextView content=text(m.optString("text",""),14,WHITE,false);
                content.setMaxWidth(dp(280));
                bubble.addView(content);
            }

            TextView time=text(m.optString("time",""),10,MUTED,false);
            time.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);
            LinearLayout.LayoutParams timeParams=match();
            timeParams.topMargin=dp(5);
            bubble.addView(time,timeParams);

            if(mine){
                TextView actions=text("⋮  Действия",11,0xFFB9C8FF,true);
                actions.setGravity(Gravity.RIGHT);
                LinearLayout.LayoutParams actionParams=match();
                actionParams.topMargin=dp(3);
                column.addView(actions,actionParams);
                actions.setOnClickListener(v->showMessageActions(m,actions));
                bubble.setOnLongClickListener(v->{showMessageActions(m,bubble);return true;});
            }
        }
    }

    private void addVoicePlayer(LinearLayout bubble,JSONObject message){
        LinearLayout playerRow=new LinearLayout(this);
        playerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(dp(250),-2);
        bubble.addView(playerRow,rowParams);

        TextView play=text("▶",18,Color.WHITE,true);
        play.setGravity(Gravity.CENTER);
        play.setBackgroundColor(0xFF239B61);
        LinearLayout.LayoutParams playParams=new LinearLayout.LayoutParams(dp(42),dp(42));
        playParams.rightMargin=dp(10);
        playerRow.addView(play,playParams);

        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        playerRow.addView(content,new LinearLayout.LayoutParams(0,-2,1));

        VoiceWaveView wave=new VoiceWaveView();
        content.addView(wave,new LinearLayout.LayoutParams(-1,dp(34)));

        LinearLayout meta=new LinearLayout(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(meta,new LinearLayout.LayoutParams(-1,-2));
        meta.addView(text("Голосовое сообщение",10,MUTED,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView clock=text("0:00",10,MUTED,false);
        meta.addView(clock);

        File audio=new File(getCacheDir(),"voice_play_"+message.optInt("id")+".audio");
        play.setOnClickListener(v->{
            if(audioPlayer!=null&&audioPlayer.isPlaying()){
                audioPlayer.pause();
                play.setText("▶");
                return;
            }
            if(audioPlayer!=null&&audioPlayer.isPlaying()==false&&audioPlayer.getDuration()>0&&audioPlayer.getCurrentPosition()<audioPlayer.getDuration()){
                audioPlayer.start();
                play.setText("Ⅱ");
                updateVoiceProgress(audioPlayer,wave,clock,play);
                return;
            }
            play.setEnabled(false);
            play.setText("…");
            io.execute(()->{
                try{
                    if(!audio.exists())api.downloadMedia(message.optString("url",""),audio,token);
                    runOnUiThread(()->{
                        try{
                            if(audioPlayer!=null){audioPlayer.release();audioPlayer=null;}
                            audioPlayer=new MediaPlayer();
                            audioPlayer.setDataSource(audio.getAbsolutePath());
                            audioPlayer.setOnPreparedListener(mp->{
                                play.setEnabled(true);play.setText("Ⅱ");mp.start();
                                updateVoiceProgress(mp,wave,clock,play);
                            });
                            audioPlayer.setOnCompletionListener(mp->{
                                play.setText("▶");wave.setProgress(0);
                                clock.setText(formatAudioTime(mp.getDuration()));
                            });
                            audioPlayer.setOnErrorListener((mp,what,extra)->{
                                play.setEnabled(true);play.setText("▶");toast("Не удалось воспроизвести голосовое сообщение");return true;
                            });
                            audioPlayer.prepareAsync();
                        }catch(Exception e){play.setEnabled(true);play.setText("▶");toast(message(e));}
                    });
                }catch(Exception e){runOnUiThread(()->{play.setEnabled(true);play.setText("▶");toast("Не удалось загрузить аудио: "+message(e));});}
            });
        });
        wave.setOnSeek(progress->{
            if(audioPlayer!=null&&audioPlayer.getDuration()>0){
                audioPlayer.seekTo((int)(audioPlayer.getDuration()*progress));
                wave.setProgress(progress);
            }
        });
    }

    private void updateVoiceProgress(MediaPlayer player,VoiceWaveView wave,TextView clock,TextView play){
        if(player==null)return;
        int duration=player.getDuration(),current=player.getCurrentPosition();
        wave.setProgress(duration>0?(float)current/duration:0);
        clock.setText(player.isPlaying()?formatAudioTime(current)+" / "+formatAudioTime(duration):formatAudioTime(duration));
        if(player.isPlaying())handler.postDelayed(()->{
            if(audioPlayer==player&&player.isPlaying())updateVoiceProgress(player,wave,clock,play);
        },150);
        else play.setText("▶");
    }

    private String formatAudioTime(int milliseconds){
        int seconds=Math.max(0,milliseconds/1000);
        return (seconds/60)+":"+String.format(java.util.Locale.US,"%02d",seconds%60);
    }

    private class VoiceWaveView extends View{
        private final android.graphics.Paint paint=new android.graphics.Paint(3);
        private float progress=0;
        private java.util.function.Consumer<Float> seek;
        VoiceWaveView(){super(MainActivity.this);setFocusable(true);}
        void setProgress(float value){progress=Math.max(0,Math.min(1,value));invalidate();}
        void setOnSeek(java.util.function.Consumer<Float> callback){seek=callback;}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);
            int count=34;float gap=dp(2),barWidth=Math.max(dp(2),(getWidth()-gap*(count-1))/count);
            for(int i=0;i<count;i++){
                float height=dp(5+(i*19+7+i*i)%19);
                float left=i*(barWidth+gap),top=(getHeight()-height)/2f;
                paint.setColor((i+1f)/count<=progress?0xFF239B61:0xFFA9CDB7);
                canvas.drawRoundRect(left,top,left+barWidth,top+height,dp(3),dp(3),paint);
            }
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent event){
            if(event.getAction()==android.view.MotionEvent.ACTION_UP){
                float value=Math.max(0,Math.min(1,event.getX()/Math.max(1,getWidth())));
                if(seek!=null)seek.accept(value);
                return true;
            }
            return true;
        }
    }

    private void showMessageActions(JSONObject message,View anchor){
        PopupMenu menu=new PopupMenu(this,anchor);
        if("text".equals(message.optString("kind")))menu.getMenu().add("Изменить");
        menu.getMenu().add("Удалить у себя");menu.getMenu().add("Удалить у всех");
        menu.setOnMenuItemClickListener(item->{
            String action=item.getTitle().toString();
            if(action.equals("Изменить"))editMessage(message);
            else if(action.equals("Удалить у себя"))deleteMessage(message,"me");
            else if(action.equals("Удалить у всех"))deleteMessage(message,"all");
            return true;
        });menu.show();
    }

    private void editMessage(JSONObject message){
        EditText input=new EditText(this);input.setText(message.optString("text",""));input.setTextColor(WHITE);input.setHintTextColor(MUTED);
        new AlertDialog.Builder(this).setTitle("Изменить сообщение").setView(input)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(dialog,which)->{
                String value=input.getText().toString().trim();if(value.isEmpty())return;
                io.execute(()->{try{JSONObject body=new JSONObject();body.put("text",value);api.patch("/api/messages/"+message.optInt("id"),body,token);loadChat(false);}
                    catch(Exception e){runOnUiThread(()->toast("Не удалось изменить: "+message(e)));}});
            }).show();
    }

    private void deleteMessage(JSONObject message,String mode){
        new AlertDialog.Builder(this).setTitle("Удалить сообщение?")
            .setMessage(mode.equals("all")?"Сообщение будет удалено у всех участников.":"Сообщение исчезнет только у тебя.")
            .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dialog,which)->{
                io.execute(()->{try{api.delete("/api/messages/"+message.optInt("id")+"?mode="+mode,token);loadChat(false);}
                    catch(Exception e){runOnUiThread(()->toast("Не удалось удалить: "+message(e)));}});
            }).show();
    }

    private void sendMessage(){
        String value=messageField.getText().toString().trim();if(value.isEmpty()||activePeer<0)return;int peer=activePeer;messageField.setText("");
        io.execute(()->{try{JSONObject b=new JSONObject();b.put("to",peer);b.put("text",value);api.post("/api/messages",b,token);loadChat(false);}
            catch(Exception e){runOnUiThread(()->{messageField.setText(value);toast("Не отправлено: "+message(e));});}});
    }
    private void startPolling(){
        handler.removeCallbacks(pollTask);if(!polling)return;handler.postDelayed(pollTask,3500);
    }
    private final Runnable pollTask=new Runnable(){public void run(){if(!polling)return;if(chatOpen)loadChat(false);else refreshContacts(false);checkIncomingCall();handler.postDelayed(this,3500);}};
    private void startOutgoingCall(int peer,boolean video){
        if(peer<=0||token.isEmpty())return;
        toast(video?"Запускаем видеозвонок…":"Запускаем звонок…");
        io.execute(()->{
            try{
                JSONObject body=new JSONObject();body.put("to",peer);
                JSONObject result=api.post("/api/calls/start",body,token);
                String callId=result.getString("call_id");
                JSONObject contact=findContact(peer);
                String peerName=contact==null?"Собеседник":contact.optString("name","Собеседник");
                runOnUiThread(()->{
                    Intent intent=new Intent(this,CallActivity.class);
                    intent.putExtra(CallActivity.EXTRA_TOKEN,token);
                    intent.putExtra(CallActivity.EXTRA_CALL_ID,callId);
                    intent.putExtra(CallActivity.EXTRA_PEER_NAME,peerName);
                    intent.putExtra(CallActivity.EXTRA_IS_CALLER,true);
                    intent.putExtra(CallActivity.EXTRA_START_VIDEO,video);
                    startActivity(intent);
                });
            }catch(Exception e){runOnUiThread(()->toast("Не удалось начать звонок: "+message(e)));}
        });
    }

    private void checkIncomingCall(){
        if(checkingIncomingCall||token.isEmpty())return;
        checkingIncomingCall=true;
        io.execute(()->{
            try{
                JSONObject result=api.get("/api/calls/incoming",token);
                JSONObject call=result.optJSONObject("call");
                if(call==null){
                    shownIncomingCallId="";
                }else{
                    String id=call.optString("call_id","");
                    if(!id.isEmpty()&&!id.equals(shownIncomingCallId)){
                        shownIncomingCallId=id;
                        String from=call.optString("from_name","Собеседник");
                        String nick=call.optString("from_nick","");
                        int fromId=call.optInt("from_id",-1);
                        runOnUiThread(()->showIncomingCall(id,from,nick,fromId));
                    }
                }
            }catch(Exception ignored){}
            finally{checkingIncomingCall=false;}
        });
    }

    private void showIncomingCall(String callId,String from,String fromNick,int fromId){
        if(isFinishing()||isDestroyed())return;
        String message=from+(fromNick.isEmpty()?"":"  (@"+fromNick+")")+" звонит вам.";
        new AlertDialog.Builder(this).setTitle("Входящий звонок").setMessage(message)
            .setNegativeButton("Отклонить",(dialog,which)->{
                io.execute(()->{try{JSONObject b=new JSONObject();b.put("call_id",callId);api.post("/api/calls/decline",b,token);}catch(Exception ignored){}});
            })
            .setPositiveButton("Ответить",(dialog,which)->{
                Intent intent=new Intent(this,CallActivity.class);
                intent.putExtra(CallActivity.EXTRA_TOKEN,token);
                intent.putExtra(CallActivity.EXTRA_CALL_ID,callId);
                intent.putExtra(CallActivity.EXTRA_PEER_NAME,from);
                intent.putExtra(CallActivity.EXTRA_IS_CALLER,false);
                intent.putExtra(CallActivity.EXTRA_START_VIDEO,false);
                startActivity(intent);
            }).setOnCancelListener(dialog->{}).show();
    }

    private void logout(){
        polling=false;handler.removeCallbacks(pollTask);io.execute(()->{try{api.post("/api/logout",new JSONObject(),token);}catch(Exception ignored){}
            token="";getSharedPreferences("dnet",MODE_PRIVATE).edit().remove("token").apply();runOnUiThread(this::showAuth);});
    }

    private void openContactSearch(){
        polling=false;handler.removeCallbacks(pollTask);baseRoot();
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top,match());
        TextView back=text("‹  Назад",16,ACCENT,true);top.addView(back);back.setOnClickListener(v->showHome());
        TextView title=text("Поиск контактов",21,WHITE,true);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-2,1);tp.leftMargin=dp(14);top.addView(title,tp);
        LinearLayout search=new LinearLayout(this);search.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams sp=match();sp.topMargin=dp(18);root.addView(search,sp);
        EditText q=new EditText(this);q.setSingleLine(true);q.setHint("Ник или отображаемое имя");q.setTextColor(WHITE);q.setHintTextColor(MUTED);q.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));search.addView(q,new LinearLayout.LayoutParams(0,dp(50),1));
        Button go=button("⌕");search.addView(go);go.setOnClickListener(v->searchUsers(q.getText().toString().trim()));
        q.setOnEditorActionListener((v,action,event)->{searchUsers(q.getText().toString().trim());return true;});
        ScrollView sc=new ScrollView(this);LinearLayout.LayoutParams sl= new LinearLayout.LayoutParams(-1,0,1);sl.topMargin=dp(14);root.addView(sc,sl);
        searchResults=new LinearLayout(this);searchResults.setOrientation(LinearLayout.VERTICAL);sc.addView(searchResults);
        searchUsers("");
    }

    private void downloadMessage(JSONObject message){
        String relative=message.optString("url","");
        if(relative.isEmpty()||!relative.startsWith("/uploads/")){toast("Ссылка на файл недоступна.");return;}
        try{
            String filename=message.optString("name","DimaNet_file").replace("/","_").replace("\\\\","_");
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(SERVER_URL+relative));
            request.addRequestHeader("Authorization","Bearer "+token);
            request.setTitle(filename);request.setDescription("Загрузка из DimaNet");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,filename);
            DownloadManager manager=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            manager.enqueue(request);toast("Файл загружается в папку Downloads.");
        }catch(Exception e){toast("Не удалось скачать файл: "+message(e));}
    }

    private void searchUsers(String query){
        if(searchResults==null)return;searchResults.removeAllViews();
        if(query.length()<2){searchResults.addView(text("Введи минимум 2 символа для поиска.",14,MUTED,false));return;}
        searchResults.addView(text("Ищем…",14,MUTED,false));
        io.execute(()->{try{
            String encoded=URLEncoder.encode(query,"UTF-8");
            JSONObject data=api.get("/api/users/search?q="+encoded,token);
            JSONArray users=data.optJSONArray("users");if(users==null)users=new JSONArray();
            JSONArray found=users;
            runOnUiThread(()->renderSearchResults(found));
        }catch(Exception e){runOnUiThread(()->{if(searchResults!=null){searchResults.removeAllViews();searchResults.addView(text("Ошибка поиска: "+message(e),14,0xFFFF8585,false));}});}});
    }
    private void renderSearchResults(JSONArray users){
        if(searchResults==null)return;searchResults.removeAllViews();
        if(users.length()==0){searchResults.addView(text("Совпадений не найдено.",14,MUTED,false));return;}
        for(int i=0;i<users.length();i++){
            JSONObject u=users.optJSONObject(i);if(u==null)continue;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(12),dp(12),dp(8),dp(12));row.setBackgroundColor(PANEL);
            LinearLayout.LayoutParams rp=match();rp.bottomMargin=dp(7);searchResults.addView(row,rp);
            LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            info.addView(text(u.optString("name"),16,WHITE,true));info.addView(text("@"+u.optString("nick"),12,MUTED,false));
            if(u.optInt("is_contact")==1){row.addView(text("Уже в контактах",12,0xFF70D69A,true));}
            else{Button add=button("Добавить");row.addView(add);String userNick=u.optString("nick");add.setOnClickListener(v->addContactByNick(userNick,add));}
        }
    }
    private void addContactByNick(String userNick,Button button){
        button.setEnabled(false);io.execute(()->{try{JSONObject b=new JSONObject();b.put("nick",userNick);api.post("/api/contacts",b,token);
            runOnUiThread(()->{button.setText("Добавлен");button.setEnabled(false);refreshContacts(false);});}
            catch(Exception e){runOnUiThread(()->{button.setEnabled(true);toast(message(e));});}});
    }
    private void pickFile(){
        if(activePeer<0)return;
        String[] choices={"📷  Сделать фото","🖼  Выбрать из галереи","📁  Выбрать файл"};
        new AlertDialog.Builder(this).setTitle("Прикрепить").setItems(choices,(dialog,which)->{
            if(which==0)openCamera();
            else if(which==1){
                Intent gallery=new Intent(Intent.ACTION_GET_CONTENT);
                gallery.setType("image/*");
                gallery.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(gallery,"Выбрать изображение"),PICK_GALLERY);
            }else{
                Intent files=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                files.addCategory(Intent.CATEGORY_OPENABLE);
                files.setType("*/*");
                startActivityForResult(files,PICK_FILE);
            }
        }).show();
    }

    private void openCamera(){
        try{
            Intent camera=new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            if(camera.resolveActivity(getPackageManager())==null){toast("Камера не найдена.");return;}
            android.content.ContentValues values=new android.content.ContentValues();
            values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"DimaNet_"+System.currentTimeMillis()+".jpg");
            values.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
            if(android.os.Build.VERSION.SDK_INT>=29)
                values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/DimaNet");
            cameraPhotoUri=getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if(cameraPhotoUri==null){toast("Не удалось подготовить сохранение фото.");return;}
            camera.putExtra(android.provider.MediaStore.EXTRA_OUTPUT,cameraPhotoUri);
            camera.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            camera.setClipData(android.content.ClipData.newRawUri("DimaNet photo",cameraPhotoUri));
            startActivityForResult(camera,TAKE_PHOTO);
        }catch(Exception e){
            if(cameraPhotoUri!=null){try{getContentResolver().delete(cameraPhotoUri,null,null);}catch(Exception ignored){}cameraPhotoUri=null;}
            toast("Не удалось открыть камеру: "+message(e));
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==TAKE_PHOTO){
            Uri photoUri=cameraPhotoUri;
            cameraPhotoUri=null;
            if(resultCode==RESULT_OK&&photoUri!=null)uploadSelectedUri(photoUri);
            else if(photoUri!=null){try{getContentResolver().delete(photoUri,null,null);}catch(Exception ignored){}}
            return;
        }
        if(resultCode==RESULT_OK&&(requestCode==PICK_FILE||requestCode==PICK_GALLERY)&&data!=null&&data.getData()!=null){
            uploadSelectedUri(data.getData());
        }
    }

    private void uploadSelectedUri(Uri uri){
        int peer=activePeer;
        io.execute(()->{
            File temp=null;
            try{
                String originalName=getDisplayName(uri);
                if(originalName==null||originalName.trim().isEmpty())originalName="attachment_"+System.currentTimeMillis();
                originalName=originalName.replace("/","_").replace("\\","_");
                temp=new File(getCacheDir(),"upload_"+System.currentTimeMillis()+"_"+originalName);
                try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(temp)){
                    byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
                }
                api.uploadFile(temp,peer,false,token);
                runOnUiThread(()->{toast("Файл отправлен");loadChat(false);});
            }catch(Exception e){runOnUiThread(()->toast("Не удалось отправить файл: "+message(e)));}
            finally{if(temp!=null)temp.delete();}
        });
    }

    private String getDisplayName(Uri uri){
        Cursor cursor=null;
        try{cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null);
            if(cursor!=null&&cursor.moveToFirst())return cursor.getString(0);
        }catch(Exception ignored){}finally{if(cursor!=null)cursor.close();}
        return null;
    }

    private void toggleVoiceRecording(Button button){
        if(recordingVoice){stopVoiceRecording(button);return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},4102);return;
        }
        try{
            voiceFile=new File(getCacheDir(),"voice_"+System.currentTimeMillis()+".m4a");
            voiceRecorder=new MediaRecorder();voiceRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            voiceRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);voiceRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            voiceRecorder.setAudioSamplingRate(44100);voiceRecorder.setAudioEncodingBitRate(96000);voiceRecorder.setOutputFile(voiceFile.getAbsolutePath());
            voiceRecorder.prepare();voiceRecorder.start();recordingVoice=true;button.setText("⏹");toast("Запись идёт. Нажми ⏹ для отправки.");
        }catch(Exception e){releaseRecorder();toast("Не удалось начать запись: "+message(e));}
    }
    private void stopVoiceRecording(Button button){
        try{voiceRecorder.stop();}catch(Exception ignored){}
        releaseRecorder();recordingVoice=false;button.setText("🎙");
        if(voiceFile==null||!voiceFile.exists()||voiceFile.length()==0){toast("Запись не получилась.");return;}
        int peer=activePeer;File send=voiceFile;voiceFile=null;
        io.execute(()->{try{api.uploadFile(send,peer,true,token);runOnUiThread(()->{toast("Голосовое сообщение отправлено");loadChat(false);});}
            catch(Exception e){runOnUiThread(()->toast("Не удалось отправить запись: "+message(e)));}
            finally{send.delete();}});
    }
    private void releaseRecorder(){if(voiceRecorder!=null){try{voiceRecorder.reset();voiceRecorder.release();}catch(Exception ignored){}voiceRecorder=null;}}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==4102&&grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)toast("Нажми 🎙 ещё раз, чтобы начать запись.");
        else if(requestCode==4102)toast("Нужно разрешение на микрофон для записи голосовых сообщений.");
    }

    private void hideKeyboard(){try{((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);}catch(Exception ignored){}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private String message(Exception e){String s=e.getMessage();return s==null?"Ошибка подключения":s;}
    @Override protected void onDestroy(){
        polling=false;handler.removeCallbacksAndMessages(null);io.shutdownNow();
        if(audioPlayer!=null){try{audioPlayer.release();}catch(Exception ignored){}audioPlayer=null;}
        releaseRecorder();super.onDestroy();
    }
}
