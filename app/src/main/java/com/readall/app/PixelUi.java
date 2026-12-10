package com.readall.app;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.content.Context;

final class PixelUi {
    private PixelUi(){}
    static Drawable frame(Context c,int fill,int border){
        return new Frame(fill,border,c.getResources().getDisplayMetrics().density);
    }
    static Drawable button(Context c,int fill,int border,int pressedFill){
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},frame(c,pressedFill,border));
        states.addState(new int[]{android.R.attr.state_focused},frame(c,fill,border));
        states.addState(new int[]{},frame(c,fill,border));
        return states;
    }
    static Drawable progress(Context c,int foreground,int background){
        return new Segments(foreground,background,c.getResources().getDisplayMetrics().density);
    }
    private static final class Frame extends Drawable {
        final Paint paint=new Paint();
        final Path path=new Path();
        final int fill,border,unit;
        Frame(int f,int b,float density){fill=f;border=b;unit=Math.max(1,Math.round(density*2));}
        void shape(float l,float t,float r,float b,float step){
            float s=Math.max(0,Math.min(step,Math.min(r-l,b-t)/4));
            path.reset();path.moveTo(l+2*s,t);path.lineTo(r-2*s,t);
            path.lineTo(r-2*s,t+s);path.lineTo(r-s,t+s);path.lineTo(r-s,t+2*s);path.lineTo(r,t+2*s);
            path.lineTo(r,b-2*s);path.lineTo(r-s,b-2*s);path.lineTo(r-s,b-s);path.lineTo(r-2*s,b-s);path.lineTo(r-2*s,b);
            path.lineTo(l+2*s,b);path.lineTo(l+2*s,b-s);path.lineTo(l+s,b-s);path.lineTo(l+s,b-2*s);path.lineTo(l,b-2*s);
            path.lineTo(l,t+2*s);path.lineTo(l+s,t+2*s);path.lineTo(l+s,t+s);path.lineTo(l+2*s,t+s);path.close();
        }
        @Override public void draw(Canvas c){
            Rect r=getBounds();if(r.isEmpty())return;
            paint.setStyle(Paint.Style.FILL);paint.setColor(border);shape(r.left,r.top,r.right,r.bottom,unit);c.drawPath(path,paint);
            float i=Math.min(unit,Math.min(r.width(),r.height())/4f);
            paint.setColor(fill);shape(r.left+i,r.top+i,r.right-i,r.bottom-i,Math.max(1,unit-1));c.drawPath(path,paint);
        }
        @Override public void setAlpha(int a){paint.setAlpha(a);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private static final class Segments extends Drawable {
        final Paint paint=new Paint();
        final int fg,bg,gap;
        Segments(int f,int b,float density){fg=f;bg=b;gap=Math.max(1,Math.round(density*2));}
        @Override public void draw(Canvas canvas){
            Rect r=getBounds();if(r.isEmpty())return;
            int n=12;float w=(float)(r.width()-(n-1)*gap)/n;
            if(w<=0){paint.setColor(bg);canvas.drawRect(r,paint);return;}
            float progress=getLevel()/10000f*n;
            for(int i=0;i<n;i++){
                float x=r.left+i*(w+gap);
                paint.setColor(bg);canvas.drawRect(x,r.top,x+w,r.bottom,paint);
                float part=Math.max(0,Math.min(1,progress-i));if(part>0){
                    paint.setColor(fg);canvas.drawRect(x,r.top,x+part*w,r.bottom,paint);
                }
            }
        }
        @Override protected boolean onLevelChange(int level){invalidateSelf();return true;}
        @Override public void setAlpha(int a){paint.setAlpha(a);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
