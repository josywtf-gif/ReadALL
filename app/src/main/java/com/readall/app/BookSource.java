package com.readall.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class BookSource implements Closeable {
    interface Page { Object load() throws Exception; }
    final ArrayList<Page> pages = new ArrayList<>();
    static final class Chapter {
        final String name; final int start,end;
        Chapter(String name,int start,int end){this.name=name;this.start=start;this.end=end;}
    }
    final ArrayList<Chapter> chapters = new ArrayList<>();
    static String chapterName(String path) {
        String[] parts=path.split("/");
        for(int i=0;i<parts.length;i++){
            String p=parts[i].replaceFirst("(?i)\\.(cbz|zip)$","");
            if(p.matches("[0-9]+"))parts[i]="Глава "+p.replaceFirst("^0+(?!$)","");
            else parts[i]=p;
        }
        return String.join(" / ",parts);
    }
    void chapter(String path,int start){if(pages.size()>start)chapters.add(new Chapter(chapterName(path.isEmpty()?"Страницы":path),start,pages.size()));}
    static int chapterIndex(List<Chapter> list,int page){
        for(int i=0;i<list.size();i++){Chapter c=list.get(i);if(page>=c.start&&page<c.end)return i;}
        return -1;
    }
    final ArrayList<AutoCloseable> handles = new ArrayList<>();
    final ArrayList<File> temp = new ArrayList<>();
    final Context ctx;
    private File pdfFile;
    private PDDocument textDocument;
    private boolean textUnavailable;
    Object loadPage(int index, boolean preferText) throws Exception {
        if(preferText && pdfFile!=null && !textUnavailable){
            try {
                if(textDocument==null){
                    PDFBoxResourceLoader.init(ctx.getApplicationContext());
                    textDocument=PDDocument.load(pdfFile,MemoryUsageSetting.setupTempFileOnly().setTempDir(ctx.getCacheDir()));
                    handles.add(textDocument);
                    if(!textDocument.getCurrentAccessPermission().canExtractContent())textUnavailable=true;
                }
                if(!textUnavailable && index<textDocument.getNumberOfPages()){
                    PDFTextStripper stripper=new PDFTextStripper();
                    stripper.setSortByPosition(true);
                    stripper.setLineSeparator("\n");stripper.setParagraphEnd("\n\n");
                    stripper.setStartPage(index+1);stripper.setEndPage(index+1);
                    String content=stripper.getText(textDocument).trim();
                    if(!content.isEmpty()){List<BookText.Block> blocks=BookText.plain(content,true);if(!blocks.isEmpty())return new BookText(blocks);}
                }
            }catch(Exception e){textUnavailable=true;android.util.Log.w("ReadALL", "PDF text unavailable; rendering original page",e);}
        }
        return pages.get(index).load();
    }
    final MangaCache cache;
    BookSource(Context c) {ctx=c;cache=new MangaCache(c);}
    static String extension(String s) {int i=s.lastIndexOf('.');return i<0?"":s.substring(i+1).toLowerCase(Locale.ROOT);}
    static boolean image(String s) {return Arrays.asList("jpg","jpeg","png","webp","bmp","gif").contains(extension(s));}
    static boolean archive(String s) {return Arrays.asList("cbz","zip").contains(extension(s));}
    static boolean supported(String s) {return image(s)||archive(s)||Arrays.asList("pdf","txt","epub","fb2").contains(extension(s));}
    static String name(Context c,Uri u) {
        try(Cursor q=c.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(q!=null&&q.moveToFirst()&&q.getString(0)!=null)return q.getString(0);
        }catch(Exception ignored){}
        return u.getLastPathSegment()==null?"Книга":u.getLastPathSegment();
    }
    static int natural(String a,String b) {
        int i=0,j=0;
        while(i<a.length()&&j<b.length()){
            char x=Character.toLowerCase(a.charAt(i)),y=Character.toLowerCase(b.charAt(j));
            if(x>='0'&&x<='9'&&y>='0'&&y<='9'){
                int ie=i,je=j;
                while(ie<a.length()&&a.charAt(ie)>='0'&&a.charAt(ie)<='9')ie++;
                while(je<b.length()&&b.charAt(je)>='0'&&b.charAt(je)<='9')je++;
                int iz=i,jz=j;while(iz<ie-1&&a.charAt(iz)=='0')iz++;while(jz<je-1&&b.charAt(jz)=='0')jz++;
                if(ie-iz!=je-jz)return Integer.compare(ie-iz,je-jz);
                int cmp=a.substring(iz,ie).compareTo(b.substring(jz,je));if(cmp!=0)return cmp;
                i=ie;j=je;
            }else{if(x!=y)return Character.compare(x,y);i++;j++;}
        }
        int cmp=Integer.compare(a.length()-i,b.length()-j);return cmp!=0?cmp:a.compareTo(b);
    }
    static BookSource open(Context c,Uri u,String filename,boolean folder) throws Exception {
        BookSource s=new BookSource(c);
        try {
            if(folder)s.folder(u,DocumentsContract.getTreeDocumentId(u),0,"");
            else s.add(u,filename);
            if(s.pages.isEmpty())throw new IOException("Нет поддерживаемых страниц");
            return s;
        }catch(Exception e){s.close();throw e;}
    }
    InputStream input(Uri u) throws IOException {
        InputStream in=ctx.getContentResolver().openInputStream(u);if(in==null)throw new IOException("Файл недоступен");return in;
    }
    File copy(Uri u) throws IOException {
        File f=File.createTempFile("readall-",".tmp",ctx.getCacheDir());temp.add(f);
        try(InputStream in=input(u);OutputStream out=new FileOutputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
        return f;
    }
    static class Child {String id,name,mime,stamp;Child(String i,String n,String m,String s){id=i;name=n;mime=m;stamp=s;}}
    ArrayList<Child> children(Uri tree,String id) throws Exception {
        String key=tree.toString()+"#"+id;
        byte[] stored=cache.index(key);
        if(stored!=null)try{
            JSONArray json=new JSONArray(new String(stored,java.nio.charset.StandardCharsets.UTF_8));
            ArrayList<Child> list=new ArrayList<>();
            for(int i=0;i<json.length();i++){JSONArray a=json.getJSONArray(i);list.add(new Child(a.getString(0),a.getString(1),a.getString(2),a.getString(3)));}
            return list;
        }catch(Exception ignored){}
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        ArrayList<Child> list=new ArrayList<>();
        try(Cursor q=ctx.getContentResolver().query(children,new String[]{"document_id","_display_name","mime_type","last_modified","_size"},null,null,null)){
            if(q==null)throw new IOException("Папка недоступна");
            while(q.moveToNext()){
                String name=q.getString(1);
                if(name!=null&&!name.startsWith(".")){
                    int modColumn=q.getColumnIndex("last_modified"),sizeColumn=q.getColumnIndex("_size");
                    long modified=modColumn<0?0:q.getLong(modColumn),size=sizeColumn<0?0:q.getLong(sizeColumn);
                    String stamp=modified+":"+size;
                    if(modified==0)stamp+=":"+System.currentTimeMillis()/MangaCache.INDEX_TTL;
                    list.add(new Child(q.getString(0),name,q.getString(2),stamp));
                }
            }
        }
        list.sort((a,b)->natural(a.name,b.name));
        JSONArray json=new JSONArray();
        for(Child ch:list)json.put(new JSONArray().put(ch.id).put(ch.name).put(ch.mime==null?"":ch.mime).put(ch.stamp));
        cache.putIndex(key,json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return list;
    }
    String stamp(Uri u){
        try(Cursor q=ctx.getContentResolver().query(u,new String[]{"last_modified","_size"},null,null,null)){
            if(q!=null&&q.moveToFirst()&&q.getLong(0)>0)return q.getLong(0)+":"+q.getLong(1);
        }catch(Exception ignored){}
        return Long.toString(System.currentTimeMillis()/MangaCache.INDEX_TTL);
    }
    File cached(Uri u,String stamp) throws IOException {
        return cache.obtain(u.toString()+"#"+stamp,()->input(u),temp);
    }
    void folder(Uri tree,String id,int depth,String path) throws Exception {
        if(depth>32)throw new IOException("Слишком много вложенных папок");
        ArrayList<Child> list=children(tree,id);
        int run=-1;
        for(Child ch:list){
            boolean dir=DocumentsContract.Document.MIME_TYPE_DIR.equals(ch.mime);
            String sub=path.isEmpty()?ch.name:path+"/"+ch.name;
            if(dir||archive(ch.name)){
                if(run>=0){chapter(path,run);run=-1;}
                if(dir)folder(tree,ch.id,depth+1,sub);
                else {int start=pages.size();add(DocumentsContract.buildDocumentUriUsingTree(tree,ch.id),ch.name,ch.stamp);chapter(sub,start);}
            }else if(image(ch.name)){
                if(run<0)run=pages.size();
                add(DocumentsContract.buildDocumentUriUsingTree(tree,ch.id),ch.name,ch.stamp);
            }
        }
        if(run>=0)chapter(path,run);
    }
    static Bitmap bitmap(InputStream in) throws IOException {
        Bitmap b=BitmapFactory.decodeStream(in);if(b==null)throw new IOException("Не удалось открыть изображение");return b;
    }
    static byte[] read(InputStream in,int max) throws IOException {
        try(InputStream src=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];int n;while((n=src.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Слишком большой текст");out.write(buf,0,n);}return out.toByteArray();
        }
    }
    static String decode(byte[] b) {
        if(b.length>=2&&(b[0]&255)==255&&(b[1]&255)==254)return new String(b,java.nio.charset.StandardCharsets.UTF_16LE).replace("\uFEFF","");
        if(b.length>=2&&(b[0]&255)==254&&(b[1]&255)==255)return new String(b,java.nio.charset.StandardCharsets.UTF_16BE).replace("\uFEFF","");
        String s=new String(b,java.nio.charset.StandardCharsets.UTF_8);
        if(s.indexOf('\uFFFD')>=0)s=new String(b,java.nio.charset.Charset.forName("windows-1251"));
        return s.replace("\uFEFF","");
    }
    void text(String content){structured(BookText.plain(content,false),true);}
    void addTextPages(List<BookText.Block> blocks){
        for(BookText part:BookText.paginate(blocks))pages.add(()->part);
    }
    void structured(List<BookText.Block> blocks,boolean indexChapters){
        if(!indexChapters){addTextPages(blocks);return;}
        ArrayList<BookText.Block> section=new ArrayList<>();String title=null;
        for(BookText.Block block:blocks){
            if(block.kind==BookText.Kind.HEADING){
                if(!section.isEmpty()){int start=pages.size();addTextPages(section);if(title!=null&&pages.size()>start)chapters.add(new Chapter(title,start,pages.size()));section.clear();}
                title=block.text;
            }
            section.add(block);
        }
        if(!section.isEmpty()){int start=pages.size();addTextPages(section);if(title!=null&&pages.size()>start)chapters.add(new Chapter(title,start,pages.size()));}
    }
    void add(Uri u,String n) throws Exception {add(u,n,null);}
    void add(Uri u,String n,String version) throws Exception {
        String ext=extension(n);
        if(image(n)){
            final String key=version==null?stamp(u):version;
            pages.add(()->{
                File f;
                try{f=cached(u,key);}catch(IOException e){try(InputStream in=input(u)){return bitmap(in);}}
                try(InputStream in=new FileInputStream(f)){return bitmap(in);}
            });return;
        }
        if(ext.equals("pdf")){
            pdfFile=copy(u);
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(pdfFile,ParcelFileDescriptor.MODE_READ_ONLY);
            final PdfRenderer pdf;try{pdf=new PdfRenderer(fd);}catch(Exception e){fd.close();throw e;}
            handles.add(pdf);
            for(int i=0;i<pdf.getPageCount();i++){final int index=i;pages.add(()->{
                try(PdfRenderer.Page pg=pdf.openPage(index)){
                    float scale=Math.min(3f,1800f/Math.max(pg.getWidth(),pg.getHeight()));
                    Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(pg.getWidth()*scale)),Math.max(1,(int)(pg.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                    b.eraseColor(Color.WHITE);pg.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);return b;
                }
            });}return;
        }
        if(ext.equals("txt")){text(decode(read(input(u),32*1024*1024)));return;}
        if(ext.equals("fb2")){
            structured(BookMarkup.fb2(read(input(u),32*1024*1024)),true);return;
        }
        if(archive(n)||ext.equals("epub")){
            File file;
            if(archive(n)){try{file=cached(u,version==null?stamp(u):version);}catch(IOException e){file=copy(u);}}
            else file=copy(u);
            ZipFile zip=new ZipFile(file);handles.add(zip);
            if(ext.equals("epub")){epub(zip);return;}
            if(ext.equals("zip")){
                ArrayList<ZipEntry> fb2=new ArrayList<>();Enumeration<? extends ZipEntry> files=zip.entries();
                while(files.hasMoreElements()){ZipEntry item=files.nextElement();if(!item.isDirectory()&&extension(item.getName()).equals("fb2"))fb2.add(item);}
                if(fb2.size()==1){structured(BookMarkup.fb2(read(zip.getInputStream(fb2.get(0)),32*1024*1024)),true);return;}
            }
            ArrayList<ZipEntry> entries=new ArrayList<>();Enumeration<? extends ZipEntry> en=zip.entries();
            while(en.hasMoreElements()){ZipEntry e=en.nextElement();if(!e.isDirectory()&&!e.getName().startsWith("__MACOSX/")&&image(e.getName()))entries.add(e);}
            entries.sort((a,b)->natural(a.getName(),b.getName()));
            for(ZipEntry e:entries)pages.add(()->{try(InputStream in=zip.getInputStream(e)){return bitmap(in);}});
            return;
        }
        throw new IOException("Формат не поддерживается");
    }
    static org.jsoup.nodes.Document xml(byte[] bytes) throws IOException {
        return org.jsoup.Jsoup.parse(new ByteArrayInputStream(bytes),null,"",org.jsoup.parser.Parser.xmlParser());
    }
    static List<org.jsoup.nodes.Element> elements(org.jsoup.nodes.Document d,String name){
        ArrayList<org.jsoup.nodes.Element> result=new ArrayList<>();
        for(org.jsoup.nodes.Element el:d.getAllElements()){
            String tag=el.normalName();int colon=tag.indexOf(':');if(colon>=0)tag=tag.substring(colon+1);
            if(tag.equalsIgnoreCase(name))result.add(el);
        }
        return result;
    }
    static byte[] entry(ZipFile z,String n) throws IOException {
        ZipEntry e=z.getEntry(n);if(e==null)throw new IOException("Повреждён EPUB: "+n);return read(z.getInputStream(e),8*1024*1024);
    }
    void epub(ZipFile z) throws Exception {
        org.jsoup.nodes.Document container=xml(entry(z,"META-INF/container.xml"));
        List<org.jsoup.nodes.Element> roots=elements(container,"rootfile");
        if(roots.isEmpty())throw new IOException("Нет оглавления EPUB");
        String opf=roots.get(0).attr("full-path");
        org.jsoup.nodes.Document doc=xml(entry(z,opf));
        HashMap<String,String> items=new HashMap<>();
        for(org.jsoup.nodes.Element el:elements(doc,"item"))items.put(el.attr("id"),el.attr("href"));
        List<org.jsoup.nodes.Element> spine=elements(doc,"itemref");
        for(int i=0;i<spine.size();i++){
            String href=items.get(spine.get(i).attr("idref"));if(href==null)continue;
            String path=new java.net.URI(null,null,"/"+opf,null).resolve(href).normalize().getPath().substring(1);
            List<BookText.Block> blocks=BookMarkup.epub(entry(z,path));
            int start=pages.size();int before=chapters.size();structured(blocks,true);
            if(chapters.size()==before&&pages.size()>start){String title="Раздел "+(i+1);chapters.add(new Chapter(title,start,pages.size()));}
        }
    }
    @Override public void close(){for(AutoCloseable c:handles)try{c.close();}catch(Exception ignored){}for(File f:temp)f.delete();}
}
