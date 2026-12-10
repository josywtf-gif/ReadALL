package com.readall.app;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
 int BG,PANEL,FG,MUTED,GREEN,LINE; Typeface uiFont; ReaderFonts readerFonts; String readerFont; int readerTheme; TextView fontButton; boolean dark; ArrayList<BookSource.Chapter> chapters=new ArrayList<>(); boolean inChapters;
 final ExecutorService io=Executors.newSingleThreadExecutor(),net=Executors.newSingleThreadExecutor(),coverIo=Executors.newSingleThreadExecutor();
 final Set<String> coverPending=new HashSet<>(),coverAttempted=new HashSet<>();
 final ArrayList<Book> books=new ArrayList<>();final ArrayList<String> shelves=new ArrayList<>();
 android.content.SharedPreferences prefs; LinearLayout root,grid,body; TextView pageLabel;
 String shelf="",query=""; Book active; BookSource source; int epoch,page,total,textSize=19;
 boolean rtl,light,checking,inSettings,reading,immersive,pdfText=true,textPage; File pending;
 TextView updateButton; ProgressBar updateProgress; String updateUrl,updateStatus; int updateVersion,downloadPercent; boolean downloading;
 LinearLayout readerTop,readerBottom; int renderId; ReaderTextView textReader; boolean previousTextEnd; WindowInsetsCompat readerInsets;
 static class Book {
  String id,uri,title,file,shelf,author; boolean folder; int page,total,scroll,textOffset,coverVersion; long last;
  Book(JSONObject j){id=j.optString("id");uri=j.optString("uri");title=j.optString("title");author=j.optString("author");coverVersion=j.optInt("coverVersion");file=j.optString("file");shelf=j.optString("shelf");folder=j.optBoolean("folder");page=j.optInt("page");total=j.optInt("total");scroll=j.optInt("scroll");textOffset=j.optInt("textOffset",-1);last=j.optLong("last");}
  JSONObject json()throws JSONException{return new JSONObject().put("id",id).put("uri",uri).put("title",title).put("author",author).put("coverVersion",coverVersion).put("file",file).put("shelf",shelf).put("folder",folder).put("page",page).put("total",total).put("scroll",scroll).put("textOffset",textOffset).put("last",last);}
 }
 @Override public void onCreate(Bundle b){prefs=getSharedPreferences("readall",Context.MODE_PRIVATE);setTheme(prefs.getBoolean("dark",false)?R.style.AppThemeDark:R.style.AppTheme);super.onCreate(b);uiFont=Typeface.SANS_SERIF;readerFonts=new ReaderFonts(this);readerFont=prefs.getString("readerFont",ReaderFonts.DEFAULT);try{JSONArray a=new JSONArray(prefs.getString("books","[]"));for(int i=0;i<a.length();i++)books.add(new Book(a.getJSONObject(i)));a=new JSONArray(prefs.getString("shelves","[]"));for(int i=0;i<a.length();i++)shelves.add(a.getString(i));}catch(Exception ignored){}rtl=prefs.getBoolean("rtl",false);pdfText=prefs.getBoolean("pdfText",true);dark=prefs.getBoolean("dark",false);readerTheme=Math.max(0,Math.min(2,prefs.getInt("readerTheme",dark?1:0)));light=!dark;palette();textSize=prefs.getInt("size",19);if(b!=null&&b.getBoolean("settings"))settings();else library();}
 void save(){try{JSONArray a=new JSONArray(),s=new JSONArray();for(Book b:books)a.put(b.json());for(String sh:shelves)s.put(sh);prefs.edit().putString("books",a.toString()).putString("shelves",s.toString()).putBoolean("rtl",rtl).putBoolean("pdfText",pdfText).putBoolean("dark",dark).putString("readerFont",readerFont).putInt("readerTheme",readerTheme).putInt("size",textSize).apply();}catch(Exception ignored){}}
 boolean darkPalette(){return reading?readerTheme==1:dark;}
 void palette(){
  boolean night=darkPalette(),sepia=reading&&readerTheme==2;
  BG=sepia?0xfff3e5c9:night?0xff101010:0xfffafafa;
  PANEL=sepia?0xffe6d5b5:night?0xff1d1d1d:0xffefefef;
  FG=sepia?0xff493723:night?0xffeeeeee:0xff181818;
  MUTED=sepia?0xff756048:night?0xffaaaaaa:0xff626262;
  LINE=sepia?0xffc7b28e:night?0xff414141:0xffd3d3d3;GREEN=FG;
  getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));getWindow().getDecorView().setBackgroundColor(BG);
  applyReaderBars();
 }
 AlertDialog.Builder dialog(){return new AlertDialog.Builder(new ContextThemeWrapper(this,reading&&readerTheme==2?R.style.ReadAllDialogSepia:darkPalette()?R.style.ReadAllDialogDark:R.style.ReadAllDialog));}
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 Drawable bg(int c){return PixelUi.frame(this,c,c==FG?FG:LINE);}
 Drawable buttonBg(int c){return PixelUi.button(this,c,c==FG?FG:LINE,c==FG?FG:BG);}
 void pixelProgress(ProgressBar p){p.setProgressDrawable(PixelUi.progress(this,FG,LINE));}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView text(String s,int size,int c){TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(size);t.setTypeface(uiFont);return t;}
 TextView btn(String s,Runnable r){TextView t=text(s,15,GREEN);t.setGravity(Gravity.CENTER);t.setPadding(dp(13),dp(10),dp(13),dp(10));t.setMinHeight(dp(48));t.setBackground(buttonBg(PANEL));t.setTag("reader-button");t.setOnClickListener(v->r.run());return t;}
 void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,l.getOrientation()==LinearLayout.VERTICAL?new LinearLayout.LayoutParams(1,dp(n)):new LinearLayout.LayoutParams(dp(n),1));}
 void weight(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
 void screen(){readerInsets=null;fontButton=null;updateButton=null;updateProgress=null;reading=false;immersive=false;textPage=false;textReader=null;previousTextEnd=false;readerTop=null;readerBottom=null;palette();root=col();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(12),dp(16),dp(12));setContentView(root);root.setFocusableInTouchMode(true);root.requestFocus();root.setAlpha(0f);root.setTranslationY(dp(8));root.animate().alpha(1f).translationY(0f).setDuration(180).start();}
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 void closeReader(){save();active=null;inChapters=false;chapters.clear();epoch++;io.execute(()->{if(source!=null){source.close();source=null;}});}
 void library(){closeReader();inSettings=false;screen();LinearLayout bar=row();LinearLayout heading=col();TextView title=text("ReadALL",32,FG);title.setTypeface(uiFont,Typeface.BOLD);heading.addView(title);heading.addView(text("Библиотека",14,MUTED));weight(bar,heading);ImageButton gear=new ImageButton(this);gear.setImageResource(R.drawable.ic_settings);gear.setColorFilter(FG);gear.setBackground(buttonBg(PANEL));gear.setPadding(dp(13),dp(13),dp(13),dp(13));gear.setContentDescription("Настройки");gear.setOnClickListener(v->settings());bar.addView(gear,new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(bar);gap(root,16);
  EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTypeface(uiFont);search.setHint("Поиск по библиотеке");search.setHintTextColor(MUTED);search.setTextColor(FG);search.setPadding(dp(14),0,dp(14),0);search.setBackground(bg(PANEL));search.setText(query);root.addView(search,new LinearLayout.LayoutParams(-1,dp(48)));
  gap(root,12);HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);LinearLayout tabs=row();hs.addView(tabs);ArrayList<String> names=new ArrayList<>();names.add("");names.addAll(shelves);for(String sh:names){TextView tab=btn(sh.isEmpty()?"Все":sh,()->{shelf=sh;library();});if(sh.equals(shelf)){tab.setBackground(buttonBg(GREEN));tab.setTextColor(BG);}if(!sh.isEmpty())tab.setOnLongClickListener(v->{editShelf(sh);return true;});tabs.addView(tab);gap(tabs,7);}tabs.addView(btn("+ Полка",()->editShelf(null)));root.addView(hs);gap(root,12);
  ScrollView sc=new ScrollView(this);grid=col();sc.addView(grid);sc.setPadding(0,0,0,dp(88));sc.setClipToPadding(false);FrameLayout libraryContent=new FrameLayout(this);libraryContent.addView(sc,new FrameLayout.LayoutParams(-1,-1));ImageButton fab=new ImageButton(this);fab.setImageResource(R.drawable.ic_add);fab.setColorFilter(BG);fab.setPadding(dp(16),dp(16),dp(16),dp(16));fab.setContentDescription("Добавить книгу или мангу");fab.setBackground(buttonBg(FG));fab.setOnClickListener(v->dialog().setTitle("Добавить в библиотеку").setItems(new String[]{"Книга или файл","Папка манги"},(d,i)->pick(i==1)).show());FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(dp(60),dp(60),Gravity.BOTTOM|Gravity.END);fp.setMargins(dp(12),dp(12),dp(6),dp(12));libraryContent.addView(fab,fp);root.addView(libraryContent,new LinearLayout.LayoutParams(-1,0,1));draw();requestCovers();search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();draw();}public void afterTextChanged(Editable e){}});
 }
 void editShelf(String old){EditText e=new EditText(this);e.setSingleLine(true);e.setHint("Название полки");if(old!=null)e.setText(old);AlertDialog.Builder d=dialog().setTitle(old==null?"Новая полка":"Изменить полку").setView(e).setPositiveButton("Сохранить",(x,y)->{String n=e.getText().toString().trim();if(n.isEmpty()||shelves.contains(n)&&!n.equals(old))return;if(old==null)shelves.add(n);else{shelves.set(shelves.indexOf(old),n);for(Book b:books)if(b.shelf.equals(old))b.shelf=n;}shelf=n;save();library();}).setNegativeButton("Отмена",null);if(old!=null)d.setNeutralButton("Удалить",(x,y)->{shelves.remove(old);for(Book b:books)if(b.shelf.equals(old))b.shelf="";shelf="";save();library();});d.show();}
 File cover(Book b){return new File(getFilesDir(),"cover-"+b.id+".jpg");}
 void requestCovers(){
  for(Book b:books){
   if(b.coverVersion==BookCover.VERSION||coverPending.contains(b.id)||coverAttempted.contains(b.id))continue;
   coverPending.add(b.id);coverAttempted.add(b.id);
   final File destination=cover(b);
   coverIo.execute(()->{
    BookCover.Result result=null;File temporary=null;boolean success=false;
    try{
     result=BookCover.extract(getApplicationContext(),Uri.parse(b.uri),b.file,b.folder);
     if(result.image!=null){
      temporary=File.createTempFile("readall-cover-",".jpg",getFilesDir());
      try(FileOutputStream out=new FileOutputStream(temporary)){if(!result.image.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException("Cover compression failed");}
     }
     success=true;
    }catch(Exception e){android.util.Log.w("ReadALL","Cover unavailable",e);}
    finally{if(result!=null&&result.image!=null)result.image.recycle();}
    final BookCover.Result data=result;final File staged=temporary;final boolean ready=success;
    runOnUiThread(()->{
     coverPending.remove(b.id);
     if(isDestroyed()||!books.contains(b)||!ready){if(staged!=null)staged.delete();return;}
     if(staged!=null&&!staged.renameTo(destination)){staged.delete();return;}
     if(staged==null)destination.delete();
     b.coverVersion=BookCover.VERSION;
     b.author=data.author;
     if(!b.folder&&!data.title.isEmpty()&&b.title.equals(b.file.replaceFirst("\\.[^.]+$","")))b.title=data.title;
     save();if(active==null&&!inSettings&&grid!=null&&grid.isAttachedToWindow())draw();
    });
   });
  }
 }
 void draw(){grid.removeAllViews();ArrayList<Book> list=new ArrayList<>();for(Book b:books)if((shelf.isEmpty()||b.shelf.equals(shelf))&&(b.title+" "+b.author).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))list.add(b);list.sort((a,b)->{int c=Long.compare(b.last,a.last);return c==0?BookSource.natural(a.title,b.title):c;});
  if(list.isEmpty()){TextView e=text("Здесь пока нет книг\n\nДобавь книгу или папку с мангой",17,MUTED);e.setGravity(Gravity.CENTER);e.setPadding(0,dp(55),0,0);grid.addView(e);return;}
  int cols=Math.max(2,Math.min(5,getResources().getConfiguration().screenWidthDp/150));LinearLayout r=null;
  for(int i=0;i<list.size();i++){if(i%cols==0){r=row();r.setGravity(Gravity.TOP);grid.addView(r);gap(grid,15);}Book b=list.get(i);LinearLayout tile=col();tile.setPadding(dp(5),0,dp(5),0);r.addView(tile,new LinearLayout.LayoutParams(0,-2,1));FrameLayout art=new FrameLayout(this);art.setBackground(bg(PANEL));art.setPadding(dp(3),dp(3),dp(3),dp(3));tile.addView(art,new LinearLayout.LayoutParams(-1,dp(172)));Bitmap bmp=cover(b).exists()?BitmapFactory.decodeFile(cover(b).getPath()):null;if(bmp!=null){ImageView im=new ImageView(this);im.setScaleType(ImageView.ScaleType.FIT_CENTER);im.setImageBitmap(bmp);art.addView(im,new FrameLayout.LayoutParams(-1,-1));}else{LinearLayout placeholder=col();placeholder.setGravity(Gravity.CENTER);placeholder.setPadding(dp(10),dp(24),dp(10),dp(12));TextView t=text(b.title,18,FG);t.setTypeface(Typeface.SERIF,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setMaxLines(4);t.setEllipsize(TextUtils.TruncateAt.END);placeholder.addView(t);if(!b.author.isEmpty()){gap(placeholder,8);TextView author=text(b.author,12,MUTED);author.setGravity(Gravity.CENTER);author.setMaxLines(2);author.setEllipsize(TextUtils.TruncateAt.END);placeholder.addView(author);}art.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));}TextView tag=text(b.folder?"МАНГА":BookSource.extension(b.file).toUpperCase(Locale.ROOT),11,FG);tag.setBackground(bg(BG));tag.setPadding(dp(8),dp(4),dp(8),dp(4));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);p.setMargins(dp(6),dp(6),0,0);art.addView(tag,p);gap(tile,6);TextView t=text(b.title,15,FG);t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);tile.addView(t);if(!b.author.isEmpty()){TextView author=text(b.author,12,MUTED);author.setMaxLines(1);author.setEllipsize(TextUtils.TruncateAt.END);tile.addView(author);}tile.addView(text(b.total>0?((b.page+1)*100L/b.total)+"%":"Не начато",12,MUTED));if(b.total>0){ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(b.total);progress.setProgress(b.page+1);pixelProgress(progress);tile.addView(progress,new LinearLayout.LayoutParams(-1,dp(6)));}tile.setOnClickListener(v->open(b));tile.setOnLongClickListener(v->{menu(b);return true;});}
  for(int i=0;i<(cols-list.size()%cols)%cols;i++)r.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
 }
 void menu(Book b){dialog().setTitle(b.title).setItems(new String[]{"Переименовать","Переместить на полку","Начать сначала","Удалить из библиотеки"},(d,i)->{if(i==0){EditText e=new EditText(this);e.setText(b.title);dialog().setTitle("Название").setView(e).setPositiveButton("Сохранить",(x,y)->{String n=e.getText().toString().trim();if(!n.isEmpty()){b.title=n;save();draw();}}).setNegativeButton("Отмена",null).show();}else if(i==1){ArrayList<String> a=new ArrayList<>();a.add("Без полки");a.addAll(shelves);dialog().setItems(a.toArray(new String[0]),(x,y)->{b.shelf=y==0?"":shelves.get(y-1);save();draw();}).show();}else if(i==2){b.page=0;b.scroll=0;b.textOffset=0;open(b,false);}else dialog().setMessage("Удалить запись? Оригинал останется на устройстве.").setPositiveButton("Удалить",(x,y)->{books.remove(b);cover(b).delete();try{getContentResolver().releasePersistableUriPermission(Uri.parse(b.uri),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}save();draw();}).setNegativeButton("Отмена",null).show();}).show();}
 void pick(boolean folder){Intent i=new Intent(folder?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_OPEN_DOCUMENT);if(!folder){i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);}i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,folder?11:10);}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==12){if(pending!=null&&getPackageManager().canRequestPackageInstalls())install(pending);return;}if(result!=RESULT_OK||data==null)return;if(request==10||request==11){ClipData c=data.getClipData();if(c!=null&&request==10){for(int i=0;i<c.getItemCount();i++)add(c.getItemAt(i).getUri(),false,data.getFlags());}else if(data.getData()!=null)add(data.getData(),request==11,data.getFlags());save();library();}}
 void add(Uri u,boolean folder,int flags){for(Book b:books)if(b.uri.equals(u.toString()))return;String n=BookSource.name(this,u);if(folder){try{n=BookSource.name(this,android.provider.DocumentsContract.buildDocumentUriUsingTree(u,android.provider.DocumentsContract.getTreeDocumentId(u)));}catch(Exception ignored){}}if(!folder&&!BookSource.supported(n)){toast("Формат не поддерживается: "+n);return;}try{getContentResolver().takePersistableUriPermission(u,flags&Intent.FLAG_GRANT_READ_URI_PERMISSION);JSONObject j=new JSONObject().put("id",UUID.randomUUID().toString()).put("uri",u.toString()).put("title",folder?n:n.replaceFirst("\\.[^.]+$","")).put("file",n).put("folder",folder).put("shelf",shelf);books.add(new Book(j));}catch(Exception e){toast("Не удалось получить постоянный доступ");}}
 void open(Book b){open(b,true);}
 void open(Book b,boolean select){closeReader();active=b;page=Math.max(0,b.page);total=0;screen();LinearLayout bar=row();bar.addView(btn("‹",this::library));gap(bar,10);weight(bar,text(b.title,18,FG));bar.addView(btn("Aa",this::options));root.addView(bar);gap(root,10);body=col();body.setGravity(Gravity.CENTER);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));body.addView(text("Открываем…",16,MUTED));gap(root,10);LinearLayout controls=row();controls.addView(btn("‹",()->move(rtl?1:-1)));pageLabel=text("—",15,GREEN);pageLabel.setGravity(Gravity.CENTER);weight(controls,pageLabel);pageLabel.setOnClickListener(v->jump());controls.addView(btn("›",()->move(rtl?-1:1)));root.addView(controls);int g=epoch;
  io.execute(()->{try{source=BookSource.open(this,Uri.parse(b.uri),b.file,b.folder);int n=source.pages.size();ArrayList<BookSource.Chapter> index=new ArrayList<>(source.chapters);runOnUiThread(()->{if(g!=epoch)return;total=n;page=Math.min(page,n-1);chapters=index;if(b.folder&&select&&!chapters.isEmpty())chapterScreen();else enterReader(page,true);});}catch(Exception e){runOnUiThread(()->{if(g==epoch){toast("Ошибка: "+e.getMessage());library();}});}});
 }
  void chapterScreen(){
  if(active==null)return;inChapters=true;screen();LinearLayout bar=row();bar.addView(btn("‹",this::library));gap(bar,12);TextView title=text(active.title,24,FG);title.setTypeface(uiFont,Typeface.BOLD);weight(bar,title);root.addView(bar);gap(root,10);root.addView(text(chapters.size()+" разделов · "+total+" страниц",14,MUTED));gap(root,15);
  root.addView(btn(active.total>0?"Продолжить чтение":"Начать чтение",()->enterReader(page,true)));gap(root,18);TextView h=text("Главы",22,FG);h.setTypeface(uiFont,Typeface.BOLD);root.addView(h);gap(root,8);
  ScrollView sc=new ScrollView(this);LinearLayout list=col();sc.addView(list);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
  for(BookSource.Chapter c:chapters){LinearLayout item=row();item.setPadding(dp(6),dp(14),dp(6),dp(14));LinearLayout info=col();TextView name=text(c.name,18,FG);name.setTypeface(uiFont,Typeface.BOLD);info.addView(name);info.addView(text((c.end-c.start)+" стр."+(page>=c.start&&page<c.end&&active.total>0?" · Текущая глава":""),13,MUTED));weight(item,info);item.addView(text("›",24,MUTED));list.addView(item);item.setOnClickListener(v->enterReader(c.start,false));View line=new View(this);line.setBackgroundColor(LINE);list.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));}
 }
 void enterReader(int target,boolean restore){
  if(active==null)return;inChapters=false;page=target;if(!restore){active.scroll=0;active.textOffset=0;}screen();reading=true;palette();root.setBackgroundColor(BG);root.setPadding(0,0,0,0);
  readerTop=row();readerTop.setPadding(dp(12),dp(10),dp(12),dp(10));readerTop.addView(btn("‹",()->{if(!chapters.isEmpty())chapterScreen();else library();}));gap(readerTop,10);
  TextView heading=text(active.title,18,FG);heading.setTypeface(uiFont,Typeface.BOLD);heading.setMaxLines(1);heading.setEllipsize(TextUtils.TruncateAt.END);weight(readerTop,heading);
  if(!chapters.isEmpty())readerTop.addView(btn("Главы",this::chapterScreen));gap(readerTop,5);readerTop.addView(btn("Aa",this::options));root.addView(readerTop);
  body=col();body.setGravity(Gravity.CENTER);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
  readerBottom=row();readerBottom.setPadding(dp(12),dp(10),dp(12),dp(10));readerBottom.addView(btn("‹",()->move(rtl?1:-1)));pageLabel=text("—",14,FG);pageLabel.setGravity(Gravity.CENTER);weight(readerBottom,pageLabel);pageLabel.setOnClickListener(v->jump());readerBottom.addView(btn("›",()->move(rtl?-1:1)));root.addView(readerBottom);
  ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{readerInsets=insets;applyTextSafeArea();return insets;});
  readerInsets=ViewCompat.getRootWindowInsets(root);ViewCompat.requestApplyInsets(root);show(restore);
 }
 void toggleReaderChrome(){
  if(!reading)return;immersive=!immersive;
  readerTop.setVisibility(immersive?View.GONE:View.VISIBLE);readerBottom.setVisibility(immersive?View.GONE:View.VISIBLE);
  applyReaderBars();applyTextSafeArea();ViewCompat.requestApplyInsets(root);
 }
 void applyTextSafeArea(){
  if(!reading||body==null)return;
  int left=0,top=0,right=0,bottom=0;
  if(immersive&&textPage){
   WindowInsetsCompat insets=readerInsets!=null?readerInsets:ViewCompat.getRootWindowInsets(root);
   if(insets!=null){
    Insets cutout=insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout());
    Insets status=insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars());
    left=cutout.left;right=cutout.right;top=Math.max(cutout.top,status.top);bottom=cutout.bottom;
   }
  }
  if(body.getPaddingLeft()!=left||body.getPaddingTop()!=top||body.getPaddingRight()!=right||body.getPaddingBottom()!=bottom)body.setPadding(left,top,right,bottom);
 }
 void applyReaderBars(){
  Window window=getWindow();
  boolean full=reading&&immersive;
  WindowManager.LayoutParams attrs=window.getAttributes();
  int cutout=full?WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES:WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
  if(attrs.layoutInDisplayCutoutMode!=cutout){attrs.layoutInDisplayCutoutMode=cutout;window.setAttributes(attrs);}
  WindowCompat.setDecorFitsSystemWindows(window,!full);
  window.setStatusBarContrastEnforced(!full);window.setNavigationBarContrastEnforced(!full);
  window.setStatusBarColor(full?Color.TRANSPARENT:BG);window.setNavigationBarColor(full?Color.TRANSPARENT:BG);
  WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(window,window.getDecorView());
  bars.setAppearanceLightStatusBars(!darkPalette());bars.setAppearanceLightNavigationBars(!darkPalette());
  if(full){bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);bars.hide(WindowInsetsCompat.Type.systemBars());}
  else bars.show(WindowInsetsCompat.Type.systemBars());
 }
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&reading&&immersive)applyReaderBars();}
 void options(){LinearLayout l=col();l.setPadding(dp(20),dp(8),dp(20),dp(8));
  l.addView(text("Оформление чтения",15,FG));gap(l,8);
  LinearLayout themes=row();String[] themeNames={"Белая","Чёрная","Сепия"};int[] themeBg={0xfffafafa,0xff101010,0xfff3e5c9},themeFg={0xff181818,0xffeeeeee,0xff493723};int[] choice={readerTheme};TextView[] swatches=new TextView[3];
  Runnable select=()->{for(int j=0;j<3;j++){swatches[j].setText((choice[0]==j?"✓ ":"")+themeNames[j]);swatches[j].setBackground(PixelUi.frame(this,themeBg[j],choice[0]==j?themeFg[j]:0xff999999));}};
  for(int j=0;j<3;j++){final int mode=j;TextView v=text(themeNames[j],13,themeFg[j]);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));v.setPadding(dp(3),dp(6),dp(3),dp(6));v.setOnClickListener(w->{choice[0]=mode;select.run();});swatches[j]=v;weight(themes,v);if(j<2)gap(themes,6);}select.run();l.addView(themes);gap(l,14);Switch direction=new Switch(this);direction.setText("Справа налево");direction.setChecked(rtl);l.addView(direction);boolean pdf=active!=null&&"pdf".equals(BookSource.extension(active.file));Switch reflow=new Switch(this);reflow.setText("PDF как обычный текст");reflow.setChecked(pdfText);if(pdf)l.addView(reflow);TextView label=text("Размер текста: "+textSize,15,FG);l.addView(label);SeekBar size=new SeekBar(this);size.setMax(20);size.setProgress(textSize-12);size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean u){label.setText("Размер текста: "+(p+12));}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});l.addView(size);dialog().setTitle("Чтение").setView(l).setNeutralButton("Шрифт",(d,i)->{applyReadingOptions(choice[0],direction.isChecked(),size.getProgress()+12,pdf,reflow.isChecked());pickReaderFont();}).setPositiveButton("Готово",(d,i)->applyReadingOptions(choice[0],direction.isChecked(),size.getProgress()+12,pdf,reflow.isChecked())).show();}
 void applyReadingOptions(int theme,boolean direction,int size,boolean pdf,boolean reflow){
  boolean changed=pdf&&pdfText!=reflow,layoutChanged=rtl!=direction||textSize!=size||changed;
  readerTheme=theme;rtl=direction;textSize=size;if(pdf)pdfText=reflow;
  if(changed&&active!=null){active.scroll=0;active.textOffset=0;}
  if(reading){
   palette();root.setBackgroundColor(BG);body.setBackgroundColor(BG);recolorReaderBar(readerTop);recolorReaderBar(readerBottom);
   if(textReader!=null)textReader.setReadingColor(FG);
  }
  save();if(total>0&&layoutChanged)show(!changed);
 }
 void recolorReaderBar(LinearLayout bar){
  if(bar==null)return;bar.setBackgroundColor(BG);
  for(int i=0;i<bar.getChildCount();i++){View v=bar.getChildAt(i);if(v instanceof TextView){TextView t=(TextView)v;t.setTextColor(FG);if("reader-button".equals(t.getTag()))t.setBackground(buttonBg(PANEL));}}
 }
 void jump(){if(total==0)return;EditText e=new EditText(this);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setText(""+(page+1));dialog().setTitle("Страница (1–"+total+")").setView(e).setPositiveButton("Перейти",(d,i)->{try{page=Math.max(0,Math.min(total-1,Integer.parseInt(e.getText().toString())-1));active.scroll=0;active.textOffset=0;previousTextEnd=false;show(false);}catch(Exception ignored){}}).setNegativeButton("Отмена",null).show();}
 void move(int delta){if(active==null)return;if(textReader!=null&&textReader.turn(delta))return;if(page+delta<0||page+delta>=total)return;previousTextEnd=textReader!=null&&delta<0;page+=delta;active.scroll=0;active.textOffset=previousTextEnd?Integer.MAX_VALUE:0;show(false);}
 void show(boolean restore){if(active==null||total==0)return;Book b=active;int g=epoch,index=page,scroll=restore?b.scroll:0,request=++renderId;boolean preferText=pdfText;textPage=false;textReader=null;int offset=previousTextEnd?Integer.MAX_VALUE:(restore?b.textOffset:0);previousTextEnd=false;b.page=index;b.total=total;b.last=System.currentTimeMillis();save();int ci=BookSource.chapterIndex(chapters,index);String progress=(index+1)+" / "+total+"  ·  "+((index+1)*100L/total)+"%";if(ci>=0){BookSource.Chapter c=chapters.get(ci);progress=(index-c.start+1)+" / "+(c.end-c.start)+" · "+(ci+1)+"/"+chapters.size()+" глав";}pageLabel.setText(progress);body.removeAllViews();applyTextSafeArea();body.addView(text("Загрузка…",15,MUTED));
  io.execute(()->{try{if(source==null)return;Object p=source.loadPage(index,preferText);runOnUiThread(()->{if(g!=epoch||page!=index||inChapters||request!=renderId){if(p instanceof Bitmap)((Bitmap)p).recycle();return;}render(p,b,index,scroll,offset);});}catch(Exception e){runOnUiThread(()->{if(g==epoch&&page==index&&!inChapters&&request==renderId){body.removeAllViews();body.addView(text("Не удалось открыть страницу",16,MUTED));}});}});
 }
 void render(Object p,Book b,int index,int scroll,int offset){
  body.removeAllViews();body.setBackgroundColor(BG);textPage=!(p instanceof Bitmap);textReader=null;applyTextSafeArea();
  if(p instanceof Bitmap){
   b.textOffset=-1;
   ReaderImageView im=new ReaderImageView(this,(Bitmap)p,scroll,rtl,new ReaderImageView.Actions(){
    public void toggle(){toggleReaderChrome();}
    public void turn(int direction){move(direction);}
    public void position(int offset){if(active==b&&page==index&&!inChapters)b.scroll=offset;}
   });
   body.addView(im,new LinearLayout.LayoutParams(-1,-1));im.setAlpha(.65f);im.animate().alpha(1f).setDuration(150).start();
  }else{
   textReader=new ReaderTextView(this,(BookText)p,readerFonts.typeface(readerFont),textSize,FG,offset,scroll,rtl,new ReaderTextView.Actions(){
    public void toggle(){toggleReaderChrome();}
    public void turn(int direction){move(direction);}
    public void position(int character,int subPage,int subCount){
     if(active==b&&page==index&&!inChapters){b.textOffset=character;b.scroll=0;pageLabel.setText((index+1)+" / "+total+" · "+subPage+"/"+subCount);save();}
    }
   });
   body.addView(textReader,new LinearLayout.LayoutParams(-1,-1));textReader.setAlpha(.75f);textReader.animate().alpha(1f).setDuration(150).start();
  }
 }
 void switchTheme(boolean value){if(dark==value)return;if(checking||downloading){toast("Дождитесь окончания обновления");return;}dark=value;save();recreate();}
 @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putBoolean("settings",inSettings);}
 void settings(){
  closeReader();inSettings=true;screen();LinearLayout bar=row();bar.addView(btn("‹",this::library));gap(bar,12);weight(bar,text("Настройки",26,FG));root.addView(bar);gap(root,16);
  ScrollView sc=new ScrollView(this);LinearLayout content=col();sc.addView(content);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
  TextView brand=text("ReadALL",30,FG);brand.setTypeface(uiFont,Typeface.BOLD);content.addView(brand);
  try{content.addView(text("Версия "+getPackageManager().getPackageInfo(getPackageName(),0).versionName,14,MUTED));}catch(Exception ignored){}
  gap(content,20);content.addView(text("Оформление приложения",18,FG));gap(content,8);LinearLayout themes=row();TextView white=btn("Белая",()->switchTheme(false)),black=btn("Чёрная",()->switchTheme(true));TextView selected=dark?black:white;selected.setBackground(buttonBg(FG));selected.setTextColor(BG);weight(themes,white);gap(themes,8);weight(themes,black);content.addView(themes);gap(content,20);
  content.addView(text("Шрифт чтения",18,FG));gap(content,8);fontButton=btn(readerFonts.name(readerFont)+"  ›",this::pickReaderFont);content.addView(fontButton);gap(content,24);
  content.addView(btn("Очистить кеш манги",()->dialog().setTitle("Очистить кеш?").setMessage("Скачанные копии и индекс глав будут удалены. Книги и прогресс останутся.").setPositiveButton("Очистить",(d,i)->io.execute(()->{new MangaCache(this).clear();runOnUiThread(()->toast("Кеш очищен"));})).setNegativeButton("Отмена",null).show()));gap(content,12);
  content.addView(btn("GitHub",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/josywtf-gif/ReadALL")))));gap(content,15);content.addView(text("Устанавливай APK только из официального репозитория ReadALL.",14,MUTED));
  gap(root,12);updateButton=btn("Проверить обновление",this::updateAction);updateButton.setBackground(buttonBg(FG));updateButton.setTextColor(BG);root.addView(updateButton);
  updateProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);updateProgress.setMax(100);pixelProgress(updateProgress);root.addView(updateProgress,new LinearLayout.LayoutParams(-1,dp(5)));refreshUpdate();
 }
 void pickReaderFont(){
  java.util.List<ReaderFonts.Entry> fonts=readerFonts.entries();
  if(fonts.isEmpty()){toast("Каталог шрифтов недоступен");return;}
  ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(LINE));list.setDividerHeight(dp(1));
  final int[] selected={0};
  BaseAdapter adapter=new BaseAdapter(){
   public int getCount(){return fonts.size();}
   public Object getItem(int position){return fonts.get(position);}
   public long getItemId(int position){return position;}
   public View getView(int position,View convertView,android.view.ViewGroup parent){
    LinearLayout item;
    if(convertView instanceof LinearLayout)item=(LinearLayout)convertView;
    else{item=col();item.setPadding(dp(12),dp(12),dp(12),dp(12));item.addView(text("",15,FG));TextView sample=text("",18,FG);sample.setMaxLines(4);sample.setLineSpacing(dp(3),1.08f);sample.setEllipsize(TextUtils.TruncateAt.END);item.addView(sample);}
    ReaderFonts.Entry entry=fonts.get(position);boolean current=entry.id.equals(readerFont);
    TextView label=(TextView)item.getChildAt(0),sample=(TextView)item.getChildAt(1);
    label.setText((current?"■  ":"□  ")+entry.name);label.setTextColor(FG);
    sample.setText(ReaderFonts.SAMPLE);sample.setTypeface(readerFonts.typeface(entry.id));sample.setTextSize(textSize);sample.setTextColor(FG);
    item.setBackgroundColor(current?PANEL:BG);return item;
   }
  };
  list.setAdapter(adapter);for(int i=0;i<fonts.size();i++)if(fonts.get(i).id.equals(readerFont)){selected[0]=i;break;}
  LinearLayout wrap=col();wrap.setBackgroundColor(BG);wrap.setPadding(dp(8),0,dp(8),0);
  TextView info=text(fonts.size()+" шрифтов · предпросмотр текста",14,MUTED);info.setPadding(dp(8),dp(8),dp(8),dp(8));wrap.addView(info);
  int height=Math.max(dp(160),Math.min(dp(490),(int)(getResources().getDisplayMetrics().heightPixels*.60f)));
  wrap.addView(list,new LinearLayout.LayoutParams(-1,height));
  AlertDialog d=dialog().setTitle("Шрифт чтения").setView(wrap).setNegativeButton("Закрыть",null).create();
  list.setOnItemClickListener((parent,view,position,id)->{
   readerFont=fonts.get(position).id;save();
   if(fontButton!=null)fontButton.setText(readerFonts.name(readerFont)+"  ›");
   d.dismiss();if(reading&&active!=null&&total>0)show(true);
  });d.show();list.setSelection(selected[0]);
 }
 void refreshUpdate(){
  if(!inSettings||updateButton==null||updateProgress==null)return;
  String label;
  if(downloading)label=downloadPercent<0?"Скачивание…":"Скачивание… "+downloadPercent+"%";
  else if(checking)label="Проверяем обновление…";
  else if(pending!=null&&pending.isFile())label="Установить обновление";
  else if(updateUrl!=null)label="Найдена версия 1.0."+updateVersion;
  else label=updateStatus==null?"Проверить обновление":updateStatus;
  updateButton.setText(label);updateButton.setEnabled(!checking&&!downloading);updateButton.setAlpha(checking||downloading?.75f:1f);
  updateProgress.setVisibility(downloading?View.VISIBLE:View.GONE);
  updateProgress.setIndeterminate(downloadPercent<0);if(downloadPercent>=0)updateProgress.setProgress(downloadPercent);
 }
 void updateAction(){
  if(checking||downloading)return;
  if(pending!=null&&pending.isFile()){install(pending);refreshUpdate();return;}
  if(updateUrl!=null){download(updateUrl,updateVersion);return;}
  checkUpdate();
 }
 void checkUpdate(){
  if(checking||downloading)return;checking=true;updateStatus=null;refreshUpdate();
  net.execute(()->{
   String found=null,status=null;int best=0;
   try{
    HttpURLConnection c=(HttpURLConnection)new URL("https://api.github.com/repos/josywtf-gif/ReadALL/releases/latest").openConnection();
    c.setConnectTimeout(12000);c.setReadTimeout(15000);c.setRequestProperty("User-Agent","ReadALL");
    JSONObject j=null;try{int code=c.getResponseCode();if(code==404)status="Релизов пока нет";else if(code==200)j=new JSONObject(new String(BookSource.read(c.getInputStream(),2*1024*1024),java.nio.charset.StandardCharsets.UTF_8));else throw new IOException("HTTP "+code);}finally{c.disconnect();}
    best=(int)getPackageManager().getPackageInfo(getPackageName(),0).getLongVersionCode();
    if(j!=null){JSONArray assets=j.getJSONArray("assets");for(int i=0;i<assets.length();i++){
     JSONObject asset=assets.getJSONObject(i);String n=asset.getString("name"),u=asset.getString("browser_download_url");
     if(!n.matches("ReadALL-[0-9]+\\.apk")||!u.startsWith("https://github.com/josywtf-gif/ReadALL/releases/download/"))continue;
     int v=Integer.parseInt(n.substring(8,n.length()-4));if(v>best){best=v;found=u;}
    }if(found==null)status="Установлена последняя версия";}
   }catch(Exception e){status="Ошибка проверки · повторить";}
   final String url=found,result=status;final int version=best;
   runOnUiThread(()->{if(isDestroyed())return;checking=false;updateUrl=url;updateVersion=version;updateStatus=result;refreshUpdate();});
  });
 }
 void download(String link,int version){
  if(checking||downloading)return;downloading=true;downloadPercent=-1;refreshUpdate();
  net.execute(()->{File f=null;try{
   File dir=new File(getCacheDir(),"updates");if(!dir.exists()&&!dir.mkdirs())throw new IOException();
   f=new File(dir,"ReadALL-"+version+".apk");HttpURLConnection c=(HttpURLConnection)new URL(link).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestProperty("User-Agent","ReadALL");
   try{
    long size=c.getContentLengthLong(),sum=0;int last=-1;byte[] buf=new byte[65536];
    try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(f)){
     int n;while((n=in.read(buf))!=-1){sum+=n;if(sum>150L*1024*1024)throw new IOException("Слишком большой APK");out.write(buf,0,n);
      if(size>0){int pct=(int)Math.min(99,sum*100/size);if(pct!=last){last=pct;runOnUiThread(()->{downloadPercent=pct;refreshUpdate();});}}
     }
    }
    if(size>0&&size!=sum)throw new IOException("Неполная загрузка");
   }finally{c.disconnect();}
   PackageInfo a=getPackageManager().getPackageArchiveInfo(f.getPath(),PackageManager.GET_SIGNING_CERTIFICATES),b=getPackageManager().getPackageInfo(getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
   if(a==null||!getPackageName().equals(a.packageName)||a.getLongVersionCode()!=version||a.getLongVersionCode()<=b.getLongVersionCode()||a.signingInfo==null||b.signingInfo==null||!Arrays.equals(a.signingInfo.getApkContentsSigners(),b.signingInfo.getApkContentsSigners()))throw new IOException("Не совпадает подпись или версия");
   File ready=f;runOnUiThread(()->{if(isDestroyed())return;downloading=false;downloadPercent=100;pending=ready;refreshUpdate();install(ready);refreshUpdate();});
  }catch(Exception e){if(f!=null)f.delete();runOnUiThread(()->{if(isDestroyed())return;downloading=false;downloadPercent=-1;toast("Не удалось обновить: "+e.getMessage());refreshUpdate();});}});
 }
 void install(File f){pending=f;try{if(!getPackageManager().canRequestPackageInstalls()){startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())),12);return;}Uri u=FileProvider.getUriForFile(this,getPackageName()+".files",f);Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(u,"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){toast("Не удалось запустить установку");}}
 @Override public void onBackPressed(){if(reading&&immersive){toggleReaderChrome();return;}if(active!=null&&!inChapters&&!chapters.isEmpty())chapterScreen();else if(active!=null||inSettings)library();else super.onBackPressed();}
 @Override protected void onPause(){super.onPause();save();}
 @Override protected void onDestroy(){closeReader();io.shutdown();net.shutdown();coverIo.shutdownNow();super.onDestroy();}
}
