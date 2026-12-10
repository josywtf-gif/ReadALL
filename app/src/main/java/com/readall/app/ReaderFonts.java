package com.readall.app;

import android.content.Context;
import android.graphics.Typeface;
import android.util.LruCache;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class ReaderFonts {
    static final String DEFAULT="notoserif";
    static final String SAMPLE="Съешь ещё этих мягких французских булок, да выпей чаю. Ёж и ёлка.";
    static final class Entry {
        final String id,name;
        Entry(String id,String name){this.id=id;this.name=name;}
    }
    private final Context context;
    private final ArrayList<Entry> entries=new ArrayList<>();
    private final LruCache<String,Typeface> cache=new LruCache<>(12);
    ReaderFonts(Context c){
        context=c.getApplicationContext();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(context.getAssets().open("reader_fonts/catalog.tsv"),StandardCharsets.UTF_8))){
            String line;while((line=reader.readLine())!=null){
                String[] parts=line.split("\\t",2);
                if(parts.length==2&&parts[0].matches("[a-z0-9]+"))entries.add(new Entry(parts[0],parts[1]));
            }
        }catch(IOException e){android.util.Log.w("ReadALL","Reader font catalog unavailable",e);}
    }
    List<Entry> entries(){return Collections.unmodifiableList(entries);}
    String name(String id){for(Entry e:entries)if(e.id.equals(id))return e.name;return "Системный";}
    Typeface typeface(String id){
        if(!id.matches("[a-z0-9]+"))return Typeface.SERIF;
        Typeface existing=cache.get(id);if(existing!=null)return existing;
        try{
            Typeface type=Typeface.createFromAsset(context.getAssets(),"reader_fonts/"+id+".ttf");
            cache.put(id,type);return type;
        }catch(RuntimeException e){return Typeface.SERIF;}
    }
}
