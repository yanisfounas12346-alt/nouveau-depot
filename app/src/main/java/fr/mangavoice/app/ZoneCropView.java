package fr.mangavoice.app;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Crop coordinates stay in encoded JPEG pixels even when the preview is sampled or zoomed. */
final class ZoneCropView extends View {
    private final Bitmap preview;
    private final int width, height;
    private final Rect crop;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF image = new RectF();
    private final float dp;
    private float zoom = 1, cx = .5f, cy = .5f, lastX, lastY;
    private int drag;

    ZoneCropView(Context context, Bitmap preview, int width, int height, Rect initial) {
        super(context);
        this.preview = preview;
        this.width = width;
        this.height = height;
        this.crop = new Rect(initial);
        dp = getResources().getDisplayMetrics().density;
        setBackgroundColor(0xff100f1c);
        setFocusable(true);
        describe();
    }

    Rect selected() { return new Rect(crop); }

    @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (getLayoutParams()!=null) {
            getLayoutParams().height=Math.max(1,(int)(getResources().getDisplayMetrics().heightPixels*.43f));
            requestLayout();
        }
    }

    void reset() {
        crop.set(0, 0, width, height);
        zoom = 1;
        cx = cy = .5f;
        describe();
        invalidate();
    }

    boolean toggleZoom() {
        zoom = zoom == 1 ? 2.5f : 1;
        cx = crop.exactCenterX() / width;
        cy = crop.exactCenterY() / height;
        invalidate();
        return zoom > 1;
    }

    private void describe() {
        setContentDescription("Zone de " + crop.width() + " par " + crop.height()
                + " pixels. Glisse les coins pour la modifier.");
    }

    private float x(int value) { return image.left + image.width() * value / width; }
    private float y(int value) { return image.top + image.height() * value / height; }
    private static float clamp(float value, float lo, float hi) { return Math.max(lo, Math.min(hi, value)); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float s = Math.min((w - 20 * dp) / width, (h - 20 * dp) / height) * zoom;
        if (s <= 0 || preview.isRecycled()) return;
        float a = width * s, b = height * s;
        float left = a <= w ? (w-a)/2 : clamp(w/2-cx*a, w-a, 0);
        float top = b <= h ? (h-b)/2 : clamp(h/2-cy*b, h-b, 0);
        image.set(left, top, left+a, top+b);
        p.setColor(Color.WHITE);
        canvas.drawBitmap(preview, null, image, p);
        float l=x(crop.left), t=y(crop.top), r=x(crop.right), bottom=y(crop.bottom);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xb5100f1c);
        canvas.drawRect(0, 0, w, t, p);
        canvas.drawRect(0, bottom, w, h, p);
        canvas.drawRect(0, t, l, bottom, p);
        canvas.drawRect(r, t, w, bottom, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f*dp);
        p.setColor(0xff7af4dd);
        canvas.drawRect(l,t,r,bottom,p);
        p.setStyle(Paint.Style.FILL);
        for (float px : new float[]{l,r}) for (float py : new float[]{t,bottom}) {
            p.setColor(0xff261c42);
            canvas.drawCircle(px,py,9*dp,p);
            p.setColor(0xff7af4dd);
            canvas.drawCircle(px,py,6*dp,p);
        }
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (image.isEmpty()) return false;
        float px=event.getX(), py=event.getY();
        int ix=Math.round((px-image.left)*width/image.width());
        int iy=Math.round((py-image.top)*height/image.height());
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX=px; lastY=py;
                float near=25*dp;
                drag=0;
                if (Math.abs(px-x(crop.left))<near && ix<crop.centerX()) drag|=1;
                else if (Math.abs(px-x(crop.right))<near) drag|=2;
                if (Math.abs(py-y(crop.top))<near && iy<crop.centerY()) drag|=4;
                else if (Math.abs(py-y(crop.bottom))<near) drag|=8;
                if (drag==0 && zoom==1 && crop.contains(ix,iy)) drag=16;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                int dx=Math.round((px-lastX)*width/image.width());
                int dy=Math.round((py-lastY)*height/image.height());
                if (drag==0 && zoom>1) {
                    cx=clamp(cx-(px-lastX)/image.width(),0,1);
                    cy=clamp(cy-(py-lastY)/image.height(),0,1);
                }
                if (drag==16) crop.offset((int)clamp(dx,-crop.left,width-crop.right),
                        (int)clamp(dy,-crop.top,height-crop.bottom));
                if ((drag&1)!=0) crop.left=(int)clamp(ix,0,crop.right-32);
                if ((drag&2)!=0) crop.right=(int)clamp(ix,crop.left+32,width);
                if ((drag&4)!=0) crop.top=(int)clamp(iy,0,crop.bottom-32);
                if ((drag&8)!=0) crop.bottom=(int)clamp(iy,crop.top+32,height);
                lastX=px; lastY=py;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                describe();
                if (event.getActionMasked()==MotionEvent.ACTION_UP) performClick();
                return true;
            default: return true;
        }
    }
}
