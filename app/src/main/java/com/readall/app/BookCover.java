package com.readall.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.jsoup.nodes.*;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;

final class BookCover {
    static final int VERSION=1;
    static final int MAX_IMAGE=24*1024*1024;
    static final int SIZE=600;
    static final class Result {
        String title="",author="";
        Bitmap image;
    }
    private static String tag(Element e){
        String n=e.normalName().toLowerCase(Locale.ROOT);
        int colon=n.indexOf(':');return colon<0?n:n.substring(colon+1);
    }
    static Element first(Element root,String name){
        if(root!=null)for(Element e:root.getAllElements())if(tag(e).equals(name))return e;
        return null;
    }
    static String value(Element root,String name){
        Element e=first(root,name);return e==null?"":BookText.clean(e.text());
    }
    static String href(Element e){
        if(e==null)return "";
        String link=e.attr("href");if(link.isEmpty())link=e.attr("xlink:href");
        if(link.isEmpty())link=e.attr("l:href");if(link.isEmpty())link=e.attr("src");
        if(link.isEmpty())for(Attribute a:e.attributes())if(a.getKey().endsWith(":href"))return a.getValue();
        return link;
    }
    static byte[] fb2(byte[] bytes,Result result) throws IOException {
        Document doc=BookSource.xml(bytes);Element info=first(doc,"title-info");
        if(info==null)return null;
        result.title=value(info,"book-title");
        ArrayList<String> names=new ArrayList<>();
        for(Element e:info.children())if(tag(e).equals("author")){
            String name=BookText.clean(value(e,"first-name")+" "+value(e,"middle-name")+" "+value(e,"last-name"));
            if(name.isEmpty())name=value(e,"nickname");if(!name.isEmpty())names.add(name);
        }
        result.author=String.join(", ",names);
        String ref=href(first(first(info,"coverpage"),"image"));
        if(!ref.startsWith("#"))return null;
        String id=ref.substring(1);
        for(Element e:doc.getAllElements())if(tag(e).equals("binary")&&id.equals(e.attr("id"))){
            String data=e.text().replaceAll("\\s+","");
            if(data.length()>MAX_IMAGE*4L/3+8)return null;
            try{return Base64.getDecoder().decode(data);}catch(IllegalArgumentException ex){return null;}
        }
        return null;
    }
    static String resolve(String base,String href){
        try{
            java.net.URI u=new java.net.URI(null,null,"/"+base,null).resolve(href.replace(" ","%20")).normalize();
            String p=u.getPath();if(u.isAbsolute()||u.getAuthority()!=null||p==null||!p.startsWith("/")||p.contains("/../"))return "";
            return p.substring(1);
        }catch(Exception e){return "";}
    }
    static int coverRank(String path){
        String n=path.substring(path.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
        int dot=n.lastIndexOf('.');if(dot>=0)n=n.substring(0,dot);
        if(n.matches("(cover|frontcover|front_cover|front-cover|обложка)"))return 0;
        if(n.matches("(cover|frontcover|обложка)[ _-]?[0-9]+"))return 1;
        return 2;
    }
    static List<String> epubCandidates(Document doc,String opf){
        LinkedHashSet<String> list=new LinkedHashSet<>();Map<String,String> ids=new HashMap<>();
        List<Element> items=BookSource.elements(doc,"item");
        for(Element e:items){
            ids.put(e.attr("id"),e.attr("href"));
            if(Arrays.asList(e.attr("properties").split("\\s+")).contains("cover-image"))list.add(resolve(opf,e.attr("href")));
        }
        for(Element e:BookSource.elements(doc,"meta"))
            if(e.attr("name").equalsIgnoreCase("cover")&&ids.containsKey(e.attr("content")))list.add(resolve(opf,ids.get(e.attr("content"))));
        for(Element e:BookSource.elements(doc,"reference"))
            if(Arrays.asList(e.attr("type").split("\\s+")).contains("cover"))list.add(resolve(opf,e.attr("href")));
        for(Element e:items)if(e.attr("id").equalsIgnoreCase("cover")||e.attr("id").equalsIgnoreCase("cover-image"))list.add(resolve(opf,e.attr("href")));
        for(Element e:items)if(BookSource.image(e.attr("href"))&&coverRank(e.attr("href"))<2)list.add(resolve(opf,e.attr("href")));
        list.remove("");return new ArrayList<>(list);
    }
    static byte[] readImage(ZipFile zip,String path) throws IOException {
        ZipEntry entry=zip.getEntry(path);
        if(entry==null||entry.isDirectory()||entry.getSize()>MAX_IMAGE)return null;
        return BookSource.read(zip.getInputStream(entry),MAX_IMAGE);
    }
    private static Bitmap epub(ZipFile zip,Result result) throws Exception {
        Document container=BookSource.xml(BookSource.entry(zip,"META-INF/container.xml"));
        Element root=first(container,"rootfile");if(root==null)return null;
        String opf=root.attr("full-path");Document doc=BookSource.xml(BookSource.entry(zip,opf));
        Element meta=first(doc,"metadata");result.title=value(meta,"title");
        ArrayList<String> authors=new ArrayList<>();
        if(meta!=null)for(Element e:meta.getAllElements())if(tag(e).equals("creator")&&!e.text().trim().isEmpty())authors.add(BookText.clean(e.text()));
        result.author=String.join(", ",authors);
        for(String path:epubCandidates(doc,opf)){
            try{
                byte[] bytes=readImage(zip,path);if(bytes==null)continue;
                Bitmap b=decode(bytes);if(b!=null)return b;
                Document html=Jsoup.parse(new ByteArrayInputStream(bytes),null,"",Parser.htmlParser());
                for(Element e:html.getAllElements())if(tag(e).equals("img")||tag(e).equals("image")){
                    String image=resolve(path,href(e));if(image.isEmpty())continue;
                    byte[] data=readImage(zip,image);b=decode(data);if(b!=null)return b;
                }
            }catch(Exception ignored){}
        }
        return null;
    }
    static Bitmap decode(byte[] bytes){
        if(bytes==null||bytes.length==0)return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if(opts.outWidth<=0||opts.outHeight<=0)return null;
        opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>SIZE*2)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;
        Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);return shrink(b);
    }
    private static Bitmap shrink(Bitmap b){
        if(b==null)return null;
        float scale=Math.min(1f,(float)SIZE/Math.max(b.getWidth(),b.getHeight()));
        if(scale==1f)return b;
        Bitmap small=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*scale)),Math.max(1,Math.round(b.getHeight()*scale)),true);
        if(b!=small)b.recycle();return small;
    }
    private static Bitmap archive(BookSource source,Uri uri,String name,Result result) throws Exception {
        File file=source.copy(uri);
        try(ZipFile zip=new ZipFile(file)){
            if(BookSource.extension(name).equals("epub"))return epub(zip,result);
            ArrayList<ZipEntry> images=new ArrayList<>(),books=new ArrayList<>();
            Enumeration<? extends ZipEntry> en=zip.entries();
            while(en.hasMoreElements()){
                ZipEntry e=en.nextElement();String n=e.getName();
                if(e.isDirectory()||n.startsWith("__MACOSX/"))continue;
                if(BookSource.image(n))images.add(e);else if(BookSource.extension(n).equals("fb2"))books.add(e);
            }
            if(BookSource.extension(name).equals("zip")&&books.size()==1)
                return decode(fb2(BookSource.read(zip.getInputStream(books.get(0)),32*1024*1024),result));
            images.sort((a,b)->{int cmp=Integer.compare(coverRank(a.getName()),coverRank(b.getName()));return cmp!=0?cmp:BookSource.natural(a.getName(),b.getName());});
            for(int i=0;i<Math.min(8,images.size());i++)try{Bitmap b=decode(readImage(zip,images.get(i).getName()));if(b!=null)return b;}catch(IOException ignored){}
            return null;
        }
    }
    private static Bitmap file(BookSource source,Uri uri,String name,Result result) throws Exception {
        String ext=BookSource.extension(name);
        if(ext.equals("fb2"))return decode(fb2(BookSource.read(source.input(uri),32*1024*1024),result));
        if(ext.equals("epub")||BookSource.archive(name))return archive(source,uri,name,result);
        if(BookSource.image(name))return decode(BookSource.read(source.input(uri),MAX_IMAGE));
        if(ext.equals("pdf")){
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(source.copy(uri),ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer;try{renderer=new PdfRenderer(fd);}catch(Exception e){fd.close();throw e;}
            try(PdfRenderer pdf=renderer){
                    if(pdf.getPageCount()==0)return null;
                    try(PdfRenderer.Page pg=pdf.openPage(0)){
                        float s=(float)SIZE/Math.max(pg.getWidth(),pg.getHeight());
                        Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(pg.getWidth()*s)),Math.max(1,Math.round(pg.getHeight()*s)),Bitmap.Config.ARGB_8888);
                        b.eraseColor(Color.WHITE);pg.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return b;
                    }
            }
        }
        return null;
    }
    private static Bitmap folder(BookSource source,Uri tree,String id,int depth,Result result) throws Exception {
        if(depth>32)return null;
        ArrayList<BookSource.Child> children=new ArrayList<>();
        Uri childUri=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        try(Cursor q=source.ctx.getContentResolver().query(childUri,new String[]{"document_id","_display_name","mime_type"},null,null,null)){
            if(q==null)return null;
            while(q.moveToNext()){String name=q.getString(1);if(name!=null&&!name.startsWith("."))children.add(new BookSource.Child(q.getString(0),name,q.getString(2),""));}
        }
        children.sort((a,b)->{
            int x=BookSource.image(a.name)?coverRank(a.name):2,y=BookSource.image(b.name)?coverRank(b.name):2;
            return x!=y?Integer.compare(x,y):BookSource.natural(a.name,b.name);
        });
        for(BookSource.Child c:children){
            Uri uri=DocumentsContract.buildDocumentUriUsingTree(tree,c.id);
            try{
                Bitmap b=null;
                if(DocumentsContract.Document.MIME_TYPE_DIR.equals(c.mime))b=folder(source,tree,c.id,depth+1,result);
                else if(BookSource.image(c.name)||BookSource.archive(c.name))b=file(source,uri,c.name,result);
                if(b!=null)return b;
            }catch(Exception ignored){}
        }
        return null;
    }
    static Result extract(Context c,Uri uri,String name,boolean folder) throws Exception {
        Result result=new Result();
        try(BookSource source=new BookSource(c)){
            result.image=folder?folder(source,uri,DocumentsContract.getTreeDocumentId(uri),0,result):file(source,uri,name,result);
        }
        return result;
    }
}
