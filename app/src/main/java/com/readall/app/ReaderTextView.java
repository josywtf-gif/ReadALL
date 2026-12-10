package com.readall.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.*;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;

final class ReaderTextView extends View {
    interface Actions {
        void toggle();
        void turn(int direction);
        void position(int offset,int screenPage,int screenCount);
    }
    private final String content;
    private final CharSequence styled;
    private final TextPaint paint=new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
    private final Actions actions;
    private final boolean rtl;
    private final GestureDetector gesture;
    private final int margin,vertical;
    private final ArrayList<Integer> starts=new ArrayList<>();
    private StaticLayout layout;
    private int anchor,legacyScroll,current;
    private float downX,downY;
    private boolean multi;
    ReaderTextView(Context context,BookText book,Typeface font,int fontSize,int color,int offset,int scroll,boolean rtl,Actions actions){
        super(context);
        this.content=book.text;this.rtl=rtl;this.actions=actions;anchor=offset;legacyScroll=scroll;
        margin=Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,18,getResources().getDisplayMetrics()));
        vertical=Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,12,getResources().getDisplayMetrics()));
        paint.setTypeface(font);paint.setColor(color);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,fontSize,getResources().getDisplayMetrics()));
        styled=format(book,paint.getTextSize());
        setFocusable(true);setClickable(true);
        gesture=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onSingleTapUp(MotionEvent e){
                if(multi)return false;
                float x=e.getX()/Math.max(1,getWidth());
                if(x<.32f)actions.turn(rtl?1:-1);
                else if(x>.68f)actions.turn(rtl?-1:1);
                else performClick();
                return true;
            }
        });
    }
    private static CharSequence format(BookText book,float em){
        SpannableString s=new SpannableString(book.text);
        for(int i=0;i<book.blocks.size();i++){
            BookText.Block b=book.blocks.get(i);
            int start=book.offsets[i],end=start+b.text.length();
            int paragraphEnd=i+1<book.blocks.size()?book.offsets[i+1]:s.length();
            if(start>=end)continue;
            int indent=Math.round(em*1.35f),quote=Math.round(em*.85f);
            switch(b.kind){
                case HEADING:
                case SUBHEADING:
                    s.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER),start,paragraphEnd,Spanned.SPAN_PARAGRAPH);
                    s.setSpan(new StyleSpan(Typeface.BOLD),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    s.setSpan(new RelativeSizeSpan(b.kind==BookText.Kind.HEADING?1.32f:1.13f),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case PARAGRAPH:
                    s.setSpan(new LeadingMarginSpan.Standard(indent,0),start,paragraphEnd,Spanned.SPAN_PARAGRAPH);break;
                case QUOTE:
                    s.setSpan(new LeadingMarginSpan.Standard(quote,quote),start,paragraphEnd,Spanned.SPAN_PARAGRAPH);
                    s.setSpan(new StyleSpan(Typeface.ITALIC),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);break;
                case VERSE:
                    s.setSpan(new LeadingMarginSpan.Standard(quote,quote),start,paragraphEnd,Spanned.SPAN_PARAGRAPH);break;
                case CENTER:
                    s.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER),start,paragraphEnd,Spanned.SPAN_PARAGRAPH);break;
                case RIGHT:
                    s.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_OPPOSITE),start,paragraphEnd,Spanned.SPAN_PARAGRAPH);break;
                default:break;
            }
            for(BookText.Mark m:b.marks){
                int a=start+m.start,z=start+m.end,weight=m.style&3;
                if(weight!=0)s.setSpan(new StyleSpan(weight),a,z,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if((m.style&4)!=0)s.setSpan(new UnderlineSpan(),a,z,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if((m.style&8)!=0)s.setSpan(new StrikethroughSpan(),a,z,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return s;
    }
    void setReadingColor(int color){paint.setColor(color);invalidate();}
    @Override public boolean performClick(){super.performClick();actions.toggle();return true;}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        if(w<=2*margin||h<=2*vertical)return;
        if(layout!=null&&!starts.isEmpty())anchor=layout.getLineStart(starts.get(current));
        layout=StaticLayout.Builder.obtain(styled,0,styled.length(),paint,w-2*margin)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(true)
                .setLineSpacing(vertical/4f,1.08f)
                .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL).build();
        starts.clear();
        int count=layout.getLineCount(),available=h-2*vertical;
        if(anchor<0){anchor=layout.getLineStart(layout.getLineForVertical(Math.max(0,legacyScroll)));legacyScroll=0;}
        int anchorLine=anchor>=content.length()?Math.max(0,count-1):layout.getLineForOffset(Math.max(0,anchor));
        if(anchor>=content.length())while(anchorLine>0&&layout.getLineTop(count)-layout.getLineTop(anchorLine-1)<=available)anchorLine--;
        int end=anchorLine;
        while(end>0){
            int start=end-1;
            while(start>0&&layout.getLineTop(end)-layout.getLineTop(start-1)<=available)start--;
            starts.add(0,start);end=start;
        }
        current=starts.size();
        int start=anchorLine;
        while(start<count){
            starts.add(start);
            int next=start+1,top=layout.getLineTop(start);
            while(next<count&&layout.getLineBottom(next)-top<=available)next++;
            start=next;
        }
        if(starts.isEmpty()){starts.add(0);current=0;}
        report();invalidate();
    }
    private void report(){
        if(layout==null||starts.isEmpty())return;
        int line=starts.get(current);anchor=layout.getLineStart(line);
        int end=current+1<starts.size()?layout.getLineStart(starts.get(current+1)):content.length();
        setContentDescription(content.substring(Math.min(anchor,content.length()),Math.min(end,content.length())));
        actions.position(anchor,current+1,starts.size());
    }
    boolean turn(int direction){
        if(layout==null||starts.isEmpty())return false;
        int next=current+direction;
        if(next<0||next>=starts.size())return false;
        current=next;report();invalidate();animate().cancel();setAlpha(.72f);setTranslationX((rtl?-direction:direction)*margin*.4f);animate().alpha(1f).translationX(0f).setDuration(150).start();return true;
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(layout==null||starts.isEmpty())return;
        int start=starts.get(current),end=current+1<starts.size()?starts.get(current+1):layout.getLineCount();
        int top=layout.getLineTop(start),bottom=layout.getLineTop(end);
        int save=canvas.save();
        canvas.clipRect(margin,vertical,getWidth()-margin,Math.min(getHeight()-vertical,vertical+bottom-top));
        canvas.translate(margin,vertical-top);
        layout.draw(canvas);canvas.restoreToCount(save);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){multi=false;downX=e.getX();downY=e.getY();}
        if(e.getPointerCount()>1)multi=true;
        if(!multi)gesture.onTouchEvent(e);
        else if(action==MotionEvent.ACTION_POINTER_DOWN){
            MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);gesture.onTouchEvent(cancel);cancel.recycle();
        }
        if(action==MotionEvent.ACTION_UP&&!multi){
            float dx=e.getX()-downX,dy=e.getY()-downY;
            if(Math.abs(dx)>getWidth()*.15f&&Math.abs(dx)>Math.abs(dy)*1.5f)
                actions.turn(dx<0?(rtl?-1:1):(rtl?1:-1));
        }
        return true;
    }
}
