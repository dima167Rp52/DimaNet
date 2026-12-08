package com.dima.dimanet;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.webrtc.*;

import org.webrtc.audio.JavaAudioDeviceModule;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class CallActivity extends Activity {
    private static final String TAG = "DimaNetCall";
    private void rtcLog(String message){ Log.i(TAG, "callId=" + callId + " " + message); }
    public static final String EXTRA_TOKEN="token", EXTRA_CALL_ID="call_id", EXTRA_PEER_NAME="peer_name",
        EXTRA_IS_CALLER="is_caller", EXTRA_START_VIDEO="start_video";
    private static final int REQ_MIC=7201, REQ_CAMERA=7202, REQ_SCREEN=7203, REQ_CAMERA_TOGGLE=7204;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService network=java.util.concurrent.Executors.newSingleThreadExecutor();
    private ApiClient api;
    private String token,callId,peerName;
    private boolean caller,startVideo,finished=false,muted=false,cameraEnabled=false;
    private TextView status;
    private Button muteButton,cameraButton,screenButton,switchButton;
    private SurfaceViewRenderer remoteRenderer,localRenderer;
    private EglBase egl;
    private PeerConnectionFactory factory;
    private JavaAudioDeviceModule audioModule;
    private PeerConnection peer;
    private AudioSource audioSource;
    private AudioTrack audioTrack;
    private VideoSource cameraSource,screenSource;
    private VideoTrack cameraTrack,screenTrack,remoteTrack;
    private CameraVideoCapturer cameraCapturer;
    private ScreenCapturerAndroid screenCapturer;
    private SurfaceTextureHelper cameraTexture,screenTexture;
    private RtpSender audioSender,videoSender;
    private AudioManager audioManager;
    private int oldAudioMode;
    private boolean oldSpeaker;

    private final Runnable statePoll= new Runnable(){@Override public void run(){
        if(finished||callId==null)return;
        network.execute(()->{
            try{
                JSONObject result=api.get("/api/calls/state?call_id="+android.net.Uri.encode(callId),token);
                String state=result.optString("status","");
                if("ended".equals(state)||"declined".equals(state)||"missed".equals(state)){
                    main.post(()->{setStatus("Звонок завершён");cleanup(false);});return;
                }
            }catch(Exception ignored){}
            main.postDelayed(this,2500);
        });
    }};

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        token=getIntent().getStringExtra(EXTRA_TOKEN);
        callId=getIntent().getStringExtra(EXTRA_CALL_ID);
        peerName=getIntent().getStringExtra(EXTRA_PEER_NAME);
        caller=getIntent().getBooleanExtra(EXTRA_IS_CALLER,false);
        startVideo=getIntent().getBooleanExtra(EXTRA_START_VIDEO,false);
        api=new ApiClient("https://desktop-q90p2td.tail81c66d.ts.net/");
        buildUi();
        audioManager=(AudioManager)getSystemService(AUDIO_SERVICE);
        oldAudioMode=audioManager.getMode();oldSpeaker=audioManager.isSpeakerphoneOn();
        audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);audioManager.setSpeakerphoneOn(true);
        rtcLog("Audio route configured: mode=" + audioManager.getMode() + ", speaker=" + audioManager.isSpeakerphoneOn() + ", micPermission=" + (checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED));
        requestMicrophone();
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void buildUi(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14),dp(14),dp(14),dp(12));root.setBackgroundColor(0xFF101218);setContentView(root);
        TextView title=new TextView(this);title.setText("DimaNet · "+(peerName==null?"Звонок":peerName));
        title.setTextColor(Color.WHITE);title.setTextSize(21);title.setGravity(Gravity.CENTER);
        root.addView(title,new LinearLayout.LayoutParams(-1,dp(48)));
        status=new TextView(this);status.setText("Подготовка звонка…");status.setTextColor(0xFFB8C0D4);
        status.setTextSize(14);status.setGravity(Gravity.CENTER);root.addView(status,new LinearLayout.LayoutParams(-1,dp(34)));
        remoteRenderer=new SurfaceViewRenderer(this);remoteRenderer.setBackgroundColor(0xFF202431);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,0,1);rp.topMargin=dp(8);root.addView(remoteRenderer,rp);
        localRenderer=new SurfaceViewRenderer(this);localRenderer.setBackgroundColor(0xFF252A36);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(112),dp(150));lp.gravity=Gravity.RIGHT;lp.topMargin=dp(8);root.addView(localRenderer,lp);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER);root.addView(controls,new LinearLayout.LayoutParams(-1,dp(64)));
        muteButton=control("🎙");cameraButton=control("📷");screenButton=control("▣");switchButton=control("🔄");Button end=control("Завершить");
        controls.addView(muteButton);controls.addView(cameraButton);controls.addView(screenButton);controls.addView(switchButton);controls.addView(end);
        muteButton.setOnClickListener(v->toggleMute());cameraButton.setOnClickListener(v->toggleCamera());
        screenButton.setOnClickListener(v->toggleScreen());switchButton.setOnClickListener(v->switchCamera());end.setOnClickListener(v->endCall());
        switchButton.setEnabled(false);
    }
    private Button control(String label){Button b=new Button(this);b.setText(label);b.setTextSize(12);b.setAllCaps(false);b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF354A8C));return b;}

    private void requestMicrophone(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            setStatus("Нужно разрешение на микрофон…");requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},REQ_MIC);
        }else requestCameraIfNeeded();
    }
    private void requestCameraIfNeeded(){
        if(startVideo&&checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            setStatus("Нужно разрешение на камеру…");requestPermissions(new String[]{Manifest.permission.CAMERA},REQ_CAMERA);
        }else beginCall();
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==REQ_MIC){
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
                fail("Без разрешения на микрофон звонок невозможен.");return;
            }
            requestCameraIfNeeded();
        }else if(requestCode==REQ_CAMERA){
            if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
                startVideo=false;toast("Доступ к камере не предоставлен. Продолжаем голосовой звонок.");
            }
            beginCall();
        }else if(requestCode==REQ_CAMERA_TOGGLE){
            if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)enableCameraInternal();
            else toast("Доступ к камере не предоставлен.");
        }
    }

    private void beginCall(){
        if(finished)return;setStatus(caller?"Вызываем…":"Принимаем звонок…");
        network.execute(()->{
            try{
                if(!caller){JSONObject body=new JSONObject();body.put("call_id",callId);api.post("/api/calls/accept",body,token);}
                JSONObject ice=api.get("/api/calls/ice",token);
                main.post(()->{
                    if(finished)return;
                    try{createRtc(ice.optJSONArray("iceServers"));if(startVideo)enableCameraInternal();createOfferAndConnect();}
                    catch(Exception e){fail("Не удалось подготовить звонок: "+e.getMessage());}
                });
            }catch(Exception e){main.post(()->fail("Не удалось подключиться: "+e.getMessage()));}
        });
    }

    private void createRtc(JSONArray iceArray){
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(getApplicationContext()).createInitializationOptions());
        egl=EglBase.create();
        audioModule=JavaAudioDeviceModule.builder(getApplicationContext()).createAudioDeviceModule();
        factory=PeerConnectionFactory.builder().setAudioDeviceModule(audioModule)
            .setVideoEncoderFactory(new DefaultVideoEncoderFactory(egl.getEglBaseContext(),true,true))
            .setVideoDecoderFactory(new DefaultVideoDecoderFactory(egl.getEglBaseContext())).createPeerConnectionFactory();
        remoteRenderer.init(egl.getEglBaseContext(),null);remoteRenderer.setEnableHardwareScaler(true);
        localRenderer.init(egl.getEglBaseContext(),null);localRenderer.setEnableHardwareScaler(true);
        List<PeerConnection.IceServer> servers=new ArrayList<>();
        if(iceArray!=null)for(int i=0;i<iceArray.length();i++){
            JSONObject item=iceArray.optJSONObject(i);if(item==null)continue;
            Object urls=item.opt("urls");List<String> list=new ArrayList<>();
            if(urls instanceof JSONArray){JSONArray arr=(JSONArray)urls;for(int k=0;k<arr.length();k++)list.add(arr.optString(k));}
            else if(urls instanceof String)list.add((String)urls);
            if(!list.isEmpty())servers.add(PeerConnection.IceServer.builder(list)
                .setUsername(item.optString("username","")).setPassword(item.optString("credential","")).createIceServer());
        }
        if(servers.isEmpty())servers.add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer());
        rtcLog("Creating PeerConnection; ICE servers=" + servers.size());
        PeerConnection.RTCConfiguration config=new PeerConnection.RTCConfiguration(servers);
        config.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;
        peer=factory.createPeerConnection(config,new PeerConnection.Observer(){
            @Override public void onSignalingChange(PeerConnection.SignalingState s){rtcLog("Signaling state=" + s);}
            @Override public void onIceConnectionChange(PeerConnection.IceConnectionState s){
                rtcLog("ICE connection state=" + s);
                main.post(()->{
                    if(s==PeerConnection.IceConnectionState.CONNECTED||s==PeerConnection.IceConnectionState.COMPLETED)setStatus("Звонок подключён");
                    else if(s==PeerConnection.IceConnectionState.CHECKING)setStatus("Соединяемся…");
                    else if(s==PeerConnection.IceConnectionState.FAILED)setStatus("Не удалось установить соединение. Проверь интернет.");
                    else if(s==PeerConnection.IceConnectionState.DISCONNECTED)setStatus("Соединение прервано…");
                });
            }
            @Override public void onIceConnectionReceivingChange(boolean b){}
            @Override public void onIceGatheringChange(PeerConnection.IceGatheringState s){rtcLog("ICE gathering state=" + s);}
            @Override public void onIceCandidate(IceCandidate c){rtcLog("Local ICE candidate: " + c.sdpMid + " / " + c.sdpMLineIndex);}
            @Override public void onIceCandidatesRemoved(IceCandidate[] c){}
            @Override public void onAddStream(MediaStream s){
                rtcLog("Remote stream received: audioTracks=" + s.audioTracks.size() + ", videoTracks=" + s.videoTracks.size());
                for(AudioTrack track:s.audioTracks){track.setEnabled(true);rtcLog("Remote audio track enabled via onAddStream: " + track.id());}
                if(!s.videoTracks.isEmpty())attachRemote(s.videoTracks.get(0));
            }
            @Override public void onRemoveStream(MediaStream s){}
            @Override public void onDataChannel(DataChannel c){}
            @Override public void onRenegotiationNeeded(){}
            @Override public void onAddTrack(RtpReceiver receiver,MediaStream[] streams){
                MediaStreamTrack track=receiver.track();
                rtcLog("Remote track received: kind=" + (track==null ? "null" : track.kind()) + ", id=" + (track==null ? "null" : track.id()));
                if(track instanceof AudioTrack){
                    ((AudioTrack)track).setEnabled(true);
                    rtcLog("Remote audio track explicitly enabled.");
                }else if(track instanceof VideoTrack){
                    attachRemote((VideoTrack)track);
                }
            }
        });
        if(peer==null)throw new IllegalStateException("WebRTC не создал соединение.");
        MediaConstraints constraints=new MediaConstraints();
        constraints.mandatory.add(new MediaConstraints.KeyValuePair("googEchoCancellation","true"));
        constraints.mandatory.add(new MediaConstraints.KeyValuePair("googNoiseSuppression","true"));
        constraints.mandatory.add(new MediaConstraints.KeyValuePair("googAutoGainControl","true"));
        audioSource=factory.createAudioSource(constraints);
        audioTrack=factory.createAudioTrack("dima_audio",audioSource);
        audioTrack.setEnabled(true);
        rtcLog("Local audio track created and enabled; audio source=" + (audioSource!=null) + ", sender will be added.");
        // Схема как в веб-версии: микрофон добавляется через addTrack().
        audioSender=peer.addTrack(audioTrack,java.util.Collections.singletonList("dima_audio_stream"));
        rtcLog("Local audio track added; sender=" + (audioSender!=null));
        RtpTransceiver.RtpTransceiverInit init=new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV);
        RtpTransceiver videoTransceiver=peer.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,init);
        videoSender=videoTransceiver.getSender();
    }

    private void attachRemote(VideoTrack track){remoteTrack=track;main.post(()->{if(!finished&&remoteRenderer!=null){track.addSink(remoteRenderer);setStatus("Получаем видео…");}});}

    private void createOfferAndConnect(){
        setStatus("Создаём соединение…");network.execute(()->{
            try{
                rtcLog("Creating SDP offer.");
                SessionDescription offer=createOffer();
                setLocal(offer);
                rtcLog("Local SDP set; waiting for ICE gathering.");
                long end=System.currentTimeMillis()+15000;
                while(System.currentTimeMillis()<end&&peer!=null&&peer.iceGatheringState()!=PeerConnection.IceGatheringState.COMPLETE)Thread.sleep(100);
                SessionDescription local=peer.getLocalDescription();
                JSONObject body=new JSONObject();body.put("call_id",callId);body.put("sdp",local.description);body.put("type",local.type.canonicalForm());
                rtcLog("Sending SDP offer to server; SDP length=" + local.description.length());
                JSONObject answer=api.post("/api/calls/offer",body,token);
                rtcLog("Server returned SDP answer; type=" + answer.optString("type") + ", length=" + answer.optString("sdp").length());
                setRemote(new SessionDescription(SessionDescription.Type.fromCanonicalForm(answer.getString("type")),answer.getString("sdp")));
                rtcLog("Remote SDP successfully set.");
                main.post(()->{if(!finished){setStatus("Ожидаем подключения…");main.postDelayed(statePoll,2500);}});
            }catch(Exception e){main.post(()->fail("Ошибка соединения: "+e.getMessage()));}
        });
    }
    private SessionDescription createOffer()throws Exception{
        CountDownLatch latch=new CountDownLatch(1);AtomicReference<SessionDescription> value=new AtomicReference<>();AtomicReference<String> error=new AtomicReference<>();
        peer.createOffer(new SdpObserver(){public void onCreateSuccess(SessionDescription s){value.set(s);latch.countDown();}
            public void onSetSuccess(){}public void onCreateFailure(String e){error.set(e);latch.countDown();}public void onSetFailure(String e){}},new MediaConstraints());
        if(!latch.await(20,TimeUnit.SECONDS))throw new Exception("Истекло время создания SDP.");if(error.get()!=null)throw new Exception(error.get());return value.get();
    }
    private void setLocal(SessionDescription s)throws Exception{
        CountDownLatch latch=new CountDownLatch(1);AtomicReference<String> error=new AtomicReference<>();
        peer.setLocalDescription(new SdpObserver(){public void onCreateSuccess(SessionDescription x){}public void onSetSuccess(){latch.countDown();}
            public void onCreateFailure(String e){}public void onSetFailure(String e){error.set(e);latch.countDown();}},s);
        if(!latch.await(20,TimeUnit.SECONDS))throw new Exception("Тайм-аут настройки SDP.");if(error.get()!=null)throw new Exception(error.get());
    }
    private void setRemote(SessionDescription s)throws Exception{
        CountDownLatch latch=new CountDownLatch(1);AtomicReference<String> error=new AtomicReference<>();
        peer.setRemoteDescription(new SdpObserver(){public void onCreateSuccess(SessionDescription x){}public void onSetSuccess(){latch.countDown();}
            public void onCreateFailure(String e){}public void onSetFailure(String e){error.set(e);latch.countDown();}},s);
        if(!latch.await(20,TimeUnit.SECONDS))throw new Exception("Тайм-аут получения ответа.");if(error.get()!=null)throw new Exception(error.get());
    }

    private void enableCameraInternal(){
        if(cameraEnabled||peer==null||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            CameraEnumerator enumerator=new Camera2Enumerator(this);String selected=null;
            for(String name:enumerator.getDeviceNames())if(enumerator.isFrontFacing(name)){selected=name;break;}
            if(selected==null&&enumerator.getDeviceNames().length>0)selected=enumerator.getDeviceNames()[0];
            if(selected==null)throw new Exception("Камера не найдена.");
            cameraCapturer=enumerator.createCapturer(selected,null);if(cameraCapturer==null)throw new Exception("Не удалось открыть камеру.");
            cameraSource=factory.createVideoSource(false);cameraTexture=SurfaceTextureHelper.create("DimaNetCamera",egl.getEglBaseContext());
            cameraCapturer.initialize(cameraTexture,this,cameraSource.getCapturerObserver());cameraCapturer.startCapture(1280,720,24);
            cameraTrack=factory.createVideoTrack("dima_camera",cameraSource);cameraTrack.addSink(localRenderer);
            videoSender.setTrack(cameraTrack,false);cameraEnabled=true;cameraButton.setText("📹");switchButton.setEnabled(true);updateCameraState(true);
        }catch(Exception e){toast("Не удалось включить камеру: "+e.getMessage());}
    }
    private void toggleCamera(){
        if(!cameraEnabled){
            if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},REQ_CAMERA_TOGGLE);return;}
            enableCameraInternal();
        }else{
            cameraEnabled=false;videoSender.setTrack(null,false);stopCameraCapture();cameraButton.setText("📷");switchButton.setEnabled(false);updateCameraState(false);
        }
    }
    private void stopCameraCapture(){
        if(cameraCapturer!=null){try{cameraCapturer.stopCapture();}catch(Exception ignored){}cameraCapturer.dispose();cameraCapturer=null;}
        if(cameraTexture!=null){cameraTexture.dispose();cameraTexture=null;}
        if(cameraSource!=null){cameraSource.dispose();cameraSource=null;}
        if(cameraTrack!=null){try{cameraTrack.removeSink(localRenderer);}catch(Exception ignored){}cameraTrack.dispose();cameraTrack=null;}
    }
    private void switchCamera(){if(cameraCapturer!=null)cameraCapturer.switchCamera(null);}

    private void toggleScreen(){
        if(screenCapturer!=null){stopScreen();return;}
        MediaProjectionManager manager=(MediaProjectionManager)getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        startActivityForResult(manager.createScreenCaptureIntent(),REQ_SCREEN);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=REQ_SCREEN)return;
        if(resultCode!=RESULT_OK||data==null){toast("Демонстрация экрана отменена.");return;}
        Intent service=new Intent(this,ScreenShareService.class);
        if(Build.VERSION.SDK_INT>=26)startForegroundService(service);else startService(service);
        main.postDelayed(()->startScreen(resultCode,data),700);
    }
    private void startScreen(int resultCode,Intent data){
        if(finished||!ScreenShareService.active)return;
        try{
            screenCapturer=new ScreenCapturerAndroid(data,new android.media.projection.MediaProjection.Callback(){@Override public void onStop(){main.post(()->stopScreen());}});
            screenSource=factory.createVideoSource(true);screenTexture=SurfaceTextureHelper.create("DimaNetScreen",egl.getEglBaseContext());
            screenCapturer.initialize(screenTexture,this,screenSource.getCapturerObserver());screenCapturer.startCapture(1280,720,15);
            screenTrack=factory.createVideoTrack("dima_screen",screenSource);screenTrack.addSink(localRenderer);
            videoSender.setTrack(screenTrack,false);screenButton.setText("Стоп");updateCameraState(true);
        }catch(Exception e){toast("Не удалось начать демонстрацию: "+e.getMessage());stopScreen();}
    }
    private void stopScreen(){
        if(screenCapturer!=null){try{screenCapturer.stopCapture();}catch(Exception ignored){}screenCapturer.dispose();screenCapturer=null;}
        if(screenTrack!=null){screenTrack.removeSink(localRenderer);screenTrack.dispose();screenTrack=null;}
        if(screenTexture!=null){screenTexture.dispose();screenTexture=null;}
        if(screenSource!=null){screenSource.dispose();screenSource=null;}
        if(videoSender!=null)videoSender.setTrack(cameraEnabled?cameraTrack:null,false);
        screenButton.setText("▣");updateCameraState(cameraEnabled);stopService(new Intent(this,ScreenShareService.class));
    }
    private void updateCameraState(boolean enabled){
        network.execute(()->{try{JSONObject b=new JSONObject();b.put("call_id",callId);b.put("enabled",enabled);api.post("/api/calls/camera-state",b,token);}catch(Exception ignored){}});
    }
    private void toggleMute(){muted=!muted;if(audioTrack!=null)audioTrack.setEnabled(!muted);muteButton.setText(muted?"🔇":"🎙");}
    private void endCall(){
        if(finished)return;network.execute(()->{try{JSONObject b=new JSONObject();b.put("call_id",callId);api.post("/api/calls/hangup",b,token);}catch(Exception ignored){}main.post(()->cleanup(false));});
    }
    private void fail(String message){if(finished)return;setStatus(message);new AlertDialog.Builder(this).setTitle("Звонок не запущен").setMessage(message).setPositiveButton("Закрыть",(d,w)->cleanup(true)).show();}
    private void cleanup(boolean notify){
        if(finished)return;finished=true;main.removeCallbacks(statePoll);
        if(notify&&callId!=null)network.execute(()->{try{JSONObject b=new JSONObject();b.put("call_id",callId);api.post("/api/calls/hangup",b,token);}catch(Exception ignored){}});
        try{stopScreen();}catch(Exception ignored){}stopCameraCapture();
        if(peer!=null){try{peer.close();peer.dispose();}catch(Exception ignored){}peer=null;}
        if(audioTrack!=null){audioTrack.dispose();audioTrack=null;}if(audioSource!=null){audioSource.dispose();audioSource=null;}
        if(remoteTrack!=null){try{remoteTrack.removeSink(remoteRenderer);}catch(Exception ignored){}remoteTrack=null;}
        if(factory!=null){factory.dispose();factory=null;}if(audioModule!=null){audioModule.release();audioModule=null;}
        if(egl!=null){egl.release();egl=null;}
        if(remoteRenderer!=null){remoteRenderer.release();remoteRenderer=null;}if(localRenderer!=null){localRenderer.release();localRenderer=null;}
        if(audioManager!=null){audioManager.setMode(oldAudioMode);audioManager.setSpeakerphoneOn(oldSpeaker);}
        network.shutdown();finish();
    }
    private void setStatus(String value){if(status!=null)status.setText(value);}
    private void toast(String value){Toast.makeText(this,value,Toast.LENGTH_LONG).show();}
    @Override public void onBackPressed(){new AlertDialog.Builder(this).setTitle("Завершить звонок?").setNegativeButton("Остаться",null).setPositiveButton("Завершить",(d,w)->endCall()).show();}
    @Override protected void onDestroy(){if(!finished)cleanup(true);super.onDestroy();}
}
