package app.waymark;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

/** A small, resolution-independent illustrated route across the valley. */
final class Vista extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    Vista(Context context) { super(context); }

    private void polygon(Canvas c, int color, float... coords) {
        paint.setColor(color);
        path.reset();
        path.moveTo(coords[0],coords[1]);
        for (int i=2; i<coords.length; i+=2) path.lineTo(coords[i],coords[i+1]);
        path.close();
        c.drawPath(path,paint);
    }

    private void tree(Canvas c,float x,float y,float h,int color) {
        for (int i=0; i<3; i++) {
            float d = (0.12f + i * 0.045f) * h;
            float base = y - (2-i)*0.24f*h;
            polygon(c,color,x-d,base,x,base-h*0.52f,x+d,base);
        }
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        float r = 22 * getResources().getDisplayMetrics().density;
        path.reset();
        path.addRoundRect(0,0,getWidth(),getHeight()+r,r,r,Path.Direction.CW);
        c.clipPath(path);
        c.scale(getWidth()/360f,getHeight()/150f);
        paint.setShader(new LinearGradient(0,0,0,106,0xff16505c,0xff86ccba,Shader.TileMode.CLAMP));
        c.drawRect(0,0,360,150,paint);
        paint.setShader(null);
        Random random = new Random(13);
        paint.setColor(0xaaf9f6dc);
        for (int i=0;i<46;i++) c.drawCircle(random.nextInt(360),random.nextInt(62),
                .25f + .58f * random.nextFloat(),paint);
        for(int i=3;i>=1;i--) {
            paint.setColor(0x19ffdeac);
            c.drawCircle(93,57,22+i*9,paint);
        }
        paint.setColor(0xffffcc93);
        c.drawCircle(93,57,22,paint);
        polygon(c,0xff52918e,0,68,46,57,82,83,119,62,135,67,171,40,216,80,273,60,360,90,360,150,0,150);
        polygon(c,0xff326c72,0,82,37,60,93,95,153,76,203,33,216,47,224,45,278,87,337,54,360,67,360,150,0,150);
        polygon(c,0xff8cbcac,203,33,216,47,224,45,241,59,223,52,215,57,205,47,195,55,191,52,175,60);
        polygon(c,0xff24565e,203,33,193,68,198,74,178,84,107,100,150,77);
        polygon(c,0xff1b4c55,0,53,29,64,57,85,108,94,158,105,214,94,292,77,360,47,360,150,0,150);
        polygon(c,0xff39827f,0,99,360,99,360,150,0,150);
        paint.setColor(0x754ab3a3);
        for(int i=0;i<45;i++){
            int x=random.nextInt(360),y=100+random.nextInt(35);
            c.drawRect(x,y,x+random.nextInt(30),y+.9f,paint);
        }
        polygon(c,0xff123a42,0,84,56,97,84,111,153,118,181,132,360,125,360,150,0,150);
        polygon(c,0xff112f36,132,150,193,125,234,117,261,103,311,95,360,79,360,150);
        for(int x=0;x<72;x+=5) tree(c,x,90+x*.32f,10+random.nextInt(22),0xff123a42);
        for(int x=300;x<360;x+=6) tree(c,x,99-(x-300)*.25f,11+random.nextInt(24),0xff112f36);
        paint.setColor(0xffa7f5d7);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setPathEffect(new DashPathEffect(new float[]{3,6},0));
        path.reset();
        path.moveTo(67,132);
        path.cubicTo(96,86,154,148,185,115);
        path.cubicTo(209,89,248,126,276,90);
        c.drawPath(path,paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(67,132,4,paint);
        paint.setColor(0x5591f1cc);
        c.drawOval(262,86,290,94,paint);
        paint.setColor(0xffffc187);
        path.reset();
        path.moveTo(276,90);
        path.cubicTo(272,84,262,74,262,66);
        path.cubicTo(262,47,290,47,290,66);
        path.cubicTo(290,74,280,84,276,90);
        c.drawPath(path,paint);
        paint.setColor(0xff123a42);
        c.drawCircle(276,66,5.5f,paint);
        c.restore();
    }
}
