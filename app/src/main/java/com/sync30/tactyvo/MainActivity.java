package com.sync30.tactyvo;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.transformer.*;
import org.json.*;
import java.io.*;
import java.util.*;

@UnstableApi
public class MainActivity extends Activity {
    private final int BG=Color.rgb(11,23,34), CARD=Color.rgb(24,42,55), MUTED=Color.rgb(172,189,202), GREEN=Color.rgb(97,228,155), TEXT=Color.rgb(245,248,250);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final String[] actionKeys={"goal","assist","pass","shot","tackle","save_action","interception","dribble","foul","custom"};
    private final String[] langCodes={"fr","en","es","pt","it","de","ar","ja","zh","ko"};
    private final String[] langNames={"Français","English","Español","Português","Italiano","Deutsch","العربية","日本語","中文","한국어"};
    private LinearLayout root,body,eventList;
    private SeekBar seekBar; private TextView videoTime,videoStatus,lastAction; private Button playButton,playerChoice;
    private boolean seeking=false,liveMode=false; private int matchStep=0;
    private ScrollView scroll;
    private JSONObject data, activeMatch;
    private ExoPlayer video;
    private PlayerView playerView;
    private boolean videoReady=false;
    private TextView clock, updateText;
    private Spinner halfSpinner;
    private int screen=0, selectedPlayer=-1;
    private long videoPosition=0;
    private Transformer transformer;
    private ProgressDialog exportDialog;
    private File exportFile;
    private UpdateManager updater;
    private boolean directAutoChecked=false;
    private final Runnable ticker=new Runnable(){public void run(){
        if(clock!=null&&activeMatch!=null)clock.setText(format(elapsed(activeMatch)));
        if(videoReady&&video!=null&&seekBar!=null&&videoTime!=null&&!seeking){
            long pos=video.getCurrentPosition();seekBar.setProgress((int)Math.min(Integer.MAX_VALUE,pos));videoTime.setText(format(pos)+" / "+format(video.getDuration()));
            if(playButton!=null)playButton.setText(t(video.isPlaying()?"pause":"play_video"));
        }
        handler.postDelayed(this,250);
    }};
    @Override protected void attachBaseContext(Context base){
        String lang=base.getSharedPreferences("prefs",MODE_PRIVATE).getString("locale","fr");
        Locale locale=Locale.forLanguageTag(lang); Configuration c=new Configuration(base.getResources().getConfiguration());c.setLocale(locale);c.setLayoutDirection(locale);
        super.attachBaseContext(base.createConfigurationContext(c));
    }
    @Override protected void onCreate(Bundle state){super.onCreate(state);load();updater=new UpdateManager(this);show(0);handler.post(ticker);}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(transformer!=null){transformer.cancel();if(exportFile!=null)exportFile.delete();}if(exportDialog!=null)exportDialog.dismiss();captureVideo();releaseVideo();super.onDestroy();}
    @Override protected void onResume(){super.onResume();if(updater!=null&&BuildConfig.DIRECT&&prefs().getBoolean("auto_update",false)&&!directAutoChecked){directAutoChecked=true;checkUpdate(false);}}
    @Override protected void onPause(){super.onPause();captureVideo();if(video!=null)video.pause();}
    private android.content.SharedPreferences prefs(){return getSharedPreferences("prefs",MODE_PRIVATE);}
    private String t(String key){int id=getResources().getIdentifier(key,"string",getPackageName());if(id==0)id=getResources().getIdentifier(key,"string","com.sync30.tactyvo");return id==0?key:getString(id);}
    private int dp(float p){return (int)(p*getResources().getDisplayMetrics().density+.5f);}
    private void put(JSONObject obj,String key,Object value){try{obj.put(key,value);}catch(JSONException e){throw new IllegalStateException(e);}}
    private JSONArray arr(JSONObject obj,String key){JSONArray a=obj.optJSONArray(key);if(a==null){a=new JSONArray();put(obj,key,a);}return a;}
    private String uid(){return UUID.randomUUID().toString();}
    private void load(){try{data=new JSONObject(prefs().getString("store","{}"));}catch(Exception e){data=new JSONObject();}arr(data,"teams");arr(data,"matches");}
    private void save(){prefs().edit().putString("store",data.toString()).apply();}
    private JSONObject obj(JSONArray a,int i){return a.optJSONObject(i);}
    private JSONObject byId(JSONArray a,String id){for(int i=0;i<a.length();i++){JSONObject o=obj(a,i);if(o!=null&&o.optString("id").equals(id))return o;}return null;}
    private JSONObject team(JSONObject match){return byId(arr(data,"teams"),match.optString("team"));}
    private JSONArray roster(JSONObject m){JSONObject tm=team(m);return tm==null?new JSONArray():arr(tm,"players");}
    private String playerLabel(JSONObject p){return "#"+p.optString("number")+"  "+p.optString("name");}
    private String playerLabel(JSONArray p,String id){JSONObject o=byId(p,id);return MatchEventPolicy.TEAM.equals(id)?t("whole_team"):o==null?t("player"):playerLabel(o);}
    private void captureVideo(){if(video!=null&&videoReady&&activeMatch!=null){try{videoPosition=video.getCurrentPosition();put(activeMatch,"lastPos",videoPosition);save();}catch(Exception ignored){}}}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView label(String text,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(text);v.setTextColor(color);v.setTextSize(size);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private void add(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(5),0,dp(5));l.addView(v,p);}
    private void weight(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(3),dp(3),dp(3));l.addView(v,p);}
    private Button btn(String text,Runnable run,boolean primary){Button b=new Button(this);b.setText(text);b.setTextColor(primary?BG:TEXT);b.setTextSize(15);b.setAllCaps(false);b.setMinHeight(dp(48));b.setPadding(dp(9),dp(9),dp(9),dp(9));b.setBackground(bg(primary?GREEN:CARD,12));b.setOnClickListener(v->run.run());return b;}
    private LinearLayout panel(){LinearLayout p=column();p.setBackground(bg(CARD,16));p.setPadding(dp(15),dp(12),dp(15),dp(12));return p;}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private void show(int page){
        captureVideo();releaseVideo();clock=null;updateText=null;seekBar=null;videoTime=null;videoStatus=null;playButton=null;playerChoice=null;lastAction=null;eventList=null;seeking=false;screen=page;
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(4),dp(16),dp(4));root.setLayoutDirection(getResources().getConfiguration().getLayoutDirection());
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(16)+a.left,dp(4)+a.top,dp(16)+a.right,dp(4)+a.bottom);return insets;});
        LinearLayout brand=row();TextView logo=label("TACTYVO",25,GREEN,true);brand.addView(logo,new LinearLayout.LayoutParams(0,-2,1));brand.addView(label(t("offline"),11,MUTED,false));if(page!=4)add(root,brand);
        scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();body.setPadding(0,dp(6),0,dp(8));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(page!=4){LinearLayout nav=row();String[] labels={"matches","teams","stats_short","settings"};for(int i=0;i<labels.length;i++){final int index=i;Button b=btn(t(labels[i]),()->show(index),page==i);b.setTextSize(12);weight(nav,b);}root.addView(nav);}
        setContentView(root);root.requestApplyInsets();
        if(page==0)matches();else if(page==1)teams();else if(page==2)stats();else if(page==3)settings();else if(page==4&&activeMatch!=null)match();else show(0);
    }
    private void heading(String key){add(body,label(t(key),26,TEXT,true));}
    private void matches(){
        heading("matches");
        LinearLayout intro=panel();add(intro,label(t("home_hint"),16,TEXT,false));add(intro,btn("+  "+t("new_match"),this::newMatch,true));add(body,intro);
        JSONArray a=arr(data,"matches");
        for(int i=a.length()-1;i>=0;i--){
            JSONObject m=obj(a,i);JSONObject tm=team(m);LinearLayout card=panel();
            add(card,label((tm==null?"—":tm.optString("name"))+"  vs  "+m.optString("opponent"),19,TEXT,true));
            add(card,label(m.optString("date")+"  •  "+arr(m,"events").length()+" "+t("events"),13,MUTED,false));
            add(card,btn(t("open_match"),()->openMatch(m),true));add(body,card);
        }
    }
    private void openMatch(JSONObject m){
        activeMatch=m;selectedPlayer=-1;matchStep=roster(m).length()==0?0:1;liveMode=false;videoPosition=m.optLong("lastPos");show(4);
    }
    @Override public void onBackPressed(){if(screen!=0){show(0);}else super.onBackPressed();}

    private EditText input(String hint,int type){EditText e=new EditText(this);e.setHint(hint);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setInputType(type);e.setSingleLine(true);return e;}
    private void stringDialog(String title,String hint,String value,java.util.function.Consumer<String> saveAction){EditText e=input(hint,1);e.setText(value);LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,e);AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String s=e.getText().toString().trim();if(s.isEmpty()){e.setError(t("name"));return;}saveAction.accept(s);d.dismiss();}));d.show();}
    private void newTeam(){stringDialog(t("new_team"),t("team_name"),"",s->{JSONObject tm=new JSONObject();put(tm,"id",uid());put(tm,"name",s);put(tm,"players",new JSONArray());arr(data,"teams").put(tm);save();show(1);});}
    private void teams(){heading("teams");add(body,btn("+  "+t("new_team"),this::newTeam,true));JSONArray a=arr(data,"teams");if(a.length()==0)add(body,label(t("empty_teams"),16,MUTED,false));for(int i=0;i<a.length();i++){JSONObject tm=obj(a,i);LinearLayout p=panel();add(p,label(tm.optString("name"),22,TEXT,true));JSONArray players=arr(tm,"players");for(int k=0;k<players.length();k++){JSONObject player=obj(players,k);LinearLayout l=row();TextView n=label(playerLabel(player),16,TEXT,true);l.addView(n,new LinearLayout.LayoutParams(0,-2,1));l.addView(btn(t("edit"),()->playerDialog(tm,player),false));add(p,l);}add(p,btn("+  "+t("add_player"),()->playerDialog(tm,null),true));add(body,p);}}
    private void playerDialog(JSONObject tm,JSONObject existing){LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);EditText n=input(t("name"),1),number=input(t("number"),2);if(existing!=null){n.setText(existing.optString("name"));number.setText(existing.optString("number"));}add(l,n);add(l,number);AlertDialog d=new AlertDialog.Builder(this).setTitle(t("player")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String name=n.getText().toString().trim(),no=number.getText().toString().trim();if(name.isEmpty()||no.isEmpty()){n.setError(t("name"));return;}JSONObject p=existing==null?new JSONObject():existing;if(existing==null){put(p,"id",uid());arr(tm,"players").put(p);}put(p,"name",name);put(p,"number",no);save();d.dismiss();if(screen==4)show(4);else show(1);}));d.show();}
    private Spinner spinner(List<String> labels){Spinner sp=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);sp.setAdapter(a);sp.setMinimumHeight(dp(48));return sp;}
    private void newMatch(){
        JSONArray a=arr(data,"teams");List<String> names=new ArrayList<>();for(int i=0;i<a.length();i++)names.add(obj(a,i).optString("name"));
        names.add("+ "+t("new_team"));LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);
        Spinner sp=spinner(names);EditText teamName=input(t("team_name"),1),opp=input(t("opponent"),1);
        add(l,label(t("choose_team"),15,TEXT,true));add(l,sp);add(l,teamName);add(l,label(t("opponent"),15,TEXT,true));add(l,opp);
        teamName.setVisibility(a.length()==0?View.VISIBLE:View.GONE);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> v){}public void onItemSelected(AdapterView<?> v,View child,int pos,long id){teamName.setVisibility(pos==a.length()?View.VISIBLE:View.GONE);}});
        AlertDialog d=new AlertDialog.Builder(this).setTitle(t("new_match")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();
        d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{
            String o=opp.getText().toString().trim();if(o.isEmpty()){opp.setError(t("opponent"));return;}
            JSONObject tm;if(sp.getSelectedItemPosition()==a.length()){
                String n=teamName.getText().toString().trim();if(n.isEmpty()){teamName.setError(t("team_name"));return;}
                tm=new JSONObject();put(tm,"id",uid());put(tm,"name",n);put(tm,"players",new JSONArray());a.put(tm);
            }else tm=obj(a,sp.getSelectedItemPosition());
            JSONObject m=new JSONObject();put(m,"id",uid());put(m,"team",tm.optString("id"));put(m,"opponent",o);put(m,"date",new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date()));put(m,"half",1);put(m,"base",0);put(m,"running",0);put(m,"kick1",-1);put(m,"kick2",-1);put(m,"events",new JSONArray());arr(data,"matches").put(m);save();d.dismiss();openMatch(m);
        }));d.show();
    }

    private long elapsed(JSONObject m){long v=m.optLong("base"),r=m.optLong("running");return v+(r>0?Math.max(0,System.currentTimeMillis()-r):0);}
    private String format(long ms){long s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%02d:%02d",s/60,s%60);}
    private void switchClock(){if(activeMatch.optLong("running")>0){put(activeMatch,"base",elapsed(activeMatch));put(activeMatch,"running",0);}else put(activeMatch,"running",System.currentTimeMillis());save();}
    private void goStep(int step){matchStep=step;show(4);}
    private void match(){
        JSONObject m=activeMatch;JSONObject tm=team(m);
        LinearLayout head=row();head.addView(btn("‹ "+t("back"),()->show(0),false));TextView matchLabel=label((tm==null?"—":tm.optString("name"))+" vs "+m.optString("opponent"),20,TEXT,true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(10),0,0,0);head.addView(matchLabel,lp);root.addView(head,0,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout steps=row();String[] stepKeys={"players","analyse","summary"};for(int i=0;i<3;i++){final int step=i;Button b=btn(t(stepKeys[i]),()->goStep(step),matchStep==i);b.setTextSize(14);weight(steps,b);}root.addView(steps,1,new LinearLayout.LayoutParams(-1,-2));
        if(matchStep==0){matchPlayers();return;}
        if(matchStep==2){matchSummary();return;}
        LinearLayout modes=row();weight(modes,btn(t("mode_video"),()->{liveMode=false;show(4);},!liveMode));weight(modes,btn(t("mode_live"),()->{liveMode=true;show(4);},liveMode));add(body,modes);
        
        if(liveMode)livePanel();else videoPanel();
        actionPanel();
        if(liveMode||!m.optString("video").isEmpty()){
            add(body,btn(t("summary")+"  ›",()->goStep(2),true));
            add(body,label(t("events"),18,TEXT,true));eventList=column();add(body,eventList);refreshEvents();
        }
    }
    private void matchPlayers(){
        add(body,label(t("players_hint"),16,MUTED,false));JSONObject tm=team(activeMatch);JSONArray players=roster(activeMatch);
        if(tm==null){add(body,btn(t("teams"),()->show(1),true));return;}
        for(int i=0;i<players.length();i++){
            JSONObject p=obj(players,i);LinearLayout card=panel();LinearLayout r=row();TextView name=label(playerLabel(p),18,TEXT,true);r.addView(name,new LinearLayout.LayoutParams(0,-2,1));r.addView(btn(t("edit"),()->playerDialog(tm,p),false));add(card,r);add(body,card);
        }
        add(body,btn("+  "+t("add_player"),()->playerDialog(tm,null),true));
        add(body,btn(t("continue_analysis")+"  ›",()->goStep(1),true));
    }
    private void halfSelector(LinearLayout parent,Button cb){
        LinearLayout r=row();Button h1=btn(t("half")+" 1",()->chooseHalf(1),activeMatch.optInt("half",1)==1);
        Button h2=btn(t("half")+" 2",()->chooseHalf(2),activeMatch.optInt("half",1)==2);weight(r,h1);weight(r,h2);add(parent,r);
    }
    private void chooseHalf(int h){
        if(activeMatch.optInt("half",1)==h)return;
        put(activeMatch,"half",h);put(activeMatch,"base",0);put(activeMatch,"running",0);save();show(4);
    }
    private void livePanel(){
        LinearLayout timer=panel();add(timer,label(t("live_hint"),14,MUTED,false));add(timer,label(t("match_clock"),16,TEXT,true));
        clock=label(format(elapsed(activeMatch)),44,GREEN,true);clock.setGravity(Gravity.CENTER);add(timer,clock);halfSelector(timer,null);
        Button cb=btn(activeMatch.optLong("running")>0?t("pause"):t("start"),()->{},true);cb.setOnClickListener(v->{switchClock();cb.setText(t(activeMatch.optLong("running")>0?"pause":"resume"));});add(timer,cb);add(body,timer);
    }
    private void videoPanel(){
        JSONObject m=activeMatch;LinearLayout p=panel();
        if(m.optString("video").isEmpty()){
            add(p,label(t("video_hint"),15,TEXT,false));add(p,btn(t("import_video"),this::importVideo,true));add(body,p);return;
        }
        playerView=(PlayerView)getLayoutInflater().inflate(R.layout.match_player,p,false);
        int height=Math.max(dp(160),Math.min(dp(245),(getResources().getDisplayMetrics().widthPixels-dp(64))*9/16));
        p.addView(playerView,new LinearLayout.LayoutParams(-1,height));
        videoStatus=label(t("video_loading"),13,MUTED,false);add(p,videoStatus);
        seekBar=new SeekBar(this);seekBar.setEnabled(false);add(p,seekBar);
        LinearLayout position=row();videoTime=label("00:00 / 00:00",14,TEXT,true);position.addView(videoTime,new LinearLayout.LayoutParams(0,-2,1));Button replace=btn(t("replace_video"),this::importVideo,false);replace.setTextSize(12);position.addView(replace);add(p,position);
        LinearLayout controls=row();Button back=btn("−5 s",()->seekBy(-5000),false);weight(controls,back);
        playButton=btn(t("play_video"),()->{if(!videoReady||video==null)return;if(video.isPlaying())video.pause();else video.play();},true);weight(controls,playButton);
        Button forward=btn("+5 s",()->seekBy(5000),false);weight(controls,forward);add(p,controls);
        playButton.setEnabled(false);back.setEnabled(false);forward.setEnabled(false);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){seeking=true;}public void onStopTrackingTouch(SeekBar s){if(videoReady&&video!=null)video.seekTo(s.getProgress());seeking=false;}
            public void onProgressChanged(SeekBar s,int progress,boolean user){if(user&&videoReady&&video!=null)videoTime.setText(format(progress)+" / "+format(video.getDuration()));}
        });
        try{
            ExoPlayer vv=new ExoPlayer.Builder(this).build();video=vv;playerView.setPlayer(vv);
            vv.addListener(new Player.Listener(){
                @Override public void onPlaybackStateChanged(int state){
                    if(video!=vv)return;
                    if(state==Player.STATE_READY||state==Player.STATE_ENDED){
                        long duration=vv.getDuration();videoReady=duration>0;
                        if(videoReady){put(m,"duration",duration);save();seekBar.setMax((int)Math.min(duration,Integer.MAX_VALUE));seekBar.setEnabled(true);playButton.setEnabled(true);back.setEnabled(true);forward.setEnabled(true);videoStatus.setVisibility(View.GONE);}
                    }else if(state==Player.STATE_BUFFERING&&!videoReady){videoStatus.setText(t("video_loading"));}
                }
                @Override public void onPlayerError(PlaybackException error){
                    if(video!=vv)return;videoReady=false;videoStatus.setVisibility(View.VISIBLE);videoStatus.setText(t("video_error"));seekBar.setEnabled(false);playButton.setEnabled(false);back.setEnabled(false);forward.setEnabled(false);
                }
            });
            vv.setMediaItem(MediaItem.fromUri(Uri.parse(m.optString("video"))),Math.max(0,m.optLong("lastPos",0)));vv.prepare();vv.setPlayWhenReady(false);
        }catch(Exception e){videoStatus.setText(t("video_error"));}
        add(body,p);
    }
    private void seekBy(long delta){if(videoReady&&video!=null)video.seekTo(Math.max(0,Math.min(video.getDuration()-1,video.getCurrentPosition()+delta)));}
    private void releaseVideo(){
        videoReady=false;seeking=false;
        if(playerView!=null){playerView.setPlayer(null);playerView=null;}
        if(video!=null){ExoPlayer previous=video;video=null;previous.release();}
        seekBar=null;videoTime=null;videoStatus=null;playButton=null;
    }
    private void actionPanel(){
        JSONArray players=roster(activeMatch);if(!liveMode&&activeMatch.optString("video").isEmpty())return;
        LinearLayout panel=panel();add(panel,label(t("select_player"),18,TEXT,true));
        if(selectedPlayer==-1&&players.length()==1)selectedPlayer=0;
        if(players.length()==0)selectedPlayer=-2;
        if(selectedPlayer>=players.length())selectedPlayer=-1;
        LinearLayout choiceRow=row();
        playerChoice=btn(selectedPlayer==-2?t("whole_team")+"  ▾":selectedPlayer<0?t("select_player")+"  ▾":playerLabel(obj(players,selectedPlayer))+"  ▾",()->choosePlayer(players),true);
        weight(choiceRow,playerChoice);
        if(team(activeMatch)!=null)choiceRow.addView(btn("+ "+t("player"),()->{matchStep=0;show(4);playerDialog(team(activeMatch),null);},false));add(panel,choiceRow);
        add(panel,label(t("tap_action"),15,MUTED,false));
        for(int i=0;i<actionKeys.length;i+=3){
            LinearLayout r=row();for(int k=i;k<Math.min(i+3,actionKeys.length);k++){String key=actionKeys[k];Button action=btn(t(key),()->recordAction(key),false);action.setBackground(bg(Color.rgb(38,63,78),10));action.setTextSize(13);weight(r,action);}
            for(int k=Math.min(i+3,actionKeys.length);k<i+3;k++)weight(r,new View(this));add(panel,r);
        }
        lastAction=label("",15,GREEN,true);add(panel,lastAction);updateLastAction();add(body,panel);
        if(!liveMode&&hasLiveEvents()){
            Button sync=btn(t("sync_live"),()->{
                if(!videoReady){toast(t("need_video"));return;}
                LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,label(t("sync_hint"),16,TEXT,false));
                Spinner half=spinner(Arrays.asList(t("half")+" 1",t("half")+" 2"));half.setSelection(activeMatch.optInt("half",1)-1);add(l,half);
                new AlertDialog.Builder(this).setTitle(t("sync_live")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("kickoff"),(d,w)->{
                    if(!videoReady)return;put(activeMatch,"kick"+(half.getSelectedItemPosition()+1),video.getCurrentPosition());save();refreshEvents();toast(t("sync_done"));
                }).show();
            },false);add(body,sync);
        }
    }
    private boolean hasLiveEvents(){JSONArray a=arr(activeMatch,"events");for(int i=0;i<a.length();i++)if(obj(a,i).optLong("video",-1)<0)return true;return false;}
    private void choosePlayer(JSONArray players){
        List<String> names=new ArrayList<>();names.add(t("whole_team"));for(int i=0;i<players.length();i++)names.add(playerLabel(obj(players,i)));
        new AlertDialog.Builder(this).setTitle(t("select_player")).setItems(names.toArray(new String[0]),(d,w)->{selectedPlayer=w==0?-2:w-1;if(playerChoice!=null)playerChoice.setText(names.get(w)+"  ▾");}).setNegativeButton(t("cancel"),null).show();
    }
    private void recordAction(String key){
        JSONArray players=roster(activeMatch);
        if(selectedPlayer==-1||selectedPlayer>=players.length()){choosePlayer(players);return;}
        if(!liveMode&&!videoReady){toast(t("video_loading"));return;}
        if(liveMode&&activeMatch.optLong("running")==0&&elapsed(activeMatch)==0){toast(t("start_clock_first"));return;}
        if(!liveMode)video.pause();
        if(key.equals("custom"))stringDialog(t("custom"),t("action"),"",s->tagAction(key,s));else tagAction(key,"");
    }
    private void tagAction(String key,String custom){
        JSONArray players=roster(activeMatch);if(selectedPlayer==-1||selectedPlayer>=players.length()||(!liveMode&&!videoReady))return;
        JSONObject e=new JSONObject();put(e,"id",uid());put(e,"player",selectedPlayer==-2?MatchEventPolicy.TEAM:obj(players,selectedPlayer).optString("id"));put(e,"action",key);put(e,"custom",custom);
        put(e,"half",activeMatch.optInt("half",1));long pos=liveMode?-1:video.getCurrentPosition();put(e,"video",pos);
        long kick=activeMatch.optLong("kick"+e.optInt("half"),-1);put(e,"time",MatchEventPolicy.matchTime(!liveMode,pos,kick,elapsed(activeMatch)));
        arr(activeMatch,"events").put(e);save();refreshEvents();updateLastAction();toast(t("done"));
    }
    private void updateLastAction(){
        if(lastAction==null)return;JSONArray a=arr(activeMatch,"events");if(a.length()==0){lastAction.setText(t("empty_events"));return;}
        JSONObject e=obj(a,a.length()-1);String player=playerLabel(roster(activeMatch),e.optString("player"));lastAction.setText(t("last_action")+" : "+player+" • "+eventName(e)+" • "+format(e.optLong("video",-1)>=0?e.optLong("video"):e.optLong("time")));
    }
    private void matchSummary(){
        add(body,label(t("summary_hint"),16,MUTED,false));JSONArray a=roster(activeMatch);
        if(a.length()==0)add(body,btn("+ "+t("add_player"),()->goStep(0),false));
        if(activeMatch.optString("video").isEmpty()){add(body,label(t("need_video"),16,TEXT,true));add(body,btn(t("import_video"),this::importVideo,true));}
        if(arr(activeMatch,"events").length()==0){add(body,label(t("no_actions_hint"),16,TEXT,true));add(body,btn(t("analyse"),()->goStep(1),true));}
        for(int i=-1;i<a.length();i++){
            JSONObject player=i<0?null:obj(a,i);String id=i<0?MatchEventPolicy.ALL:player.optString("id");int total=0,ready=0;JSONArray events=arr(activeMatch,"events");
            for(int j=0;j<events.length();j++){JSONObject e=obj(events,j);if(MatchEventPolicy.includes(id,e.optString("player"))){total++;if(eventVideo(e)>=0)ready++;}}
            LinearLayout p=panel();add(p,label(i<0?t("all_actions"):playerLabel(player),19,TEXT,true));add(p,label(total+" "+t("events")+" • "+ready+" "+t("ready_clips"),14,MUTED,false));
            if(ready>0&&!activeMatch.optString("video").isEmpty())add(p,btn(t("create_summary"),()->highlightDialog(id),true));add(body,p);
        }
        if(hasLiveEvents()&&!activeMatch.optString("video").isEmpty())add(body,btn(t("sync_live"),()->{liveMode=false;goStep(1);},false));
        add(body,label(t("events"),18,TEXT,true));eventList=column();add(body,eventList);refreshEvents();
        add(body,label(t("advanced_exports"),16,MUTED,true));LinearLayout exports=row();weight(exports,btn(t("export_csv"),()->exportData(false),false));weight(exports,btn(t("export_json"),()->exportData(true),false));add(body,exports);
    }

    private void importVideo(){
        String note=activeMatch.optString("video").isEmpty()?t("privacy_note")+"\n\n"+t("video_consent"):t("replace_warning");
        new AlertDialog.Builder(this).setMessage(note).setNegativeButton(t("cancel"),null).setPositiveButton(t("import_video"),(d,w)->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,41);
        }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(request==41&&result==RESULT_OK&&intent!=null&&intent.getData()!=null&&activeMatch!=null){
            Uri uri=intent.getData();try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){toast(t("error"));return;}
            captureVideo();releaseVideo();
            String previous=activeMatch.optString("video");
            if(!previous.isEmpty()&&!previous.equals(uri.toString())){
                JSONArray a=arr(activeMatch,"events");for(int j=0;j<a.length();j++)put(obj(a,j),"video",-1);
                put(activeMatch,"kick1",-1);put(activeMatch,"kick2",-1);
            }
            put(activeMatch,"video",uri.toString());put(activeMatch,"lastPos",0);put(activeMatch,"duration",0);save();liveMode=false;matchStep=1;show(4);
        }
    }

    private long eventVideo(JSONObject e){long p=e.optLong("video",-1);return p>=0?p:ClipPlanner.videoTime(e.optLong("time"),activeMatch.optLong("kick"+e.optInt("half",1),-1));}
    private String eventName(JSONObject e){return e.optString("action").equals("custom")?e.optString("custom"):t(e.optString("action"));}
    private void refreshEvents(){if(eventList==null)return;eventList.removeAllViews();JSONArray a=arr(activeMatch,"events");JSONArray r=roster(activeMatch);if(a.length()==0)add(eventList,label(t("empty_events"),14,MUTED,false));for(int i=a.length()-1;i>=0;i--){final int idx=i;JSONObject e=obj(a,i);LinearLayout p=panel();add(p,label(playerLabel(r,e.optString("player"))+"  •  "+eventName(e),16,TEXT,true));add(p,label(t("half")+" "+e.optInt("half")+"  ·  "+format(e.optLong("time"))+(eventVideo(e)>=0?"  /  "+format(eventVideo(e)):""),13,MUTED,false));LinearLayout row=row();if(eventVideo(e)>=0)weight(row,btn(t("preview"),()->{long position=eventVideo(e);captureVideo();releaseVideo();put(activeMatch,"lastPos",position);save();liveMode=false;goStep(1);},false));weight(row,btn(t("edit"),()->editEvent(e),false));weight(row,btn(t("remove"),()->new AlertDialog.Builder(this).setMessage(t("confirm_delete")).setNegativeButton(t("cancel"),null).setPositiveButton(t("remove"),(d,w)->{a.remove(idx);save();if(matchStep==2)show(4);else{refreshEvents();updateLastAction();}}).show(),false));add(p,row);add(eventList,p);}}
    private void editEvent(JSONObject e){stringDialog(t("edit"),t("action"),eventName(e),s->{put(e,"action","custom");put(e,"custom",s);save();refreshEvents();updateLastAction();});}
    private void highlightDialog(String playerId){
        if(activeMatch.optString("video").isEmpty()){toast(t("need_video"));return;}
        EditText pre=input(t("before"),2),post=input(t("after"),2);pre.setText(""+prefs().getInt("pre",10));post.setText(""+prefs().getInt("post",5));
        LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,label(MatchEventPolicy.ALL.equals(playerId)?t("all_actions"):playerLabel(roster(activeMatch),playerId),18,TEXT,true));add(l,label(t("before"),14,MUTED,false));add(l,pre);add(l,label(t("after"),14,MUTED,false));add(l,post);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(t("highlights")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("generate"),null).create();
        d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{try{int b=Integer.parseInt(pre.getText().toString()),c=Integer.parseInt(post.getText().toString());if(b<0||c<0||b+c==0||b>120||c>120)throw new IllegalArgumentException();prefs().edit().putInt("pre",b).putInt("post",c).apply();d.dismiss();generate(playerId,b,c);}catch(Exception e){pre.setError(t("error"));}}));d.show();
    }

    private File output(String ext){File dir=new File(getFilesDir(),"exports");if(!dir.exists())dir.mkdirs();return new File(dir,"TACTYVO_"+System.currentTimeMillis()+"."+ext);}
    private void generate(String player,int before,int after){
        if(transformer!=null||activeMatch.optString("video").isEmpty())return;
        long duration=activeMatch.optLong("duration",0);
        if(duration<=0){android.media.MediaMetadataRetriever mmr=new android.media.MediaMetadataRetriever();try{mmr.setDataSource(this,Uri.parse(activeMatch.optString("video")));duration=Long.parseLong(mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));}catch(Exception ex){toast(t("video_error"));return;}finally{try{mmr.release();}catch(Exception ignored){}}}
        List<Long> moments=new ArrayList<>();JSONArray a=arr(activeMatch,"events");for(int i=0;i<a.length();i++){JSONObject e=obj(a,i);if(MatchEventPolicy.includes(player,e.optString("player")))moments.add(eventVideo(e));}
        List<ClipPlanner.Range> ranges=ClipPlanner.plan(moments,before*1000L,after*1000L,duration);if(ranges.isEmpty()){toast(t("no_clips"));return;}
        List<EditedMediaItem> items=new ArrayList<>();Uri uri=Uri.parse(activeMatch.optString("video"));for(ClipPlanner.Range r:ranges){MediaItem item=new MediaItem.Builder().setUri(uri).setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(r.start).setEndPositionMs(r.end).build()).build();items.add(new EditedMediaItem.Builder(item).build());}
        try{if(video!=null)video.pause();exportFile=output("mp4");final File result=exportFile;exportDialog=new ProgressDialog(this);exportDialog.setTitle(t("highlights"));exportDialog.setMessage(t("working"));exportDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);exportDialog.setMax(100);exportDialog.setCancelable(false);exportDialog.setButton(-2,t("cancel"),(d,w)->{if(transformer!=null){transformer.cancel();transformer=null;}result.delete();exportDialog=null;exportFile=null;});
            transformer=new Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){@Override public void onCompleted(Composition c,ExportResult r){finishExport();if(result.isFile()&&result.length()>0)offerFile(result,"video/mp4");else toast(t("error"));}@Override public void onError(Composition c,ExportResult r,ExportException e){finishExport();result.delete();new AlertDialog.Builder(MainActivity.this).setTitle(t("error")).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}}).build();
            Composition composition=new Composition.Builder(new EditedMediaItemSequence.Builder(items).build()).build();exportDialog.show();transformer.start(composition,result.getAbsolutePath());ProgressHolder holder=new ProgressHolder();handler.post(new Runnable(){public void run(){if(transformer==null||exportDialog==null)return;if(transformer.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE)exportDialog.setProgress(holder.progress);handler.postDelayed(this,300);}});
        }catch(Exception e){if(transformer!=null)transformer.cancel();File failed=exportFile;finishExport();if(failed!=null)failed.delete();toast(t("error"));}
    }
    private void finishExport(){transformer=null;if(exportDialog!=null){exportDialog.dismiss();exportDialog=null;}exportFile=null;}
    private void offerFile(File f,String mime){Uri uri=FileProvider.getUriForFile(this,getPackageName()+".files",f);AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(t("done")).setMessage(f.getName()).setPositiveButton(t("share"),(d,w)->share(uri,mime)).setNegativeButton(t("cancel"),null);if(mime.equals("video/mp4"))b.setNeutralButton(t("preview"),(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){toast(t("error"));}});b.show();}
    private void share(Uri uri,String mime){Intent i=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("TACTYVO",uri));startActivity(Intent.createChooser(i,t("share")));}
    private String csv(String s){return "\""+s.replace("\"","\"\"")+"\"";}
    private void exportData(boolean json){try{File out=output(json?"json":"csv");String contents;if(json)contents=activeMatch.toString(2);else{StringBuilder c=new StringBuilder("player,action,half,match_ms,video_ms\n");JSONArray a=arr(activeMatch,"events");JSONArray players=roster(activeMatch);for(int i=0;i<a.length();i++){JSONObject e=obj(a,i);c.append(csv(playerLabel(players,e.optString("player")))).append(',').append(csv(eventName(e))).append(',').append(e.optInt("half")).append(',').append(e.optLong("time")).append(',').append(eventVideo(e)).append('\n');}contents=c.toString();}try(FileOutputStream s=new FileOutputStream(out)){s.write(contents.getBytes(java.nio.charset.StandardCharsets.UTF_8));}offerFile(out,json?"application/json":"text/csv");}catch(Exception e){toast(t("error"));}}
    private void stats(){heading("stats");JSONArray matches=arr(data,"matches"),teams=arr(data,"teams");int total=0;for(int i=0;i<matches.length();i++)total+=arr(obj(matches,i),"events").length();LinearLayout summary=panel();add(summary,label(matches.length()+"  "+t("matches"),24,GREEN,true));add(summary,label(total+"  "+t("events"),19,TEXT,true));add(body,summary);showSavedExports();for(int i=0;i<teams.length();i++){JSONObject tm=obj(teams,i);LinearLayout card=panel();add(card,label(tm.optString("name"),19,TEXT,true));JSONArray p=arr(tm,"players");for(int j=0;j<p.length();j++){JSONObject player=obj(p,j);Map<String,Integer> counts=new LinkedHashMap<>();int n=0;for(int k=0;k<matches.length();k++){JSONArray e=arr(obj(matches,k),"events");for(int q=0;q<e.length();q++){JSONObject ev=obj(e,q);if(ev.optString("player").equals(player.optString("id"))){counts.merge(eventName(ev),1,Integer::sum);n++;}}}add(card,label(playerLabel(player)+"  •  "+n,17,TEXT,true));StringBuilder text=new StringBuilder();for(Map.Entry<String,Integer> en:counts.entrySet())text.append(en.getKey()).append(" ").append(en.getValue()).append("   ");if(text.length()>0)add(card,label(text.toString(),13,MUTED,false));}add(body,card);}}
    private void showSavedExports(){File dir=new File(getFilesDir(),"exports");File[] files=dir.listFiles();if(files==null||files.length==0)return;Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());LinearLayout p=panel();add(p,label(t("highlights"),18,TEXT,true));for(File f:files){if(f.length()<=0)continue;String mime=f.getName().endsWith(".mp4")?"video/mp4":f.getName().endsWith(".json")?"application/json":"text/csv";LinearLayout row=row();TextView name=label(f.getName(),12,TEXT,false);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));row.addView(btn(t("preview"),()->offerFile(f,mime),false));row.addView(btn(t("remove"),()->new AlertDialog.Builder(this).setMessage(t("confirm_delete")).setNegativeButton(t("cancel"),null).setPositiveButton(t("remove"),(d,w)->{if(f.delete())show(2);else toast(t("error"));}).show(),false));add(p,row);}add(body,p);}
    private void settings(){heading("settings");LinearLayout p=panel();add(p,label(t("language"),18,TEXT,true));Spinner langs=spinner(Arrays.asList(langNames));int li=Arrays.asList(langCodes).indexOf(prefs().getString("locale","fr"));langs.setSelection(Math.max(0,li));add(p,langs);add(p,btn(t("save"),()->{prefs().edit().putString("locale",langCodes[langs.getSelectedItemPosition()]).apply();recreate();},true));add(body,p);LinearLayout u=panel();add(u,label(t("version")+" "+BuildConfig.VERSION_NAME,17,TEXT,true));if(BuildConfig.DIRECT){Switch sw=new Switch(this);sw.setText(t("update"));sw.setChecked(prefs().getBoolean("auto_update",false));sw.setOnCheckedChangeListener((b,on)->{prefs().edit().putBoolean("auto_update",on).apply();if(on)checkUpdate(false);});add(u,sw);updateText=label("",15,MUTED,false);add(u,updateText);add(u,btn(t("check_update"),()->checkUpdate(true),true));}else add(u,label(t("play_store"),15,MUTED,false));add(body,u);LinearLayout v=panel();add(v,label(t("privacy"),18,TEXT,true));add(v,label(t("privacy_note"),15,MUTED,false));add(v,label("Sync 30 Numérique",14,GREEN,true));add(v,label(t("season"),14,MUTED,false));add(body,v);}
    private void checkUpdate(boolean explicit){if(!BuildConfig.DIRECT)return;if(updateText!=null)updateText.setText(t("working"));updater.check((status,info)->{if(isFinishing()||isDestroyed())return;String text=t(status)+(info==null?"":" • "+info.version);if(updateText!=null)updateText.setText(text);if(info!=null)new AlertDialog.Builder(this).setTitle(t("update_available")).setMessage(info.version).setNegativeButton(t("cancel"),null).setPositiveButton(t("download_update"),(d,w)->updater.download(info)).show();else if(explicit&&updateText==null)toast(text);});}
}
