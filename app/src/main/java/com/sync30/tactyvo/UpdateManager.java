package com.sync30.tactyvo;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import android.util.Base64;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

final class UpdateManager {
    static final class Release { final String version,url; final long code; Release(String v,String u,long c){version=v;url=u;code=c;} }
    interface Result { void accept(String status,Release release); }
    private final Activity a;
    UpdateManager(Activity a){this.a=a;}
    private String t(String key){return a.getString(a.getResources().getIdentifier(key,"string",a.getPackageName()));}
    private java.net.HttpURLConnection open(String url)throws Exception{
        URL u=new URL(url);if(!"https".equals(u.getProtocol()))throw new IOException("HTTPS required");
        HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setRequestProperty("User-Agent","TACTYVO-Android");c.setConnectTimeout(15000);c.setReadTimeout(30000);return c;
    }
    void check(Result result){
        if(!BuildConfig.DIRECT)return;
        new Thread(()->{
            String status="error";Release found=null;
            HttpURLConnection c=null;
            try{
                c=open("https://api.github.com/repos/Chasmet/TACTYVO/releases/latest");int http=c.getResponseCode();
                if(http==404) status="no_release";
                else if(http==200){
                    ByteArrayOutputStream o=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){o.write(b,0,n);if(o.size()>1024*1024)throw new IOException("Invalid response");}}
                    JSONObject j=new JSONObject(o.toString("UTF-8"));String tag=j.optString("tag_name");
                    int k=tag.lastIndexOf("-vc");long code=k>=0?Long.parseLong(tag.substring(k+3)):0;
                    if(code<=BuildConfig.VERSION_CODE)status="up_to_date";else{
                        JSONArray assets=j.optJSONArray("assets");if(assets!=null)for(int i=0;i<assets.length();i++){JSONObject asset=assets.optJSONObject(i);String name=asset.optString("name"),url=asset.optString("browser_download_url");if(name.equals("TACTYVO-direct.apk")&&url.startsWith("https://github.com/Chasmet/TACTYVO/releases/download/")){found=new Release(tag,url,code);status="update_available";break;}}
                    }
                }
            }catch(Exception ignored){}finally{if(c!=null)c.disconnect();}
            final String s=status;final Release r=found;a.runOnUiThread(()->result.accept(s,r));
        },"tactyvo-check").start();
    }
    private Set<String> signatures(PackageInfo p){
        Set<String> set=new HashSet<>();Signature[] ss;
        if(Build.VERSION.SDK_INT>=28&&p.signingInfo!=null)ss=p.signingInfo.getApkContentsSigners();else ss=p.signatures;
        if(ss!=null)for(Signature sig:ss)set.add(Base64.encodeToString(sig.toByteArray(),Base64.NO_WRAP));return set;
    }
    private boolean verified(File f,Release r)throws Exception{
        PackageManager pm=a.getPackageManager();int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo downloaded=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags),installed=pm.getPackageInfo(a.getPackageName(),flags);
        if(downloaded==null||!a.getPackageName().equals(downloaded.packageName))return false;
        long vc=Build.VERSION.SDK_INT>=28?downloaded.getLongVersionCode():downloaded.versionCode;
        Set<String> signatures=signatures(downloaded);return vc==r.code&&vc>BuildConfig.VERSION_CODE&&!signatures.isEmpty()&&signatures.equals(signatures(installed));
    }
    void download(Release r){
        if(!BuildConfig.DIRECT)return;
        ProgressDialog p=new ProgressDialog(a);p.setTitle(t("download_update"));p.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);p.setMax(100);p.setCancelable(false);p.show();
        new Thread(()->{File dir=new File(a.getCacheDir(),"updates");dir.mkdirs();File apk=new File(dir,"TACTYVO-update.apk");HttpURLConnection c=null;boolean success=false;try{
            c=open(r.url);if(c.getResponseCode()!=200)throw new IOException("HTTP");long total=c.getContentLengthLong();if(total>300L*1024*1024)throw new IOException("Too large");
            long count=0;try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(apk)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){out.write(b,0,n);count+=n;if(count>300L*1024*1024)throw new IOException("Too large");if(total>0){final int progress=(int)(100*count/total);a.runOnUiThread(()->p.setProgress(progress));}}}
            success=apk.length()>0&&verified(apk,r);
        }catch(Exception ignored){}finally{if(c!=null)c.disconnect();}
        final boolean ok=success;if(!ok)apk.delete();a.runOnUiThread(()->{if(a.isDestroyed())return;p.dismiss();if(!ok){Toast.makeText(a,t("error"),Toast.LENGTH_LONG).show();return;}install(apk);});},"tactyvo-download").start();
    }
    private void install(File f){
        try{
            if(Build.VERSION.SDK_INT>=26&&!a.getPackageManager().canRequestPackageInstalls()){
                a.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));
                Toast.makeText(a,t("download_update"),Toast.LENGTH_LONG).show();return;
            }
            Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".files",f);a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception e){Toast.makeText(a,t("error"),Toast.LENGTH_LONG).show();}
    }
}
