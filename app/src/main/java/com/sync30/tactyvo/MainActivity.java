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
    private LinearLayout root,body,eventList,matchTop;
    private JSONObject data, activeMatch;
    private ExoPlayer video;
    private PlayerView playerView;
    private boolean videoReady=false, videoMode=true, seeking=false;
    private TextView clock, updateText, videoStatus, videoTime, eventStatus;
    private SeekBar videoSeek;
    private Button playVideo, exportHighlights;
    private ScrollView pageScroll;
    private Spinner playerSpinner,halfSpinner;
    private int screen=0, selectedPlayer=0;
    private long videoPosition=0;
    private Transformer transformer;
    private ProgressDialog exportDialog;
    private File exportFile;
    private UpdateManager updater;
    private boolean directAutoChecked=false;
    private final Runnable ticker=new Runnable(){public void run(){if(clock!=null&&activeMatch!=null)clock.setText(format(elapsed(activeMatch)));updateVideoControls();handler.postDelayed(this,250);}};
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
    private String t(String key){int id=getResources().getIdentifier(key,"string",getPackageName());return id==0?key:getString(id);}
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
    private Button btn(String text,Runnable run,boolean primary){Button b=new Button(this);b.setText(text);b.setTextColor(primary?BG:TEXT);b.setTextSize(13);b.setAllCaps(false);b.setMinHeight(dp(48));b.setPadding(dp(9),dp(9),dp(9),dp(9));b.setBackground(bg(primary?GREEN:CARD,12));b.setOnClickListener(v->run.run());return b;}
    private LinearLayout panel(){LinearLayout p=column();p.setBackground(bg(CARD,16));p.setPadding(dp(15),dp(12),dp(15),dp(12));return p;}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private void show(int page){
        captureVideo();releaseVideo();clock=null;updateText=null;eventStatus=null;screen=page;
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(4),dp(16),dp(4));root.setLayoutDirection(getResources().getConfiguration().getLayoutDirection());
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(16)+a.left,dp(4)+a.top,dp(16)+a.right,dp(4)+a.bottom);return insets;});
        LinearLayout brand=row();TextView logo=label("TACTYVO",25,GREEN,true);brand.addView(logo,new LinearLayout.LayoutParams(0,-2,1));brand.addView(label(t("offline"),11,MUTED,false));if(page!=4)add(root,brand);
        ScrollView scroll=new ScrollView(this);pageScroll=scroll;scroll.setFillViewport(true);body=column();body.setPadding(0,dp(6),0,dp(8));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=row();String[] labels={"matches","teams","stats","settings"};for(int i=0;i<labels.length;i++){final int index=i;Button tab=btn(t(labels[i]),()->show(index),page==i);tab.setTextSize(12);tab.setPadding(dp(3),dp(6),dp(3),dp(6));weight(nav,tab);}if(page!=4)root.addView(nav);
        setContentView(root);root.requestApplyInsets();
        if(page==0)matches();else if(page==1)teams();else if(page==2)stats();else if(page==3)settings();else if(page==4&&activeMatch!=null)match();else show(0);
    }
    private void heading(String key){add(body,label(t(key),26,TEXT,true));}
    private void matches(){heading("matches");add(body,btn("+  "+t("new_match"),this::newMatch,true));JSONArray a=arr(data,"matches");if(a.length()==0)add(body,label(t("empty_matches"),16,MUTED,false));for(int i=a.length()-1;i>=0;i--){JSONObject m=obj(a,i);JSONObject tm=team(m);LinearLayout card=panel();add(card,label((tm==null?"—":tm.optString("name"))+"  vs  "+m.optString("opponent"),19,TEXT,true));add(card,label(m.optString("date")+"  •  "+arr(m,"events").length()+" "+t("events"),13,MUTED,false));add(card,btn(t("events")+"  /  "+t("highlights"),()->{activeMatch=m;selectedPlayer=0;videoMode=!m.optString("video").isEmpty()||m.optLong("running")==0;videoPosition=m.optLong("lastPos");show(4);},true));add(body,card);}}
    private EditText input(String hint,int type){EditText e=new EditText(this);e.setHint(hint);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setInputType(type);e.setSingleLine(true);return e;}
    private void stringDialog(String title,String hint,String value,java.util.function.Consumer<String> saveAction){EditText e=input(hint,1);e.setText(value);LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,e);AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String s=e.getText().toString().trim();if(s.isEmpty()){e.setError(t("name"));return;}saveAction.accept(s);d.dismiss();}));d.show();}
    private void newTeam(){stringDialog(t("new_team"),t("team_name"),"",s->{JSONObject tm=new JSONObject();put(tm,"id",uid());put(tm,"name",s);put(tm,"players",new JSONArray());arr(data,"teams").put(tm);save();show(1);});}
    private void teams(){heading("teams");add(body,btn("+  "+t("new_team"),this::newTeam,true));JSONArray a=arr(data,"teams");if(a.length()==0)add(body,label(t("empty_teams"),16,MUTED,false));for(int i=0;i<a.length();i++){JSONObject tm=obj(a,i);LinearLayout p=panel();add(p,label(tm.optString("name"),22,TEXT,true));JSONArray players=arr(tm,"players");for(int k=0;k<players.length();k++){JSONObject player=obj(players,k);LinearLayout l=row();TextView n=label(playerLabel(player),16,TEXT,true);l.addView(n,new LinearLayout.LayoutParams(0,-2,1));l.addView(btn(t("edit"),()->playerDialog(tm,player),false));add(p,l);}add(p,btn("+  "+t("add_player"),()->playerDialog(tm,null),true));add(body,p);}}
    private void playerDialog(JSONObject tm,JSONObject existing){playerDialog(tm,existing,false);}
    private void playerDialog(JSONObject tm,JSONObject existing,boolean inMatch){LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);EditText n=input(t("name"),1),number=input(t("number"),2);if(existing!=null){n.setText(existing.optString("name"));number.setText(existing.optString("number"));}add(l,n);add(l,number);AlertDialog d=new AlertDialog.Builder(this).setTitle(t("player")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String name=n.getText().toString().trim(),no=number.getText().toString().trim();if(name.isEmpty()||no.isEmpty()){n.setError(t("name"));return;}JSONObject p=existing==null?new JSONObject():existing;if(existing==null){put(p,"id",uid());arr(tm,"players").put(p);}put(p,"name",name);put(p,"number",no);save();d.dismiss();if(inMatch)refreshPlayerChoices(roster(activeMatch).length());else show(1);}));d.show();}
    private Spinner spinner(List<String> labels){Spinner sp=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);sp.setAdapter(a);sp.setMinimumHeight(dp(48));return sp;}
    private void newMatch(){JSONArray a=arr(data,"teams");if(a.length()==0){show(1);toast(t("empty_teams"));return;}List<String> names=new ArrayList<>();for(int i=0;i<a.length();i++)names.add(obj(a,i).optString("name"));LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);Spinner sp=spinner(names);EditText opp=input(t("opponent"),1);add(l,label(t("choose_team"),15,TEXT,true));add(l,sp);add(l,opp);AlertDialog d=new AlertDialog.Builder(this).setTitle(t("new_match")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String o=opp.getText().toString().trim();if(o.isEmpty()){opp.setError(t("opponent"));return;}JSONObject m=new JSONObject();put(m,"id",uid());put(m,"team",obj(a,sp.getSelectedItemPosition()).optString("id"));put(m,"opponent",o);put(m,"date",new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date()));put(m,"half",1);put(m,"base",0);put(m,"running",0);put(m,"kick1",-1);put(m,"kick2",-1);put(m,"events",new JSONArray());arr(data,"matches").put(m);save();activeMatch=m;videoPosition=0;selectedPlayer=0;videoMode=true;d.dismiss();show(4);}));d.show();}
    private long elapsed(JSONObject m){long v=m.optLong("base"),r=m.optLong("running");return v+(r>0?Math.max(0,System.currentTimeMillis()-r):0);}
    private String format(long ms){long s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%02d:%02d",s/60,s%60);}
    private void switchClock(){if(activeMatch.optLong("running")>0){put(activeMatch,"base",elapsed(activeMatch));put(activeMatch,"running",0);}else put(activeMatch,"running",System.currentTimeMillis());save();}
    private void match(){
        JSONObject m=activeMatch;JSONObject tm=team(m);
        LinearLayout header=row();
        header.addView(btn("‹ "+t("back"),()->show(0),false));
        TextView title=label((tm==null?"—":tm.optString("name"))+" vs "+m.optString("opponent"),20,TEXT,true);
        title.setPadding(dp(10),0,0,0);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));add(body,header);
        LinearLayout modes=row();
        weight(modes,btn(t("mode_video"),()->{if(!videoMode){videoMode=true;show(4);}},videoMode));
        weight(modes,btn(t("mode_live"),()->{if(videoMode){videoMode=false;show(4);}},!videoMode));
        add(body,modes);
        if(videoMode)showVideoPanel(m);else showClockPanel(m);
        add(body,label(t("tap_action"),18,TEXT,true));
        LinearLayout players=row();playerSpinner=spinner(Collections.singletonList(t("whole_team")));
        players.addView(playerSpinner,new LinearLayout.LayoutParams(0,dp(48),1));
        if(tm!=null)players.addView(btn("+ "+t("player"),()->playerDialog(tm,null,true),false));
        add(body,players);
        refreshPlayerChoices(selectedPlayer);
        LinearLayout actions=null;
        for(int i=0;i<actionKeys.length;i++){
            if(i%3==0){actions=row();add(body,actions);}
            final String key=actionKeys[i];
            weight(actions,btn(t(key),()->{
                if("custom".equals(key)){stringDialog(t("custom"),t("action"),"",name->tag(key,name));}
                else tag(key,"");
            },true));
        }
        // Keep the final row aligned, without an oversized custom-action button.
        if(actionKeys.length%3!=0)for(int j=actionKeys.length%3;j<3;j++)weight(actions,new View(this));
        eventStatus=label("",15,GREEN,true);eventStatus.setVisibility(View.GONE);add(body,eventStatus);
        if(videoMode){exportHighlights=btn(t("highlights")+" • MP4",this::highlightDialog,true);exportHighlights.setEnabled(false);add(body,exportHighlights);}
        add(body,label(t("events"),19,TEXT,true));eventList=column();add(body,eventList);refreshEvents();
        LinearLayout exports=row();
        weight(exports,btn(t("export_csv"),()->exportData(false),false));
        weight(exports,btn(t("export_json"),()->exportData(true),false));add(body,exports);
    }
    private void refreshPlayerChoices(int selection){
        JSONArray players=roster(activeMatch);List<String> names=new ArrayList<>();names.add(t("whole_team"));
        for(int i=0;i<players.length();i++)names.add(playerLabel(obj(players,i)));
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        playerSpinner.setAdapter(adapter);playerSpinner.setSelection(Math.max(0,Math.min(selection,names.size()-1)));
        selectedPlayer=playerSpinner.getSelectedItemPosition();
        playerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){selectedPlayer=position;}
        });
    }
    private void showClockPanel(JSONObject m){
        LinearLayout timer=panel();clock=label(format(elapsed(m)),38,GREEN,true);clock.setGravity(Gravity.CENTER);add(timer,clock);
        LinearLayout tr=row();halfSpinner=spinner(Arrays.asList(t("half")+" 1",t("half")+" 2"));halfSpinner.setSelection(Math.max(0,Math.min(1,m.optInt("half",1)-1)));
        halfSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){
                int h=pos+1;if(m.optInt("half",1)!=h){put(m,"half",h);put(m,"base",0);put(m,"running",0);save();}
            }
        });
        weight(tr,halfSpinner);
        Button cb=btn(m.optLong("running")>0?t("pause"):t("start"),()->{},true);
        cb.setOnClickListener(v->{switchClock();cb.setText(m.optLong("running")>0?t("pause"):t("resume"));});
        weight(tr,cb);add(timer,tr);add(body,timer);
    }
    private void showVideoPanel(JSONObject m){
        if(m.optString("video").isEmpty()){
            LinearLayout empty=panel();add(empty,label(t("video_intro"),15,MUTED,false));
            add(empty,btn(t("import_video"),this::importVideo,true));add(body,empty);return;
        }
        playerView=(PlayerView)getLayoutInflater().inflate(R.layout.match_player,body,false);
        body.addView(playerView,new LinearLayout.LayoutParams(-1,dp(225)));
        videoStatus=label(t("video_loading"),13,MUTED,false);add(body,videoStatus);
        LinearLayout position=row();videoTime=label("00:00 / 00:00",13,TEXT,true);
        position.addView(videoTime,new LinearLayout.LayoutParams(0,-2,1));
        position.addView(btn(t("replace_video"),this::importVideo,false));add(body,position);
        videoSeek=new SeekBar(this);videoSeek.setMax(1000);videoSeek.setEnabled(false);add(body,videoSeek);
        videoSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int progress,boolean user){
                if(user&&videoReady&&video!=null&&video.getDuration()>0){
                    long target=video.getDuration()*progress/1000;videoTime.setText(format(target)+" / "+format(video.getDuration()));
                }
            }
            public void onStartTrackingTouch(SeekBar bar){seeking=true;}
            public void onStopTrackingTouch(SeekBar bar){
                if(videoReady&&video!=null&&video.getDuration()>0)video.seekTo(video.getDuration()*bar.getProgress()/1000);
                seeking=false;
            }
        });
        LinearLayout controls=row();
        weight(controls,btn("−10 s",()->seekRelative(-10000),false));
        playVideo=btn(t("start"),()->{if(videoReady&&video!=null){if(video.isPlaying())video.pause();else video.play();}},true);
        playVideo.setEnabled(false);weight(controls,playVideo);
        weight(controls,btn("+10 s",()->seekRelative(10000),false));add(body,controls);
        LinearLayout sync=row();Spinner half=spinner(Arrays.asList(t("half")+" 1",t("half")+" 2"));
        half.setSelection(Math.max(0,Math.min(1,m.optInt("half",1)-1)));weight(sync,half);
        half.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){put(m,"half",pos+1);save();}
        });
        weight(sync,btn(t("kickoff_optional"),()->{if(videoReady&&video!=null){put(m,"kick"+m.optInt("half",1),video.getCurrentPosition());save();videoStatus.setText(t("sync_saved"));}},false));
        add(body,sync);
        try{
            ExoPlayer player=new ExoPlayer.Builder(this).build();video=player;playerView.setPlayer(player);
            player.addListener(new Player.Listener(){
                @Override public void onPlaybackStateChanged(int state){
                    if(video!=player)return;
                    if(state==Player.STATE_READY||state==Player.STATE_ENDED){videoReady=true;videoStatus.setText(t("video_ready"));videoSeek.setEnabled(true);playVideo.setEnabled(true);updateVideoControls();}
                    else if(state==Player.STATE_BUFFERING&&!videoReady)videoStatus.setText(t("video_loading"));
                }
                @Override public void onPlayerError(PlaybackException error){
                    if(video!=player)return;videoReady=false;videoStatus.setText(t("video_failed"));videoSeek.setEnabled(false);playVideo.setEnabled(false);if(exportHighlights!=null)exportHighlights.setEnabled(false);
                }
            });
            player.setMediaItem(MediaItem.fromUri(Uri.parse(m.optString("video"))),Math.max(0,m.optLong("lastPos",0)));
            player.prepare();player.setPlayWhenReady(false);
        }catch(Exception e){videoReady=false;videoStatus.setText(t("video_failed"));}
    }
    private void seekRelative(long delta){
        if(videoReady&&video!=null)video.seekTo(Math.max(0,Math.min(video.getDuration(),video.getCurrentPosition()+delta)));
    }
    private void updateVideoControls(){
        if(video==null||!videoReady||videoSeek==null||videoTime==null||playVideo==null)return;
        long duration=video.getDuration(),position=video.getCurrentPosition();
        if(duration>0&&!seeking){
            videoSeek.setProgress((int)Math.min(1000,Math.max(0,position*1000/duration)));
            videoTime.setText(format(position)+" / "+format(duration));
        }
        playVideo.setText(video.isPlaying()?t("pause"):t("start"));
        if(exportHighlights!=null)exportHighlights.setEnabled(hasVideoEvents());
    }
    private void releaseVideo(){
        videoReady=false;seeking=false;
        if(playerView!=null){playerView.setPlayer(null);playerView=null;}
        if(video!=null){ExoPlayer previous=video;video=null;previous.release();}
        videoSeek=null;videoTime=null;videoStatus=null;playVideo=null;exportHighlights=null;
    }
    private void importVideo(){new AlertDialog.Builder(this).setMessage(t("privacy_note")+"\n\n"+t("video_consent")).setNegativeButton(t("cancel"),null).setPositiveButton(t("import_video"),(d,w)->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,41);}).show();}
    @Override protected void onActivityResult(int request,int result,Intent intent){super.onActivityResult(request,result,intent);if(request==41&&result==RESULT_OK&&intent!=null&&intent.getData()!=null&&activeMatch!=null){Uri uri=intent.getData();try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){toast(t("error"));return;}put(activeMatch,"video",uri.toString());put(activeMatch,"lastPos",0);save();videoMode=true;releaseVideo();show(4);}}
    private void tag(String key,String custom){
        boolean atVideo=videoMode;
        if(atVideo&&!videoReady){toast(t("need_video"));return;}
        JSONArray players=roster(activeMatch);int selection=playerSpinner.getSelectedItemPosition();
        String id=selection>0&&selection<=players.length()?obj(players,selection-1).optString("id"):MatchEventPolicy.TEAM;
        selectedPlayer=Math.max(0,selection);
        JSONObject e=new JSONObject();put(e,"id",uid());put(e,"player",id);put(e,"action",key);put(e,"custom",custom);
        put(e,"half",activeMatch.optInt("half",1));long pos=atVideo?video.getCurrentPosition():-1;
        put(e,"video",pos);long kick=activeMatch.optLong("kick"+e.optInt("half"),-1);
        put(e,"time",MatchEventPolicy.matchTime(atVideo,pos,kick,elapsed(activeMatch)));
        arr(activeMatch,"events").put(e);save();refreshEvents();
        eventStatus.setText("✓ "+eventName(e)+" • "+format(e.optLong("time"))+" • "+t("action_saved"));eventStatus.setVisibility(View.VISIBLE);
        if(exportHighlights!=null)exportHighlights.setEnabled(videoReady&&hasVideoEvents());
    }
    private long eventVideo(JSONObject e){long p=e.optLong("video",-1);return p>=0?p:ClipPlanner.videoTime(e.optLong("time"),activeMatch.optLong("kick"+e.optInt("half",1),-1));}
    private boolean hasVideoEvents(){
        if(activeMatch==null)return false;
        JSONArray list=arr(activeMatch,"events");
        for(int i=0;i<list.length();i++)if(eventVideo(obj(list,i))>=0)return true;
        return false;
    }
    private String eventName(JSONObject e){return e.optString("action").equals("custom")?e.optString("custom"):t(e.optString("action"));}
    private void refreshEvents(){eventList.removeAllViews();JSONArray a=arr(activeMatch,"events");JSONArray r=roster(activeMatch);if(a.length()==0)add(eventList,label(t("empty_events"),14,MUTED,false));for(int i=a.length()-1;i>=0;i--){final int idx=i;JSONObject e=obj(a,i);LinearLayout p=panel();add(p,label(playerLabel(r,e.optString("player"))+"  •  "+eventName(e),16,TEXT,true));add(p,label(t("half")+" "+e.optInt("half")+"  ·  "+format(e.optLong("time"))+(eventVideo(e)>=0?"  /  "+format(eventVideo(e)):""),13,MUTED,false));LinearLayout row=row();if(videoMode&&eventVideo(e)>=0)weight(row,btn(t("preview"),()->{if(videoReady){video.seekTo(eventVideo(e));video.play();if(pageScroll!=null)pageScroll.smoothScrollTo(0,0);}else toast(t("need_video"));},false));weight(row,btn(t("edit"),()->editEvent(e),false));weight(row,btn(t("remove"),()->new AlertDialog.Builder(this).setMessage(t("confirm_delete")).setNegativeButton(t("cancel"),null).setPositiveButton(t("remove"),(d,w)->{a.remove(idx);save();refreshEvents();}).show(),false));add(p,row);add(eventList,p);}}
    private void editEvent(JSONObject e){stringDialog(t("edit"),t("action"),eventName(e),s->{put(e,"action","custom");put(e,"custom",s);save();refreshEvents();});}
    private void highlightDialog(){if(!videoReady){toast(t("need_video"));return;}JSONArray a=roster(activeMatch);List<String> names=new ArrayList<>();names.add(t("all_actions"));for(int i=0;i<a.length();i++)names.add(playerLabel(obj(a,i)));Spinner sp=spinner(names);sp.setSelection(Math.max(0,Math.min(selectedPlayer,a.length())));EditText pre=input(t("before"),2),post=input(t("after"),2);pre.setText(""+prefs().getInt("pre",10));post.setText(""+prefs().getInt("post",5));LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,sp);add(l,label(t("before"),14,MUTED,false));add(l,pre);add(l,label(t("after"),14,MUTED,false));add(l,post);AlertDialog d=new AlertDialog.Builder(this).setTitle(t("highlights")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("generate"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{try{int b=Integer.parseInt(pre.getText().toString()),c=Integer.parseInt(post.getText().toString());if(b<0||c<0||b+c==0||b>120||c>120)throw new IllegalArgumentException();prefs().edit().putInt("pre",b).putInt("post",c).apply();d.dismiss();int chosen=sp.getSelectedItemPosition();generate(chosen>0?obj(a,chosen-1).optString("id"):MatchEventPolicy.ALL,b,c);}catch(Exception e){pre.setError(t("error"));}}));d.show();}
    private File output(String ext){File dir=new File(getFilesDir(),"exports");if(!dir.exists())dir.mkdirs();return new File(dir,"TACTYVO_"+System.currentTimeMillis()+"."+ext);}
    private void generate(String player,int before,int after){
        if(transformer!=null||!videoReady)return;List<Long> moments=new ArrayList<>();JSONArray a=arr(activeMatch,"events");for(int i=0;i<a.length();i++){JSONObject e=obj(a,i);if(MatchEventPolicy.includes(player,e.optString("player")))moments.add(eventVideo(e));}
        List<ClipPlanner.Range> ranges=ClipPlanner.plan(moments,before*1000L,after*1000L,video.getDuration());if(ranges.isEmpty()){toast(t("no_clips"));return;}
        List<EditedMediaItem> items=new ArrayList<>();Uri uri=Uri.parse(activeMatch.optString("video"));for(ClipPlanner.Range r:ranges){MediaItem item=new MediaItem.Builder().setUri(uri).setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(r.start).setEndPositionMs(r.end).build()).build();items.add(new EditedMediaItem.Builder(item).build());}
        try{video.pause();exportFile=output("mp4");final File result=exportFile;exportDialog=new ProgressDialog(this);exportDialog.setTitle(t("highlights"));exportDialog.setMessage(t("working"));exportDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);exportDialog.setMax(100);exportDialog.setCancelable(false);exportDialog.setButton(-2,t("cancel"),(d,w)->{if(transformer!=null){transformer.cancel();transformer=null;}result.delete();exportDialog=null;exportFile=null;});
            transformer=new Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){@Override public void onCompleted(Composition c,ExportResult r){finishExport();if(result.isFile()&&result.length()>0)offerFile(result,"video/mp4");else toast(t("error"));}@Override public void onError(Composition c,ExportResult r,ExportException e){finishExport();result.delete();new AlertDialog.Builder(MainActivity.this).setTitle(t("error")).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}}).build();
            Composition composition=new Composition.Builder(new EditedMediaItemSequence.Builder(items).build()).build();exportDialog.show();transformer.start(composition,result.getAbsolutePath());ProgressHolder holder=new ProgressHolder();handler.post(new Runnable(){public void run(){if(transformer==null||exportDialog==null)return;if(transformer.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE)exportDialog.setProgress(holder.progress);handler.postDelayed(this,300);}});
        }catch(Exception e){if(transformer!=null)transformer.cancel();finishExport();if(exportFile!=null)exportFile.delete();toast(t("error"));}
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
