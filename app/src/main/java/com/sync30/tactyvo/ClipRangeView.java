package com.sync30.tactyvo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.View;

/** Range selector: drag either handle independently. Precise editing via adjacent time buttons. */
final class ClipRangeView extends View {
    interface Listener { void changed(long start,long end,boolean startHandle,boolean finished); }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private long duration=1,start=0,end=1;
    private int drag=-1;
    private Listener listener;
    private final int green=Color.rgb(8,117,86), soft=Color.rgb(192,225,209), grey=Color.rgb(216,225,220);
    ClipRangeView(Context ctx){super(ctx);density=getResources().getDisplayMetrics().density;setLayoutDirection(View.LAYOUT_DIRECTION_LTR);setFocusable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void setListener(Listener l){listener=l;}
    void setRange(long d,long a,long b){if(d<=0)return;duration=d;start=Math.max(0,Math.min(a,d-1));end=Math.max(start+1,Math.min(b,d));invalidate();}
    private float dp(float v){return v*density;}
    private float left(){return dp(15);}
    private float right(){return Math.max(left()+1,getWidth()-dp(15));}
    private float x(long time){return left()+(right()-left())*(float)((double)time/duration);}
    private long time(float x){return Math.max(0,Math.min(duration,Math.round((x-left())/(right()-left())*duration)));}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float cy=getHeight()/2f, a=x(start), b=x(end);
        p.setColor(grey);c.drawRoundRect(new RectF(left(),cy-dp(6),right(),cy+dp(6)),dp(6),dp(6),p);
        p.setColor(soft);c.drawRoundRect(new RectF(a,cy-dp(8),b,cy+dp(8)),dp(5),dp(5),p);
        p.setColor(green);c.drawRoundRect(new RectF(a,cy-dp(2),b,cy+dp(2)),dp(2),dp(2),p);
        handle(c,a,cy,drag==0);handle(c,b,cy,drag==1);
    }
    private void handle(Canvas c,float x,float y,boolean active){
        if(active){p.setColor(0x22087556);c.drawCircle(x,y,dp(17),p);}
        p.setColor(green);c.drawRoundRect(new RectF(x-dp(9),y-dp(14),x+dp(9),y+dp(14)),dp(5),dp(5),p);
        p.setColor(Color.WHITE);p.setStrokeWidth(dp(1.7f));c.drawLine(x-dp(2.5f),y-dp(5),x-dp(2.5f),y+dp(5),p);c.drawLine(x+dp(2.5f),y-dp(5),x+dp(2.5f),y+dp(5),p);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled()||duration<=0)return false;int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            getParent().requestDisallowInterceptTouchEvent(true);
            float a=x(start),b=x(end),px=e.getX();drag=Math.abs(px-a)<Math.abs(px-b)?0:1;
            if(a==b)drag=px<a?0:1;
        }else if(drag<0)return false;
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP){
            long value=time(e.getX());
            // Snap to tenths of a second; exact milliseconds are possible via text entry.
            value=Math.min(duration,Math.round(value/100.0)*100L);
            if(drag==0)start=Math.max(0,Math.min(value,end-1));else end=Math.max(start+1,Math.min(value,duration));
            boolean finished=action==MotionEvent.ACTION_UP;
            if(listener!=null)listener.changed(start,end,drag==0,finished);
            if(finished){drag=-1;getParent().requestDisallowInterceptTouchEvent(false);performClick();}
            invalidate();return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){drag=-1;getParent().requestDisallowInterceptTouchEvent(false);invalidate();return true;}
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
