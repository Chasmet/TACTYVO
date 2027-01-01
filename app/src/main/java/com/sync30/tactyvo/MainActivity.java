package com.sync30.tactyvo;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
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
    private final int BG=Color.rgb(247,249,248), CARD=Color.WHITE, MUTED=Color.rgb(91,106,100), GREEN=Color.rgb(8,117,86), TEXT=Color.rgb(19,35,29), LINE=Color.rgb(223,232,226), SOFT=Color.rgb(231,241,235);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final String[] actionKeys={"goal","assist","pass","shot","tackle","save_action","interception","dribble","foul","custom"};
    private final String[] langCodes={"fr","en","es","pt","it","de","ar","ja","zh","ko"};
    private final String[] langNames={"Français","English","Español","Português","Italiano","Deutsch","العربية","日本語","中文","한국어"};
    private LinearLayout root,body,eventList;
    private SeekBar seekBar; private TextView videoTime,videoStatus,lastAction; private Button playButton,playerChoice,markButton,summaryButton,historyButton,undoButton;
    private Dialog markSheet;
    private ClipRangeView clipRangeView;
    private Button startClipButton,endClipButton,previewClipButton,exportClipButton;
    private TextView clipLength;
    private long clipStart=-1,clipEnd=-1;
    private boolean rangePinned=false,previewing=false;
    private JSONObject editClipTarget,pendingPreviewEvent;
    private String summaryFilter=MatchEventPolicy.ALL;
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
    private ProgressDialog exportDialog,saveDialog;
    private File exportFile,pendingDocument;
    private boolean publishingVideo=false;
    private UpdateManager updater;
    private boolean directAutoChecked=false;
    private final Runnable ticker=new Runnable(){public void run(){
        if(clock!=null&&activeMatch!=null)clock.setText(format(elapsed(activeMatch)));
        if(videoReady&&video!=null&&seekBar!=null&&videoTime!=null&&!seeking){
            long pos=video.getCurrentPosition();
            if(previewing&&pos>=clipEnd){video.pause();video.seekTo(clipEnd);previewing=false;pos=clipEnd;updateClipControls();}
            seekBar.setProgress((int)Math.min(Integer.MAX_VALUE,pos));videoTime.setText(format(pos)+" / "+format(video.getDuration()));
            if(clipRangeView!=null&&!rangePinned&&!previewing&&markSheet==null)automaticRange(pos);
            if(playButton!=null){playButton.setText(video.isPlaying()?"Ⅱ":"▶");playButton.setContentDescription(t(video.isPlaying()?"pause":"play_video"));}
        }
        handler.postDelayed(this,previewing?75:250);
    }};
    @Override protected void attachBaseContext(Context base){
        String lang=base.getSharedPreferences("prefs",MODE_PRIVATE).getString("locale","fr");
        Locale locale=Locale.forLanguageTag(lang); Configuration c=new Configuration(base.getResources().getConfiguration());c.setLocale(locale);c.setLayoutDirection(locale);
        super.attachBaseContext(base.createConfigurationContext(c));
    }
    @Override protected void onCreate(Bundle state){super.onCreate(state);load();if(state!=null){String pending=state.getString("pendingExport");if(pending!=null)pendingDocument=new File(new File(getFilesDir(),"exports"),new File(pending).getName());}updater=new UpdateManager(this);show(0);handler.post(ticker);}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(pendingDocument!=null)out.putString("pendingExport",pendingDocument.getName());}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(transformer!=null){transformer.cancel();if(exportFile!=null)exportFile.delete();}if(exportDialog!=null)exportDialog.dismiss();if(saveDialog!=null)saveDialog.dismiss();if(markSheet!=null){markSheet.setOnDismissListener(null);markSheet.dismiss();}captureVideo();releaseVideo();super.onDestroy();}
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
    private GradientDrawable outlined(int color,int radius,int border){GradientDrawable d=bg(color,radius);d.setStroke(dp(1),border);return d;}
    private Button btn(String text,Runnable run,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setTextColor(primary?Color.WHITE:TEXT);b.setTextSize(15);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(13),dp(8),dp(13),dp(8));b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary?0x33FFFFFF:0x16087556),primary?bg(GREEN,13):outlined(CARD,13,LINE),null));
        b.setOnClickListener(v->run.run());return b;
    }
    private Button iconBtn(String symbol,String description,Runnable run){
        Button b=btn(symbol,run,false);b.setTextSize(23);b.setContentDescription(description);b.setPadding(dp(10),0,dp(10),0);b.setMinHeight(dp(44));b.setMinimumHeight(dp(44));return b;
    }
    private LinearLayout panel(){LinearLayout p=column();p.setBackground(outlined(CARD,16,LINE));p.setPadding(dp(15),dp(13),dp(15),dp(13));return p;}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private void enabled(Button b,boolean enable){if(b!=null){b.setEnabled(enable);b.setAlpha(enable?1f:.46f);}}
    private void show(int page){
        captureVideo();releaseVideo();clipRangeView=null;startClipButton=null;endClipButton=null;previewClipButton=null;exportClipButton=null;clipLength=null;clipStart=-1;clipEnd=-1;rangePinned=false;previewing=false;clock=null;updateText=null;seekBar=null;videoTime=null;videoStatus=null;playButton=null;playerChoice=null;lastAction=null;eventList=null;markButton=null;summaryButton=null;historyButton=null;undoButton=null;seeking=false;screen=page;
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(6),dp(16),dp(8));root.setLayoutDirection(getResources().getConfiguration().getLayoutDirection());
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(16)+a.left,dp(6)+a.top,dp(16)+a.right,dp(8)+a.bottom);return insets;});
        if(page==4&&activeMatch!=null&&matchStep==1){
            body=column();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);root.requestApplyInsets();editor();return;
        }
        LinearLayout head=row();
        if(page==0){
            TextView wordmark=label("TACTYVO",27,GREEN,true);head.addView(wordmark,new LinearLayout.LayoutParams(0,-2,1));
            Button more=iconBtn("⋯",t("more"),()->{});more.setOnClickListener(v->homeMenu(more));head.addView(more,new LinearLayout.LayoutParams(dp(48),dp(44)));
        }else{
            Button back=iconBtn("‹",t("back"),()->{if(page==4)goStep(1);else show(0);});head.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
            TextView title=label(page==4?matchTitle(activeMatch):"TACTYVO",20,TEXT,true);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(10),0,0,0);head.addView(title,lp);
        }
        add(root,head);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);body=column();body.setPadding(0,dp(8),0,dp(12));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);root.requestApplyInsets();
        if(page==0)matches();else if(page==1)teams();else if(page==2)stats();else if(page==3)settings();else if(page==4&&activeMatch!=null){if(matchStep==0)matchPlayers();else if(matchStep==2)matchSummary();else if(matchStep==3)matchHistory();else goStep(1);}else show(0);
    }
    private void homeMenu(View anchor){
        PopupMenu menu=new PopupMenu(this,anchor);menu.getMenu().add(0,1,0,t("mode_live"));menu.getMenu().add(0,2,1,t("teams"));menu.getMenu().add(0,3,2,t("stats"));menu.getMenu().add(0,4,3,t("settings"));
        menu.setOnMenuItemClickListener(i->{switch(i.getItemId()){case 1:newMatch();break;case 2:show(1);break;case 3:show(2);break;case 4:show(3);break;}return true;});menu.show();
    }
    private String matchTitle(JSONObject m){
        String title=m.optString("title");if(!title.isEmpty())return title;
        JSONObject tm=team(m);String opponent=m.optString("opponent");return (tm==null?t("untitled_match"):tm.optString("name"))+(opponent.isEmpty()?"":" vs "+opponent);
    }

    private void heading(String key){add(body,label(t(key),26,TEXT,true));}
    private void matches(){
        add(body,label(t("mode_video"),30,TEXT,true));
        TextView sub=label(t("home_subtitle"),15,MUTED,false);sub.setLineSpacing(dp(2),1);add(body,sub);
        Button create=btn("+  "+t("import_match"),()->pickVideo(true),true);create.setTextSize(19);LinearLayout.LayoutParams giant=new LinearLayout.LayoutParams(-1,dp(66));giant.setMargins(0,dp(14),0,dp(24));body.addView(create,giant);
        add(body,label(t("recent_matches"),21,TEXT,true));JSONArray a=arr(data,"matches");
        if(a.length()==0)add(body,label(t("no_matches_yet"),15,MUTED,false));
        for(int i=a.length()-1;i>=0;i--){
            JSONObject m=obj(a,i);LinearLayout card=panel();LinearLayout entry=row();
            TextView icon=label(m.optString("video").isEmpty()?"◉":"▶",21,GREEN,true);icon.setGravity(Gravity.CENTER);icon.setBackground(bg(SOFT,13));entry.addView(icon,new LinearLayout.LayoutParams(dp(50),dp(50)));
            LinearLayout words=column();TextView title=label(matchTitle(m),17,TEXT,true);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);words.addView(title);
            TextView detail=label(m.optString("date")+"  ·  "+arr(m,"events").length()+" "+t("actions_short"),13,MUTED,false);words.addView(detail);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(12),0,dp(8),0);entry.addView(words,lp);entry.addView(label("›",24,MUTED,false));card.addView(entry);card.setContentDescription(t("open_match")+" : "+matchTitle(m));card.setOnClickListener(v->openMatch(m));add(body,card);
        }
    }
    private void openMatch(JSONObject m){
        captureVideo();releaseVideo();activeMatch=m;editClipTarget=null;pendingPreviewEvent=null;selectedPlayer=-2;matchStep=1;summaryFilter=MatchEventPolicy.ALL;liveMode=m.optString("video").isEmpty();videoPosition=m.optLong("lastPos");show(4);
    }
    @Override public void onBackPressed(){if(screen==4&&editClipTarget!=null){editClipTarget=null;goStep(3);}else if(screen==4&&matchStep!=1)goStep(1);else if(screen!=0)show(0);else super.onBackPressed();}

    private EditText input(String hint,int type){EditText e=new EditText(this);e.setHint(hint);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setInputType(type);e.setSingleLine(true);return e;}
    private void stringDialog(String title,String hint,String value,java.util.function.Consumer<String> saveAction){EditText e=input(hint,1);e.setText(value);LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,e);AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String s=e.getText().toString().trim();if(s.isEmpty()){e.setError(t("name"));return;}saveAction.accept(s);d.dismiss();}));d.show();}
    private void newTeam(){stringDialog(t("new_team"),t("team_name"),"",s->{JSONObject tm=new JSONObject();put(tm,"id",uid());put(tm,"name",s);put(tm,"players",new JSONArray());arr(data,"teams").put(tm);save();show(1);});}
    private void teams(){heading("teams");add(body,btn("+  "+t("new_team"),this::newTeam,true));JSONArray a=arr(data,"teams");if(a.length()==0)add(body,label(t("empty_teams"),16,MUTED,false));for(int i=0;i<a.length();i++){JSONObject tm=obj(a,i);LinearLayout p=panel();add(p,label(tm.optString("name"),22,TEXT,true));JSONArray players=arr(tm,"players");for(int k=0;k<players.length();k++){JSONObject player=obj(players,k);LinearLayout l=row();TextView n=label(playerLabel(player),16,TEXT,true);l.addView(n,new LinearLayout.LayoutParams(0,-2,1));l.addView(btn(t("edit"),()->playerDialog(tm,player),false));add(p,l);}add(p,btn("+  "+t("add_player"),()->playerDialog(tm,null),true));add(body,p);}}
    private void playerDialog(JSONObject tm,JSONObject existing){LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);EditText n=input(t("optional_name"),1),number=input(t("number"),2);if(existing!=null){n.setText(existing.optString("name"));number.setText(existing.optString("number"));}add(l,n);add(l,number);AlertDialog d=new AlertDialog.Builder(this).setTitle(t("player")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String name=n.getText().toString().trim(),no=number.getText().toString().trim();if(no.isEmpty()){number.setError(t("number"));return;}JSONObject p=existing==null?new JSONObject():existing;if(existing==null){put(p,"id",uid());arr(tm,"players").put(p);}put(p,"name",name);put(p,"number",no);save();d.dismiss();if(screen==4)show(4);else show(1);}));d.show();}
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
    private void goStep(int step){if(step!=1){editClipTarget=null;pendingPreviewEvent=null;}matchStep=step;show(4);}
    private void editor(){
        LinearLayout head=row();Button back=iconBtn("‹",t("back"),()->{if(editClipTarget!=null){editClipTarget=null;goStep(3);}else show(0);});head.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout name=column();TextView title=label(matchTitle(activeMatch),20,TEXT,true);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);name.addView(title);
        TextView mode=label(t(liveMode?"mode_live":"mode_video"),12,MUTED,false);name.addView(mode);
        LinearLayout.LayoutParams nl=new LinearLayout.LayoutParams(0,-2,1);nl.setMargins(dp(10),0,dp(6),0);head.addView(name,nl);
        Button more=iconBtn("⋯",t("more"),()->{});more.setOnClickListener(v->editorMenu(more));head.addView(more,new LinearLayout.LayoutParams(dp(44),dp(44)));if(editClipTarget!=null)more.setVisibility(View.INVISIBLE);
        add(body,head);
        if(liveMode)livePanel();else{videoPanel();if(!activeMatch.optString("video").isEmpty())rangePanel();}
        LinearLayout feedback=row();lastAction=label("",13,MUTED,false);lastAction.setMaxLines(1);lastAction.setEllipsize(TextUtils.TruncateAt.END);feedback.addView(lastAction,new LinearLayout.LayoutParams(0,-2,1));
        undoButton=btn(t("undo"),()->undoLast(),false);undoButton.setTextSize(12);undoButton.setMinimumHeight(dp(38));undoButton.setMinHeight(dp(38));feedback.addView(undoButton);add(body,feedback);
        markButton=btn(t(editClipTarget!=null?"save":liveMode?"mark_action":"save_clip"),()->{if(editClipTarget!=null)saveEditedClip();else openMarkSheet();},true);markButton.setTextSize(18);
        if(!liveMode&&!activeMatch.optString("video").isEmpty()){
            LinearLayout actions=row();
            markButton=btn(t(editClipTarget!=null?"save":"save_clip"),()->{if(editClipTarget!=null)saveEditedClip();else openMarkSheet();},false);
            markButton.setTextSize(14);markButton.setPadding(dp(6),dp(4),dp(6),dp(4));
            exportClipButton=btn(t("export_mp4"),this::exportSelectedClip,true);exportClipButton.setTextSize(16);exportClipButton.setPadding(dp(6),dp(4),dp(6),dp(4));
            LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(56),1.15f);left.setMarginEnd(dp(6));actions.addView(markButton,left);
            actions.addView(exportClipButton,new LinearLayout.LayoutParams(0,dp(56),1f));body.addView(actions);
            enabled(exportClipButton,videoReady&&clipEnd>clipStart);
        }else body.addView(markButton,new LinearLayout.LayoutParams(-1,dp(56)));
        LinearLayout foot=row();historyButton=btn(t("actions_short"),()->{editClipTarget=null;goStep(3);},false);weight(foot,historyButton);
        summaryButton=btn(t("summary")+"  ›",()->goStep(2),false);weight(foot,summaryButton);add(body,foot);
        updateLastAction();enabled(markButton,liveMode||videoReady);
    }
    private void editorMenu(View anchor){
        PopupMenu menu=new PopupMenu(this,anchor);menu.getMenu().add(0,1,0,t("rename_match"));menu.getMenu().add(0,2,1,t("players"));menu.getMenu().add(0,3,2,t(liveMode?"mode_video":"mode_live"));menu.getMenu().add(0,4,3,t(activeMatch.optString("video").isEmpty()?"import_video":"replace_video"));
        if(!liveMode&&hasLiveEvents())menu.getMenu().add(0,5,4,t("sync_live"));
        menu.getMenu().add(0,6,5,t("export_csv"));menu.getMenu().add(0,7,6,t("export_json"));
        menu.setOnMenuItemClickListener(i->{switch(i.getItemId()){
            case 1:stringDialog(t("rename_match"),t("name"),matchTitle(activeMatch),name->{put(activeMatch,"title",name);save();show(4);});break;
            case 2:goStep(0);break;
            case 3:liveMode=!liveMode;show(4);break;
            case 4:importVideo();break;
            case 5:syncDialog();break;
            case 6:exportData(false);break;
            case 7:exportData(true);break;
        }return true;});menu.show();
    }
    private void undoLast(){
        JSONArray a=arr(activeMatch,"events");if(a.length()==0)return;
        a.remove(a.length()-1);save();updateLastAction();
    }

    private void matchPlayers(){
        heading("players");JSONObject tm=team(activeMatch);JSONArray players=roster(activeMatch);
        if(tm==null){add(body,btn(t("teams"),()->show(1),true));return;}
        for(int i=0;i<players.length();i++){
            JSONObject p=obj(players,i);LinearLayout card=panel();LinearLayout r=row();TextView name=label(playerLabel(p),18,TEXT,true);r.addView(name,new LinearLayout.LayoutParams(0,-2,1));r.addView(btn(t("edit"),()->playerDialog(tm,p),false));add(card,r);add(body,card);
        }
        add(body,btn("+  "+t("add_player"),()->playerDialog(tm,null),true));
        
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
        LinearLayout timer=panel();timer.setGravity(Gravity.CENTER);body.addView(timer,new LinearLayout.LayoutParams(-1,0,1));
        add(timer,label(t("match_clock"),18,MUTED,true));clock=label(format(elapsed(activeMatch)),58,GREEN,true);clock.setGravity(Gravity.CENTER);add(timer,clock);halfSelector(timer,null);
        Button cb=btn(activeMatch.optLong("running")>0?t("pause"):t("start"),()->{},true);cb.setOnClickListener(v->{switchClock();cb.setText(t(activeMatch.optLong("running")>0?"pause":"resume"));});add(timer,cb);
    }
    private void videoPanel(){
        JSONObject m=activeMatch;
        if(m.optString("video").isEmpty()){
            LinearLayout p=panel();p.setGravity(Gravity.CENTER);add(p,label(t("need_video"),16,MUTED,false));add(p,btn(t("import_video"),this::importVideo,true));body.addView(p,new LinearLayout.LayoutParams(-1,0,1));return;
        }
        FrameLayout stage=new FrameLayout(this);stage.setBackground(bg(Color.BLACK,16));stage.setClipToOutline(true);
        playerView=(PlayerView)getLayoutInflater().inflate(R.layout.match_player,stage,false);
        stage.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
        videoStatus=label(t("video_loading"),14,Color.WHITE,true);videoStatus.setPadding(dp(12),dp(9),dp(12),dp(9));videoStatus.setBackground(bg(0xB0222925,12));FrameLayout.LayoutParams statusLp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);stage.addView(videoStatus,statusLp);
        body.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        playerView.setOnClickListener(v->toggleVideo());playerView.setContentDescription(t("mode_video"));
        videoTime=label("00:00 / 00:00",14,TEXT,true);videoTime.setGravity(Gravity.CENTER);videoTime.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
        seekBar=new SeekBar(this);seekBar.setEnabled(false);seekBar.setPadding(dp(5),0,dp(5),0);seekBar.setProgressTintList(ColorStateList.valueOf(GREEN));seekBar.setThumbTintList(ColorStateList.valueOf(GREEN));body.addView(seekBar,new LinearLayout.LayoutParams(-1,dp(30)));body.addView(videoTime,new LinearLayout.LayoutParams(-1,dp(23)));
        LinearLayout controls=row();controls.setGravity(Gravity.CENTER);
        Button back=btn("−5 s",()->seekBy(-5000),false);weight(controls,back);
        playButton=btn("▶",this::toggleVideo,true);playButton.setTextSize(22);playButton.setContentDescription(t("play_video"));weight(controls,playButton);
        Button forward=btn("+5 s",()->seekBy(5000),false);weight(controls,forward);
        body.addView(controls,new LinearLayout.LayoutParams(-1,dp(54)));enabled(playButton,false);enabled(back,false);enabled(forward,false);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){seeking=true;stopClipPreview();}public void onStopTrackingTouch(SeekBar s){if(videoReady&&video!=null){video.seekTo(s.getProgress());if(!rangePinned)automaticRange(s.getProgress());}seeking=false;}
            public void onProgressChanged(SeekBar s,int progress,boolean user){if(user&&videoReady&&video!=null)videoTime.setText(format(progress)+" / "+format(video.getDuration()));}
        });
        try{
            ExoPlayer vv=new ExoPlayer.Builder(this).build();video=vv;playerView.setPlayer(vv);
            vv.addListener(new Player.Listener(){
                @Override public void onPlaybackStateChanged(int state){
                    if(video!=vv)return;
                    if(state==Player.STATE_READY||state==Player.STATE_ENDED){
                        long duration=vv.getDuration();videoReady=duration>0;
                        if(videoReady){put(m,"duration",duration);save();seekBar.setMax((int)Math.min(duration,Integer.MAX_VALUE));seekBar.setEnabled(true);enabled(playButton,true);enabled(back,true);enabled(forward,true);enabled(markButton,true);videoStatus.setVisibility(View.GONE);initializeRange();}
                    }else if(state==Player.STATE_BUFFERING&&!videoReady){videoStatus.setText(t("video_loading"));}
                }
                @Override public void onPlayerError(PlaybackException error){
                    if(video!=vv)return;videoReady=false;videoStatus.setVisibility(View.VISIBLE);videoStatus.setText(t("video_error"));seekBar.setEnabled(false);enabled(playButton,false);enabled(back,false);enabled(forward,false);enabled(markButton,false);setRangeEnabled(false);
                }
            });
            vv.setMediaItem(MediaItem.fromUri(Uri.parse(m.optString("video"))),Math.max(0,m.optLong("lastPos",0)));vv.prepare();vv.setPlayWhenReady(false);
        }catch(Exception e){videoStatus.setText(t("video_error"));}
    }
    private void toggleVideo(){if(videoReady&&video!=null){stopClipPreview();if(video.isPlaying())video.pause();else{if(video.getPlaybackState()==Player.STATE_ENDED)video.seekTo(0);video.play();}}}

    private void seekBy(long delta){if(videoReady&&video!=null){stopClipPreview();long target=Math.max(0,Math.min(video.getDuration()-1,video.getCurrentPosition()+delta));video.seekTo(target);if(!rangePinned)automaticRange(target);}}
    private void rangePanel(){
        LinearLayout range=column();range.setBackground(outlined(CARD,13,LINE));range.setPadding(dp(9),dp(3),dp(9),dp(5));
        LinearLayout title=row();clipLength=label(t("clip"),14,GREEN,true);title.addView(clipLength,new LinearLayout.LayoutParams(0,-2,1));
        previewClipButton=btn("▶ "+t("clip_preview"),this::previewClip,false);previewClipButton.setTextSize(12);previewClipButton.setMinHeight(dp(34));previewClipButton.setMinimumHeight(dp(34));previewClipButton.setPadding(dp(8),dp(3),dp(8),dp(3));title.addView(previewClipButton,new LinearLayout.LayoutParams(-2,dp(34)));range.addView(title);
        clipRangeView=new ClipRangeView(this);range.addView(clipRangeView,new LinearLayout.LayoutParams(-1,dp(36)));
        clipRangeView.setListener((start,end,startHandle,finished)->{
            if(!videoReady||video==null)return;rangePinned=true;stopClipPreview();video.pause();
            clipStart=start;clipEnd=end;updateClipControls();
            if(finished)video.seekTo(Math.min(video.getDuration()-1,startHandle?clipStart:clipEnd));
        });
        LinearLayout times=row();startClipButton=btn(t("clip_start")+"  00:00",()->editBoundary(true),false);endClipButton=btn(t("clip_end")+"  00:00",()->editBoundary(false),false);
        for(Button b:Arrays.asList(startClipButton,endClipButton)){b.setTextSize(13);b.setMinimumHeight(dp(40));b.setMinHeight(dp(40));b.setPadding(dp(4),dp(4),dp(4),dp(4));b.setSingleLine(false);weight(times,b);}
        range.addView(times);add(body,range);setRangeEnabled(false);
    }
    private void setRangeEnabled(boolean on){
        if(clipRangeView!=null)clipRangeView.setEnabled(on);enabled(startClipButton,on);enabled(endClipButton,on);enabled(previewClipButton,on);enabled(exportClipButton,on);
    }
    private boolean explicitRange(JSONObject e){return e.has("clipStart")&&e.has("clipEnd")&&e.optLong("clipEnd",-1)>e.optLong("clipStart",-1)&&e.optLong("clipStart",-1)>=0;}
    private String rangeText(long start,long end){return ClipTime.display(start)+" – "+ClipTime.display(end);}
    private String lengthText(long time){long whole=time/1000;return time%1000==0?whole+" s":whole+"."+String.format(Locale.ROOT,"%03d",time%1000).replaceFirst("0+$","")+" s";}
    private void initializeRange(){
        if(clipRangeView==null||!videoReady||video==null)return;long duration=video.getDuration();setRangeEnabled(true);
        JSONObject pending=editClipTarget!=null?editClipTarget:pendingPreviewEvent;
        if(pending!=null&&!rangePinned){
            if(explicitRange(pending)&&ClipTime.valid(pending.optLong("clipStart"),pending.optLong("clipEnd"),duration)){clipStart=pending.optLong("clipStart");clipEnd=pending.optLong("clipEnd");}
            else{ClipPlanner.Range r=ClipTime.around(eventVideo(pending),prefs().getInt("pre",10)*1000L,prefs().getInt("post",5)*1000L,duration);clipStart=r.start;clipEnd=r.end;}
            rangePinned=true;updateClipControls();
            if(pendingPreviewEvent!=null){pendingPreviewEvent=null;previewClip();}
            else video.seekTo(clipStart);
        }else if(!rangePinned||!ClipTime.valid(clipStart,clipEnd,duration))automaticRange(video.getCurrentPosition());
    }
    private void automaticRange(long position){
        if(clipRangeView==null||video==null||video.getDuration()<=0)return;
        ClipPlanner.Range r=ClipTime.around(position,prefs().getInt("pre",10)*1000L,prefs().getInt("post",5)*1000L,video.getDuration());
        // Whole-second defaults are easy to understand; user changes can be millisecond precise.
        long a=(r.start/1000)*1000,b=Math.min(video.getDuration(),((r.end+999)/1000)*1000);
        clipStart=a;clipEnd=Math.max(a+1,b);updateClipControls();
    }
    private void updateClipControls(){
        if(clipRangeView==null||video==null||!ClipTime.valid(clipStart,clipEnd,video.getDuration()))return;
        clipRangeView.setRange(video.getDuration(),clipStart,clipEnd);
        String a=t("clip_start")+"  "+ClipTime.display(clipStart),b=t("clip_end")+"  "+ClipTime.display(clipEnd);
        if(!a.contentEquals(startClipButton.getText()))startClipButton.setText(a);if(!b.contentEquals(endClipButton.getText()))endClipButton.setText(b);
        clipLength.setText(t("clip")+" · "+lengthText(clipEnd-clipStart));previewClipButton.setText((previewing?"Ⅱ ":"▶ ")+t(previewing?"pause":"clip_preview"));
    }
    private void stopClipPreview(){if(previewing){previewing=false;updateClipControls();}}
    private void previewClip(){
        if(!videoReady||video==null||!ClipTime.valid(clipStart,clipEnd,video.getDuration()))return;
        if(previewing){video.pause();stopClipPreview();return;}rangePinned=true;previewing=true;video.seekTo(clipStart);video.play();updateClipControls();
    }
    private void editBoundary(boolean start){
        if(!videoReady||video==null)return;video.pause();stopClipPreview();
        final long current=video.getCurrentPosition();
        EditText first=input(t("clip_start"),android.text.InputType.TYPE_CLASS_TEXT),last=input(t("clip_end"),android.text.InputType.TYPE_CLASS_TEXT);
        first.setText(ClipTime.display(clipStart));last.setText(ClipTime.display(clipEnd));first.setSelectAllOnFocus(true);last.setSelectAllOnFocus(true);
        LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,label(t("precise_time_hint"),14,MUTED,false));add(l,label(t("clip_start"),15,TEXT,true));add(l,first);add(l,label(t("clip_end"),15,TEXT,true));add(l,last);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(t("clip_duration")).setView(l).setNegativeButton(t("cancel"),null).setNeutralButton(t("use_position"),null).setPositiveButton(t("save"),null).create();
        d.setOnShowListener(x->{
            if(start)first.requestFocus();else last.requestFocus();
            d.getButton(-3).setOnClickListener(v->{EditText target=last.hasFocus()?last:first;target.setText(ClipTime.display(current));});
            d.getButton(-1).setOnClickListener(v->{try{
                long a=ClipTime.parse(first.getText().toString()),b=ClipTime.parse(last.getText().toString());
                if(!ClipTime.valid(a,b,video.getDuration()))throw new IllegalArgumentException();
                rangePinned=true;clipStart=a;clipEnd=b;updateClipControls();video.seekTo(Math.min(video.getDuration()-1,a));d.dismiss();
            }catch(Exception e){last.setError(t("invalid_range"));}});
        });d.show();
    }
    private void openClipEditor(JSONObject e,boolean modify){
        if(activeMatch.optString("video").isEmpty()||eventVideo(e)<0){toast(t("need_video"));return;}
        captureVideo();releaseVideo();editClipTarget=modify?e:null;pendingPreviewEvent=modify?null:e;put(activeMatch,"lastPos",explicitRange(e)?e.optLong("clipStart"):eventVideo(e));save();liveMode=false;goStep(1);
    }
    private void saveEditedClip(){
        if(editClipTarget==null||video==null||!videoReady||!ClipTime.valid(clipStart,clipEnd,video.getDuration()))return;
        JSONObject e=editClipTarget;put(e,"clipStart",clipStart);put(e,"clipEnd",clipEnd);long at=Math.max(clipStart,Math.min(clipEnd-1,eventVideo(e)));put(e,"video",at);put(e,"time",MatchEventPolicy.matchTime(true,at,activeMatch.optLong("kick"+e.optInt("half",1),-1),0));save();editClipTarget=null;goStep(3);
    }
    private void releaseVideo(){
        videoReady=false;seeking=false;previewing=false;
        if(playerView!=null){playerView.setPlayer(null);playerView=null;}
        if(video!=null){ExoPlayer previous=video;video=null;previous.release();}
        seekBar=null;videoTime=null;videoStatus=null;playButton=null;
    }
    private boolean hasLiveEvents(){JSONArray a=arr(activeMatch,"events");for(int i=0;i<a.length();i++)if(obj(a,i).optLong("video",-1)<0)return true;return false;}
    private void syncDialog(){
        if(!videoReady||video==null){toast(t("need_video"));return;}video.pause();
        final long at=video.getCurrentPosition();LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,label(t("sync_hint"),16,TEXT,false));Spinner half=spinner(Arrays.asList(t("half")+" 1",t("half")+" 2"));half.setSelection(activeMatch.optInt("half",1)-1);add(l,half);
        new AlertDialog.Builder(this).setTitle(t("sync_live")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("kickoff"),(d,w)->{put(activeMatch,"kick"+(half.getSelectedItemPosition()+1),at);save();toast(t("sync_done"));}).show();
    }
    private String selectedName(){JSONArray a=roster(activeMatch);return selectedPlayer>=0&&selectedPlayer<a.length()?playerLabel(obj(a,selectedPlayer)):t("whole_team");}
    private void choosePlayer(Button choice){
        JSONArray players=roster(activeMatch);List<String> names=new ArrayList<>();names.add(t("whole_team"));for(int i=0;i<players.length();i++)names.add(playerLabel(obj(players,i)));
        new AlertDialog.Builder(this).setTitle(t("select_player")).setItems(names.toArray(new String[0]),(d,w)->{selectedPlayer=w==0?-2:w-1;choice.setText(selectedName()+"  ▾");}).setNegativeButton(t("cancel"),null).show();
    }
    private void addQuickPlayer(Button choice){
        JSONObject tm=team(activeMatch);if(tm==null)return;LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);
        EditText number=input(t("number"),2),name=input(t("optional_name"),1);add(l,number);add(l,name);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(t("add_player")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();
        d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{String no=number.getText().toString().trim();if(no.isEmpty()){number.setError(t("number"));return;}JSONArray a=arr(tm,"players");
            for(int i=0;i<a.length();i++)if(no.equals(obj(a,i).optString("number"))){selectedPlayer=i;choice.setText(selectedName()+"  ▾");d.dismiss();return;}
            JSONObject p=new JSONObject();put(p,"id",uid());put(p,"number",no);put(p,"name",name.getText().toString().trim());a.put(p);selectedPlayer=a.length()-1;save();choice.setText(selectedName()+"  ▾");d.dismiss();
        }));d.show();
    }
    private void openMarkSheet(){
        if(markSheet!=null&&markSheet.isShowing())return;
        if(!liveMode&&(!videoReady||video==null)){toast(t("need_video"));return;}
        if(liveMode&&activeMatch.optLong("running")==0&&elapsed(activeMatch)==0){toast(t("start_clock_first"));return;}
        final boolean isLive=liveMode, resume=!liveMode&&video.isPlaying()&&!previewing;final ExoPlayer source=video;
        if(!isLive&&!ClipTime.valid(clipStart,clipEnd,video.getDuration())){toast(t("invalid_range"));return;}
        final long start=isLive?-1:clipStart,end=isLive?-1:clipEnd;
        final long at=isLive?elapsed(activeMatch):Math.max(start,Math.min(end-1,video.getCurrentPosition()));if(!isLive){video.pause();stopClipPreview();rangePinned=true;}
        Dialog d=new Dialog(this);markSheet=d;LinearLayout sheet=column();sheet.setPadding(dp(20),dp(15),dp(20),dp(16));
        GradientDrawable shape=new GradientDrawable();shape.setColor(CARD);float r=dp(24);shape.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});sheet.setBackground(shape);
        LinearLayout title=row();TextView name=label(isLive?t("action_at")+" "+format(at):t("clip")+" "+rangeText(start,end),21,TEXT,true);title.addView(name,new LinearLayout.LayoutParams(0,-2,1));title.addView(iconBtn("×",t("cancel"),d::dismiss),new LinearLayout.LayoutParams(dp(42),dp(42)));add(sheet,title);
        add(sheet,label(t("player"),13,MUTED,true));LinearLayout playerRow=row();Button choice=btn(selectedName()+"  ▾",()->{},false);choice.setOnClickListener(v->choosePlayer(choice));weight(playerRow,choice);
        if(team(activeMatch)!=null)playerRow.addView(btn("+ "+t("player"),()->addQuickPlayer(choice),false));add(sheet,playerRow);
        if(!isLive)add(sheet,btn(t("save_without_action"),()->{recordAt("clip","",false,at,start,end);d.dismiss();},true));
        add(sheet,label(t("action"),13,MUTED,true));
        for(int i=0;i<actionKeys.length;i+=3){LinearLayout row=row();for(int k=i;k<Math.min(i+3,actionKeys.length);k++){
            String key=actionKeys[k];Button action=btn(t(key),()->{
                if("custom".equals(key)){stringDialog(t("custom"),t("action"),"",custom->{recordAt(key,custom,isLive,at,start,end);d.dismiss();});}
                else{recordAt(key,"",isLive,at,start,end);d.dismiss();}
            },false);action.setTextSize(14);weight(row,action);
        }for(int k=Math.min(i+3,actionKeys.length);k<i+3;k++)weight(row,new View(this));add(sheet,row);}
        ScrollView wrapper=new ScrollView(this);wrapper.setFillViewport(false);wrapper.addView(sheet);d.setContentView(wrapper);
        d.setOnDismissListener(x->{if(markSheet==d)markSheet=null;if(resume&&source!=null&&video==source&&videoReady)source.play();});d.show();
        Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setLayout(-1,-2);w.setGravity(Gravity.BOTTOM);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.40f);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
    }
    private void recordAt(String key,String custom,boolean atLive,long at,long start,long end){
        JSONArray players=roster(activeMatch);String id=selectedPlayer>=0&&selectedPlayer<players.length()?obj(players,selectedPlayer).optString("id"):MatchEventPolicy.TEAM;
        int half=activeMatch.optInt("half",1);JSONArray a=arr(activeMatch,"events");
        for(int i=a.length()-1;i>=0;i--){JSONObject old=obj(a,i);boolean oldLive=old.optLong("video",-1)<0;long when=oldLive?old.optLong("time"):old.optLong("video");
            if(oldLive==atLive&&old.optInt("half")==half&&id.equals(old.optString("player"))&&key.equals(old.optString("action"))&&custom.equals(old.optString("custom"))&&(atLive?MatchEventPolicy.sameMoment(at,when):explicitRange(old)&&old.optLong("clipStart")==start&&old.optLong("clipEnd")==end)){toast(t("duplicate_action"));return;}
        }
        JSONObject e=new JSONObject();put(e,"id",uid());put(e,"player",id);put(e,"action",key);put(e,"custom",custom);put(e,"half",half);put(e,"video",atLive?-1:at);if(!atLive){put(e,"clipStart",start);put(e,"clipEnd",end);}
        put(e,"time",MatchEventPolicy.matchTime(!atLive,at,activeMatch.optLong("kick"+half,-1),at));a.put(e);save();if(!atLive){rangePinned=true;updateClipControls();}updateLastAction();
    }
    private void updateLastAction(){
        if(lastAction==null)return;JSONArray a=arr(activeMatch,"events");int count=a.length();
        if(historyButton!=null)historyButton.setText(editClipTarget!=null?t("cancel"):t("actions_short")+" ("+count+")");
        if(summaryButton!=null){summaryButton.setText(t("summary")+"  ›");enabled(summaryButton,count>0&&editClipTarget==null);}
        if(undoButton!=null)undoButton.setVisibility(count>0&&editClipTarget==null?View.VISIBLE:View.GONE);
        if(editClipTarget!=null||count==0){lastAction.setText(t(liveMode?"mark_hint":"clip_range_hint"));lastAction.setTextColor(MUTED);return;}
        JSONObject e=obj(a,count-1);lastAction.setTextColor(GREEN);lastAction.setText("✓ "+(explicitRange(e)?rangeText(e.optLong("clipStart"),e.optLong("clipEnd")):format(e.optLong("video",-1)>=0?e.optLong("video"):e.optLong("time")))+" · "+eventName(e));
    }
    private void matchHistory(){
        heading("events");eventList=column();add(body,eventList);refreshEvents();
    }
    private int readyCount(String id){
        int n=0;JSONArray events=arr(activeMatch,"events");for(int i=0;i<events.length();i++){JSONObject e=obj(events,i);if(MatchEventPolicy.includes(id,e.optString("player"))&&eventVideo(e)>=0)n++;}return n;
    }
    private void matchSummary(){
        heading("highlights");
        if(activeMatch.optString("video").isEmpty()){add(body,label(t("need_video"),16,MUTED,false));add(body,btn(t("import_video"),this::importVideo,true));return;}
        if(readyCount(MatchEventPolicy.ALL)==0){add(body,label(t("no_clips"),16,MUTED,false));if(hasLiveEvents())add(body,btn(t("sync_live"),()->{liveMode=false;goStep(1);},true));else add(body,btn(t("analyse"),()->goStep(1),true));return;}
        add(body,label(t("choose_summary"),15,MUTED,false));
        JSONArray players=roster(activeMatch);List<String> ids=new ArrayList<>(),names=new ArrayList<>();ids.add(MatchEventPolicy.ALL);names.add(t("all_actions")+" · "+readyCount(MatchEventPolicy.ALL));
        for(int i=0;i<players.length();i++){JSONObject p=obj(players,i);String id=p.optString("id");int n=readyCount(id);if(n>0){ids.add(id);names.add(playerLabel(p)+" · "+n);}}
        if(!ids.contains(summaryFilter))summaryFilter=MatchEventPolicy.ALL;
        RadioGroup group=new RadioGroup(this);group.setOrientation(RadioGroup.VERTICAL);
        for(int i=0;i<ids.size();i++){final String id=ids.get(i);RadioButton b=new RadioButton(this);b.setId(View.generateViewId());b.setText(names.get(i));b.setTextSize(17);b.setTextColor(TEXT);b.setPadding(dp(8),dp(11),dp(8),dp(11));b.setButtonTintList(ColorStateList.valueOf(GREEN));group.addView(b);if(id.equals(summaryFilter))b.setChecked(true);b.setOnClickListener(v->summaryFilter=id);}
        LinearLayout p=panel();p.addView(group);add(body,p);
        boolean legacy=false,manual=false;JSONArray events=arr(activeMatch,"events");
        for(int i=0;i<events.length();i++){JSONObject e=obj(events,i);if(eventVideo(e)>=0){if(explicitRange(e))manual=true;else legacy=true;}}
        if(manual)add(body,label(t("custom_ranges_kept"),14,MUTED,false));
        if(legacy){int before=prefs().getInt("pre",10),after=prefs().getInt("post",5);add(body,label(t("before")+" : "+before+"  ·  "+t("after")+" : "+after,14,MUTED,false));add(body,btn(t("clip_duration"),this::clipSettings,false));}
        Button create=btn(t("create_video"),()->generate(summaryFilter,prefs().getInt("pre",10),prefs().getInt("post",5)),true);create.setTextSize(18);body.addView(create,new LinearLayout.LayoutParams(-1,dp(58)));
    }
    private void clipSettings(){
        EditText pre=input(t("before"),2),post=input(t("after"),2);pre.setText(""+prefs().getInt("pre",10));post.setText(""+prefs().getInt("post",5));
        LinearLayout l=column();l.setPadding(dp(20),0,dp(20),0);add(l,label(t("before"),14,MUTED,false));add(l,pre);add(l,label(t("after"),14,MUTED,false));add(l,post);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(t("clip_duration")).setView(l).setNegativeButton(t("cancel"),null).setPositiveButton(t("save"),null).create();
        d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{try{int a=Integer.parseInt(pre.getText().toString()),b=Integer.parseInt(post.getText().toString());if(a<0||b<0||a+b==0||a>120||b>120)throw new IllegalArgumentException();prefs().edit().putInt("pre",a).putInt("post",b).apply();d.dismiss();show(4);}catch(Exception e){pre.setError(t("error"));}}));d.show();
    }

    private void importVideo(){pickVideo(false);}
    private void pickVideo(boolean fresh){
        Runnable launch=()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,fresh?42:41);
        };
        if(!fresh&&activeMatch!=null&&!activeMatch.optString("video").isEmpty()){
            new AlertDialog.Builder(this).setMessage(t("replace_warning")).setNegativeButton(t("cancel"),null).setPositiveButton(t("import_video"),(d,w)->launch.run()).show();
        }else if(!prefs().getBoolean("video_consent_seen",false)){
            new AlertDialog.Builder(this).setMessage(t("privacy_note")+"\n\n"+t("video_consent")).setNegativeButton(t("cancel"),null).setPositiveButton(t("import_video"),(d,w)->{prefs().edit().putBoolean("video_consent_seen",true).apply();launch.run();}).show();
        }else launch.run();
    }
    private String videoName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()){String n=c.getString(0);if(n!=null&&!n.trim().isEmpty()){int dot=n.lastIndexOf('.');return dot>0?n.substring(0,dot):n;}}
        }catch(Exception ignored){}
        return t("untitled_match");
    }
    private JSONObject quickMatch(Uri uri){
        JSONArray teams=arr(data,"teams");JSONObject tm=null;for(int i=0;i<teams.length();i++){JSONObject candidate=obj(teams,i);if(candidate.optBoolean("quick_team")){tm=candidate;break;}}
        if(tm==null){tm=new JSONObject();put(tm,"id",uid());put(tm,"name",t("my_team"));put(tm,"quick_team",true);put(tm,"players",new JSONArray());teams.put(tm);}
        JSONObject m=new JSONObject();put(m,"id",uid());put(m,"team",tm.optString("id"));put(m,"title",videoName(uri));put(m,"opponent","");put(m,"date",new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date()));put(m,"half",1);put(m,"base",0);put(m,"running",0);put(m,"kick1",-1);put(m,"kick2",-1);put(m,"events",new JSONArray());arr(data,"matches").put(m);return m;
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(request==43){
            File file=pendingDocument;pendingDocument=null;
            if(result==RESULT_OK&&intent!=null&&intent.getData()!=null&&file!=null&&file.isFile())saveDocument(file,intent.getData());
            return;
        }
        if((request==41||request==42)&&result==RESULT_OK&&intent!=null&&intent.getData()!=null){
            Uri uri=intent.getData();try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){toast(t("error"));return;}
            captureVideo();releaseVideo();
            if(request==42){activeMatch=quickMatch(uri);editClipTarget=null;pendingPreviewEvent=null;selectedPlayer=-2;summaryFilter=MatchEventPolicy.ALL;}
            if(activeMatch==null)return;
            String previous=activeMatch.optString("video");
            if(!previous.isEmpty()&&!previous.equals(uri.toString())){
                JSONArray a=arr(activeMatch,"events");for(int j=0;j<a.length();j++){JSONObject e=obj(a,j);put(e,"video",-1);e.remove("clipStart");e.remove("clipEnd");}
                put(activeMatch,"kick1",-1);put(activeMatch,"kick2",-1);
            }
            put(activeMatch,"video",uri.toString());put(activeMatch,"lastPos",0);put(activeMatch,"duration",0);save();liveMode=false;matchStep=1;show(4);
        }
    }

    private long eventVideo(JSONObject e){long p=e.optLong("video",-1);return p>=0?p:ClipPlanner.videoTime(e.optLong("time"),activeMatch.optLong("kick"+e.optInt("half",1),-1));}
    private String eventName(JSONObject e){return e.optString("action").equals("custom")?e.optString("custom"):t(e.optString("action"));}
    private void refreshEvents(){
        if(eventList==null)return;eventList.removeAllViews();JSONArray a=arr(activeMatch,"events"),roster=roster(activeMatch);
        if(a.length()==0)add(eventList,label(t("empty_events"),14,MUTED,false));
        for(int i=a.length()-1;i>=0;i--){
            final int idx=i;JSONObject e=obj(a,i);LinearLayout card=panel();
            add(card,label(eventName(e)+" · "+playerLabel(roster,e.optString("player")),17,TEXT,true));
            if(explicitRange(e))add(card,label(rangeText(e.optLong("clipStart"),e.optLong("clipEnd"))+" · "+lengthText(e.optLong("clipEnd")-e.optLong("clipStart")),16,GREEN,true));
            else add(card,label(t("half")+" "+e.optInt("half")+" · "+format(e.optLong("time"))+(eventVideo(e)>=0?"  /  "+format(eventVideo(e)):""),13,MUTED,false));
            if(eventVideo(e)>=0&&!activeMatch.optString("video").isEmpty()){
                LinearLayout playback=row();weight(playback,btn("▶ "+t("clip_preview"),()->openClipEditor(e,false),false));weight(playback,btn(t("edit_clip"),()->openClipEditor(e,true),false));add(card,playback);
            }
            LinearLayout actions=row();weight(actions,btn(t("edit"),()->editEvent(e),false));weight(actions,btn(t("remove"),()->new AlertDialog.Builder(this).setMessage(t("confirm_delete")).setNegativeButton(t("cancel"),null).setPositiveButton(t("remove"),(d,w)->{a.remove(idx);save();refreshEvents();updateLastAction();}).show(),false));add(card,actions);add(eventList,card);
        }
    }

    private void editEvent(JSONObject e){stringDialog(t("edit"),t("action"),eventName(e),s->{put(e,"action","custom");put(e,"custom",s);save();refreshEvents();updateLastAction();});}
    private File output(String ext){File dir=new File(getFilesDir(),"exports");if(!dir.exists())dir.mkdirs();return new File(dir,"TACTYVO_"+System.currentTimeMillis()+"."+ext);}
    private void generate(String player,int before,int after){
        if(transformer!=null||publishingVideo||activeMatch.optString("video").isEmpty())return;
        long duration=activeMatch.optLong("duration",0);
        if(duration<=0){android.media.MediaMetadataRetriever mmr=new android.media.MediaMetadataRetriever();try{mmr.setDataSource(this,Uri.parse(activeMatch.optString("video")));duration=Long.parseLong(mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));}catch(Exception ex){toast(t("video_error"));return;}finally{try{mmr.release();}catch(Exception ignored){}}}
        List<Long> moments=new ArrayList<>();List<ClipPlanner.Range> manual=new ArrayList<>();JSONArray a=arr(activeMatch,"events");for(int i=0;i<a.length();i++){JSONObject e=obj(a,i);if(MatchEventPolicy.includes(player,e.optString("player"))){if(explicitRange(e))manual.add(new ClipPlanner.Range(e.optLong("clipStart"),e.optLong("clipEnd")));else moments.add(eventVideo(e));}}
        List<ClipPlanner.Range> ranges=ClipPlanner.planSelections(manual,moments,before*1000L,after*1000L,duration);if(ranges.isEmpty()){toast(t("no_clips"));return;}
        exportRanges(Uri.parse(activeMatch.optString("video")),ranges,t("highlights"));
    }
    private void exportSelectedClip(){
        if(transformer!=null||publishingVideo)return;
        if(!videoReady||video==null){toast(t("need_video"));return;}
        if(!ClipTime.valid(clipStart,clipEnd,video.getDuration())){toast(t("invalid_range"));return;}
        rangePinned=true;stopClipPreview();video.pause();
        exportRanges(Uri.parse(activeMatch.optString("video")),Collections.singletonList(new ClipPlanner.Range(clipStart,clipEnd)),t("export_mp4"));
    }
    private void exportRanges(Uri uri,List<ClipPlanner.Range> ranges,String title){
        if(transformer!=null||publishingVideo||ranges.isEmpty())return;
        List<EditedMediaItem> items=new ArrayList<>();for(ClipPlanner.Range r:ranges){MediaItem item=new MediaItem.Builder().setUri(uri).setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(r.start).setEndPositionMs(r.end).build()).build();items.add(new EditedMediaItem.Builder(item).build());}
        try{if(video!=null)video.pause();exportFile=output("mp4");final File result=exportFile;exportDialog=new ProgressDialog(this);exportDialog.setTitle(title);exportDialog.setMessage(t("working"));exportDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);exportDialog.setMax(100);exportDialog.setCancelable(false);exportDialog.setButton(-2,t("cancel"),(d,w)->{if(transformer!=null){transformer.cancel();transformer=null;}result.delete();exportDialog=null;exportFile=null;});
            transformer=new Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){@Override public void onCompleted(Composition c,ExportResult r){if(exportFile!=result)return;finishExport();if(result.isFile()&&result.length()>0)publishVideo(result);else{result.delete();toast(t("error"));}}@Override public void onError(Composition c,ExportResult r,ExportException e){if(exportFile!=result)return;finishExport();result.delete();new AlertDialog.Builder(MainActivity.this).setTitle(t("error")).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}}).build();
            Composition composition=new Composition.Builder(new EditedMediaItemSequence.Builder(items).build()).build();exportDialog.show();transformer.start(composition,result.getAbsolutePath());ProgressHolder holder=new ProgressHolder();handler.post(new Runnable(){public void run(){if(transformer==null||exportDialog==null||exportFile!=result)return;if(transformer.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE)exportDialog.setProgress(holder.progress);handler.postDelayed(this,300);}});
        }catch(Exception e){if(transformer!=null)transformer.cancel();File failed=exportFile;finishExport();if(failed!=null)failed.delete();toast(t("error"));}
    }
    private void finishExport(){transformer=null;if(exportDialog!=null){exportDialog.dismiss();exportDialog=null;}exportFile=null;}
    // Every new MP4 is made accessible outside the private app folder.
    private void publishVideo(File file){
        if(Build.VERSION.SDK_INT<29){chooseSaveLocation(file);return;}
        publishingVideo=true;ProgressDialog saving=ProgressDialog.show(this,t("export_mp4"),t("saving_video"),true,false);saveDialog=saving;
        ContentResolver resolver=getApplicationContext().getContentResolver();
        new Thread(()->{
            Uri saved=null;try{saved=VideoExportStorage.publish(resolver,file);}catch(Exception e){android.util.Log.w("TACTYVO","Gallery export failed",e);}
            final Uri dest=saved;runOnUiThread(()->{
                publishingVideo=false;if(isFinishing()||isDestroyed())return;saving.dismiss();saveDialog=null;
                if(dest!=null)showVideoResult(file,dest,t("gallery_location"));
                else new AlertDialog.Builder(this).setTitle(t("gallery_error")).setMessage(t("save_elsewhere"))
                    .setPositiveButton(t("save_as"),(d,w)->chooseSaveLocation(file)).setNeutralButton(t("share"),(d,w)->share(FileProvider.getUriForFile(this,getPackageName()+".files",file),"video/mp4")).setNegativeButton(t("cancel"),null).show();
            });
        },"tactyvo-gallery").start();
    }
    private void chooseSaveLocation(File file){
        pendingDocument=file;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,file.getName());
        try{startActivityForResult(intent,43);}catch(Exception e){pendingDocument=null;offerFile(file,"video/mp4");}
    }
    private void saveDocument(File file,Uri dest){
        publishingVideo=true;ProgressDialog saving=ProgressDialog.show(this,t("export_mp4"),t("saving_video"),true,false);saveDialog=saving;
        ContentResolver resolver=getApplicationContext().getContentResolver();
        new Thread(()->{
            boolean ok=false;try{VideoExportStorage.copyTo(resolver,file,dest);ok=true;}catch(Exception e){android.util.Log.w("TACTYVO","Document export failed",e);}
            final boolean success=ok;runOnUiThread(()->{publishingVideo=false;if(isFinishing()||isDestroyed())return;saving.dismiss();saveDialog=null;if(success)showVideoResult(file,dest,t("document_location"));else new AlertDialog.Builder(this).setTitle(t("error")).setMessage(t("save_elsewhere")).setPositiveButton(t("save_as"),(d,w)->chooseSaveLocation(file)).setNegativeButton(t("cancel"),null).show();});
        },"tactyvo-document").start();
    }
    private void showVideoResult(File file,Uri saved,String location){
        // Share the durable local copy via FileProvider; the public file is in the user's gallery/documents.
        Uri shared=FileProvider.getUriForFile(this,getPackageName()+".files",file);
        new AlertDialog.Builder(this).setTitle(t("video_exported")).setMessage(location+"\n"+file.getName())
            .setPositiveButton(t("share"),(d,w)->share(shared,"video/mp4"))
            .setNeutralButton(t("play_video"),(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(saved,"video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(shared,"video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception ignored){toast(t("error"));}}})
            .setNegativeButton(t("close_export"),null).show();
    }
    private void offerFile(File f,String mime){Uri uri=FileProvider.getUriForFile(this,getPackageName()+".files",f);AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(t("done")).setMessage(f.getName()).setPositiveButton(t("share"),(d,w)->share(uri,mime)).setNegativeButton(t("cancel"),null);if(mime.equals("video/mp4"))b.setNeutralButton(t("preview"),(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){toast(t("error"));}});b.show();}
    private void share(Uri uri,String mime){Intent i=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("TACTYVO",uri));startActivity(Intent.createChooser(i,t("share")));}
    private String csv(String s){return "\""+s.replace("\"","\"\"")+"\"";}
    private void exportData(boolean json){try{File out=output(json?"json":"csv");String contents;if(json)contents=activeMatch.toString(2);else{StringBuilder c=new StringBuilder("player,action,half,match_ms,video_ms,clip_start_ms,clip_end_ms\n");JSONArray a=arr(activeMatch,"events");JSONArray players=roster(activeMatch);for(int i=0;i<a.length();i++){JSONObject e=obj(a,i);c.append(csv(playerLabel(players,e.optString("player")))).append(',').append(csv(eventName(e))).append(',').append(e.optInt("half")).append(',').append(e.optLong("time")).append(',').append(eventVideo(e)).append(',').append(explicitRange(e)?Long.toString(e.optLong("clipStart")):"").append(',').append(explicitRange(e)?Long.toString(e.optLong("clipEnd")):"").append('\n');}contents=c.toString();}try(FileOutputStream s=new FileOutputStream(out)){s.write(contents.getBytes(java.nio.charset.StandardCharsets.UTF_8));}offerFile(out,json?"application/json":"text/csv");}catch(Exception e){toast(t("error"));}}
    private void stats(){heading("stats");JSONArray matches=arr(data,"matches"),teams=arr(data,"teams");int total=0;for(int i=0;i<matches.length();i++)total+=arr(obj(matches,i),"events").length();LinearLayout summary=panel();add(summary,label(matches.length()+"  "+t("matches"),24,GREEN,true));add(summary,label(total+"  "+t("events"),19,TEXT,true));add(body,summary);showSavedExports();for(int i=0;i<teams.length();i++){JSONObject tm=obj(teams,i);LinearLayout card=panel();add(card,label(tm.optString("name"),19,TEXT,true));JSONArray p=arr(tm,"players");for(int j=0;j<p.length();j++){JSONObject player=obj(p,j);Map<String,Integer> counts=new LinkedHashMap<>();int n=0;for(int k=0;k<matches.length();k++){JSONArray e=arr(obj(matches,k),"events");for(int q=0;q<e.length();q++){JSONObject ev=obj(e,q);if(ev.optString("player").equals(player.optString("id"))){counts.merge(eventName(ev),1,Integer::sum);n++;}}}add(card,label(playerLabel(player)+"  •  "+n,17,TEXT,true));StringBuilder text=new StringBuilder();for(Map.Entry<String,Integer> en:counts.entrySet())text.append(en.getKey()).append(" ").append(en.getValue()).append("   ");if(text.length()>0)add(card,label(text.toString(),13,MUTED,false));}add(body,card);}}
    private void showSavedExports(){File dir=new File(getFilesDir(),"exports");File[] files=dir.listFiles();if(files==null||files.length==0)return;Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());LinearLayout p=panel();add(p,label(t("highlights"),18,TEXT,true));for(File f:files){if(f.length()<=0)continue;String mime=f.getName().endsWith(".mp4")?"video/mp4":f.getName().endsWith(".json")?"application/json":"text/csv";LinearLayout row=row();TextView name=label(f.getName(),12,TEXT,false);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));row.addView(btn(t("preview"),()->offerFile(f,mime),false));row.addView(btn(t("remove"),()->new AlertDialog.Builder(this).setMessage(t("confirm_delete")).setNegativeButton(t("cancel"),null).setPositiveButton(t("remove"),(d,w)->{if(f.delete())show(2);else toast(t("error"));}).show(),false));add(p,row);}add(body,p);}
    private void settings(){heading("settings");LinearLayout p=panel();add(p,label(t("language"),18,TEXT,true));Spinner langs=spinner(Arrays.asList(langNames));int li=Arrays.asList(langCodes).indexOf(prefs().getString("locale","fr"));langs.setSelection(Math.max(0,li));add(p,langs);add(p,btn(t("save"),()->{prefs().edit().putString("locale",langCodes[langs.getSelectedItemPosition()]).apply();recreate();},true));add(body,p);LinearLayout u=panel();add(u,label(t("version")+" "+BuildConfig.VERSION_NAME,17,TEXT,true));if(BuildConfig.DIRECT){Switch sw=new Switch(this);sw.setText(t("update"));sw.setChecked(prefs().getBoolean("auto_update",false));sw.setOnCheckedChangeListener((b,on)->{prefs().edit().putBoolean("auto_update",on).apply();if(on)checkUpdate(false);});add(u,sw);updateText=label("",15,MUTED,false);add(u,updateText);add(u,btn(t("check_update"),()->checkUpdate(true),true));}else add(u,label(t("play_store"),15,MUTED,false));add(body,u);LinearLayout v=panel();add(v,label(t("privacy"),18,TEXT,true));add(v,label(t("privacy_note"),15,MUTED,false));add(v,label("Sync 30 Numérique",14,GREEN,true));add(v,label(t("season"),14,MUTED,false));add(body,v);}
    private void checkUpdate(boolean explicit){if(!BuildConfig.DIRECT)return;if(updateText!=null)updateText.setText(t("working"));updater.check((status,info)->{if(isFinishing()||isDestroyed())return;String text=t(status)+(info==null?"":" • "+info.version);if(updateText!=null)updateText.setText(text);if(info!=null)new AlertDialog.Builder(this).setTitle(t("update_available")).setMessage(info.version).setNegativeButton(t("cancel"),null).setPositiveButton(t("download_update"),(d,w)->updater.download(info)).show();else if(explicit&&updateText==null)toast(text);});}
}
