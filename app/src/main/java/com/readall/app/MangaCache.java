package com.readall.app;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class MangaCache {
    static final long LIMIT=256L*1024*1024, INDEX_TTL=24L*60*60*1000;
    interface Input { InputStream open() throws IOException; }
    private final File dir;
    private final long limit;
    MangaCache(Context ctx){this(new File(ctx.getCacheDir(),"manga-v1"),LIMIT);}
    MangaCache(File dir,long limit){this.dir=dir;this.limit=limit;}
    private File path(String key) throws IOException {
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder name=new StringBuilder();for(byte b:digest)name.append(String.format(Locale.ROOT,"%02x",b&255));
            return new File(dir,name.toString());
        }catch(Exception e){throw new IOException(e);}
    }
    private void ensure() throws IOException {if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache unavailable");}
    byte[] index(String key) {
        try{
            File f=path("index:"+key);
            if(!f.isFile()||System.currentTimeMillis()-f.lastModified()>INDEX_TTL)return null;
            return BookSource.read(new FileInputStream(f),8*1024*1024);
        }catch(Exception e){return null;}
    }
    void putIndex(String key,byte[] content){
        if(content.length>8*1024*1024)return;
        try{obtain("index:"+key,()->new ByteArrayInputStream(content),new ArrayList<>(),true);}catch(IOException ignored){}
    }
    File obtain(String key,Input source,List<File> transientFiles) throws IOException {return obtain("data:"+key,source,transientFiles,false);}
    private File obtain(String key,Input source,List<File> transientFiles,boolean replace) throws IOException {
        ensure();File dest=path(key);
        if(!replace&&dest.isFile()){dest.setLastModified(System.currentTimeMillis());return dest;}
        File part=File.createTempFile("readall-cache-",".part",dir);
        boolean keep=false;
        try {
            try(InputStream in=source.open();OutputStream out=new FileOutputStream(part)){
                byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
            }
            if(part.length()>limit){
                transientFiles.add(part);keep=true;return part;
            }
            trim(part.length(),dest,part);
            if(!part.renameTo(dest))throw new IOException("Cache rename failed");
            dest.setLastModified(System.currentTimeMillis());return dest;
        }finally{if(!keep)part.delete();}
    }
    private void trim(long incoming,File dest,File part){
        File[] files=dir.listFiles();if(files==null)return;long total=incoming;
        for(File f:files)if(!f.equals(dest)&&!f.equals(part)&&!f.getName().endsWith(".part"))total+=f.length();
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        for(File f:files){
            if(total<=limit)break;
            if(f.equals(dest)||f.equals(part)||f.getName().endsWith(".part"))continue;
            long len=f.length();if(f.delete())total-=len;
        }
    }
    void clear(){File[] files=dir.listFiles();if(files!=null)for(File f:files)f.delete();}
}
