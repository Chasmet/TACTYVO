package com.sync30.tactyvo;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.*;

/** Publish only a fully copied video, leaving the private original available for retry/share. */
final class VideoExportStorage {
    private VideoExportStorage(){}
    static Uri publish(ContentResolver resolver,File file)throws IOException{
        ContentValues metadata=new ContentValues();
        metadata.put(MediaStore.Video.Media.DISPLAY_NAME,file.getName());
        metadata.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
        metadata.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/TACTYVO");
        metadata.put(MediaStore.Video.Media.IS_PENDING,1);
        Uri uri=resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),metadata);
        if(uri==null)throw new IOException("Unable to create video");
        try{
            copyTo(resolver,file,uri);
            ContentValues complete=new ContentValues();complete.put(MediaStore.Video.Media.IS_PENDING,0);
            if(resolver.update(uri,complete,null,null)!=1)throw new IOException("Unable to publish video");
            return uri;
        }catch(Exception e){
            try{resolver.delete(uri,null,null);}catch(Exception ignored){}
            throw new IOException("Unable to save video",e);
        }
    }
    static void copyTo(ContentResolver resolver,File file,Uri destination)throws IOException{
        try(InputStream in=new FileInputStream(file);OutputStream out=resolver.openOutputStream(destination,"w")){
            if(out==null)throw new IOException("No output stream");
            copyVerified(in,out,file.length());
        }
    }
    static void copyVerified(InputStream in,OutputStream out,long expected)throws IOException{
        if(expected<=0)throw new IOException("Empty video");
        byte[] buffer=new byte[128*1024];long transferred=0;int count;
        while((count=in.read(buffer))!=-1){out.write(buffer,0,count);transferred+=count;}
        out.flush();
        if(transferred!=expected)throw new IOException("Incomplete video");
    }
}
