package com.readall.app;

import android.content.Context;
import android.graphics.*;
import android.view.*;

final class ReaderImageView extends View {
    interface Actions {
        void toggle();
        void turn(int direction);
        void position(int scroll);
    }
    private final Bitmap image;
    private final Actions actions;
    private final boolean rtl;
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect=new RectF();
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private float base=1,zoom=1,x,y,startX,startY;
    private int restore;
    private boolean multi,hadPan;
    ReaderImageView(Context context,Bitmap bitmap,int scroll,boolean rtl,Actions actions){
        super(context);
        image=bitmap;this.rtl=rtl;this.actions=actions;restore=Math.max(0,scroll);
        setContentDescription("Страница. Сведение и разведение пальцев — масштаб, тап по центру — панели");
        setFocusable(true);
        if(bitmap.getWidth()>4096||bitmap.getHeight()>4096)setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                scaleTo(zoom*d.getScaleFactor(),d.getFocusX(),d.getFocusY());return true;
            }
        });
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                if(multi)return false;
                if(e.getX()<getWidth()*.30f)actions.turn(rtl?1:-1);
                else if(e.getX()>getWidth()*.70f)actions.turn(rtl?-1:1);
                else performClick();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e){
                scaleTo(zoom>1.05f?1f:2.5f,e.getX(),e.getY());return true;
            }
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                if(multi||pinch.isInProgress())return true;
                x-=dx;y-=dy;clamp();remember();invalidate();return true;
            }
        });
    }
    @Override public boolean performClick(){super.performClick();actions.toggle();return true;}
    private float w(){return image.getWidth()*base*zoom;}
    private float h(){return image.getHeight()*base*zoom;}
    private void clamp(){
        x=w()<=getWidth()?(getWidth()-w())/2:Math.max(getWidth()-w(),Math.min(0,x));
        y=h()<=getHeight()?(getHeight()-h())/2:Math.max(getHeight()-h(),Math.min(0,y));
    }
    private void remember(){actions.position(Math.max(0,Math.round(-y/zoom)));}
    private void scaleTo(float target,float fx,float fy){
        float next=Math.max(1,Math.min(5,target)),ratio=next/zoom;
        x=fx-(fx-x)*ratio;y=fy-(fy-y)*ratio;zoom=next;
        clamp();remember();invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        if(w<=0)return;
        float oldBase=base;float oldY=y;
        base=(float)w/image.getWidth();
        if(oldw<=0){x=0;y=-restore;restore=0;}
        else{float ratio=base/oldBase;x=(x-oldw/2f)*ratio+w/2f;y=oldY<0?oldY*ratio:0;}
        clamp();remember();
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        rect.set(x,y,x+w(),y+h());
        canvas.drawBitmap(image,null,rect,paint);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            multi=false;hadPan=zoom>1.05f;startX=e.getX();startY=e.getY();
        }
        if(e.getPointerCount()>1)multi=true;
        pinch.onTouchEvent(e);
        if(!multi)gestures.onTouchEvent(e);
        else if(action==MotionEvent.ACTION_POINTER_DOWN){
            MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
            gestures.onTouchEvent(cancel);cancel.recycle();
        }
        if(action==MotionEvent.ACTION_UP&&!multi&&!hadPan){
            float dx=e.getX()-startX,dy=e.getY()-startY;
            if(Math.abs(dx)>getWidth()*.13f&&Math.abs(dx)>Math.abs(dy)*1.5f)
                actions.turn(dx<0?(rtl?-1:1):(rtl?1:-1));
        }
        return true;
    }
}
