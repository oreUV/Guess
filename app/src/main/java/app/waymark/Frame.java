package app.waymark;

/** Immutable snapshot of one screen. No location, files or network required. */
final class Frame {
    final int width, height;
    private final int[] rgb;

    Frame(int[] pixels,int w,int h) {
        rgb = pixels;
        width = w;
        height = h;
    }

    static final class Box {
        int left,top,right,bottom;
        Box(int l,int t,int r,int b) { left=l; top=t; right=r; bottom=b; }
        int width() { return right-left; }
        int height() { return bottom-top; }
    }

    Box full() { return new Box(0,0,width,height); }

    // Remove contiguous flat padding before finding the street. Sample the
    // middle of each line so status icons at its ends don't defeat the test.
    private boolean flat(boolean row,int index,int start,int end) {
        int low=255,high=0;
        for (int i=0;i<48;i++) {
            int pos=start+(i+6)*(end-start)/60;
            int p=rgb[row ? index*width+pos : pos*width+index];
            // Keep coloured panels such as a solid blue road sign.
            if (Math.abs(((p>>16)&255)-(p&255))>12 ||
                    Math.abs(((p>>8)&255)-(p&255))>12) return false;
            int value=(((p>>16)&255)+2*((p>>8)&255)+(p&255))/4;
            low=Math.min(low,value);
            high=Math.max(high,value);
        }
        return high-low<=3;
    }

    Box bounds() {
        int t=0,b=height,l=0,r=width;
        while (t<b && flat(true,t,0,width)) t++;
        while (b>t && flat(true,b-1,0,width)) b--;
        if (b-t<Math.min(64,height)) return null;
        while (l<r && flat(false,l,t,b)) l++;
        while (r>l && flat(false,r-1,t,b)) r--;
        if (r-l<Math.min(64,width)) return null;
        return new Box(l,t,r,b);
    }

    Frame content() {
        Box box=bounds();
        if (box==null) return null;
        int t=box.top,b=box.bottom,l=box.left,r=box.right;
        if (t==0 && b==height && l==0 && r==width) return this;
        int[] out=new int[(r-l)*(b-t)];
        for (int y=t;y<b;y++) System.arraycopy(rgb,y*width+l,out,(y-t)*(r-l),r-l);
        return new Frame(out,r-l,b-t);
    }

    int[] thumbnail(Box box,int w,int h) {
        int[] out=new int[w*h];
        for (int y=0;y<h;y++) {
            int row=(box.top+y*box.height()/h)*width;
            for (int x=0;x<w;x++) out[y*w+x]=rgb[row+box.left+x*box.width()/w];
        }
        return out;
    }

    Box inset() {
        Box view=street();
        int dx=Math.round(view.width()*.08f),dy=Math.round(view.height()*.06f);
        return new Box(view.left+dx,view.top+dy,view.right-dx,view.bottom-dy);
    }

    // Scale to the training aspect ratio. On tall screens use the central street area.
    Box street() {
        int h = Math.min(height, Math.round(width * 1.12f));
        int top = (height-h)/2;
        return new Box(0,top,width,top+h);
    }

    Box center() {
        int side=Math.min(width,height);
        // A square panorama otherwise gives the same view twice. Ensure
        // the center always excludes a meaningful band of the street crop.
        Box wide=street();
        side=Math.min(side,Math.round(.75f*Math.max(wide.width(),wide.height())));
        int top=(height-side)/2, left=(width-side)/2;
        return new Box(left,top,left+side,top+side);
    }

    private static final float[] CLIP_MEAN = {.48145466f,.4578275f,.40821073f};
    private static final float[] CLIP_SD = {.26862954f,.26130258f,.27577711f};
    private static final float[] MEAN = {.485f,.456f,.406f};
    private static final float[] SD = {.229f,.224f,.225f};

    /** Bilinear resampling with a widened triangle filter for downsampling. */
    float[] tensor(Box area,int w,int h,boolean country,boolean clip) {
        float[] mean=clip?CLIP_MEAN:MEAN,sd=clip?CLIP_SD:SD;
        float[] result = new float[3*w*h];
        float sx = area.width()/(float)w, sy = area.height()/(float)h;
        float rx = Math.max(sx,1f), ry = Math.max(sy,1f);
        for (int y=0; y<h; y++) {
            float cy = area.top+(y+.5f)*sy-.5f;
            int minY = Math.max(area.top,(int)Math.ceil(cy-ry));
            int maxY = Math.min(area.bottom-1,(int)(cy+ry));
            for (int x=0; x<w; x++) {
                float cx = area.left+(x+.5f)*sx-.5f;
                int minX = Math.max(area.left,(int)Math.ceil(cx-rx));
                int maxX = Math.min(area.right-1,(int)(cx+rx));
                float red=0,green=0,blue=0,sum=0;
                for (int j=minY; j<=maxY; j++) {
                    float wy = ry-Math.abs(j-cy);
                    for (int i=minX; i<=maxX; i++) {
                        float weight = wy*(rx-Math.abs(i-cx));
                        int pixel = rgb[j*width+i];
                        red += ((pixel>>16)&255)*weight;
                        green += ((pixel>>8)&255)*weight;
                        blue += (pixel&255)*weight;
                        sum += weight;
                    }
                }
                int k=y*w+x;
                float scale=1f/(255f*sum);
                if (country || clip) {
                    result[k]=(red*scale-mean[0])/sd[0];
                    result[k+w*h]=(green*scale-mean[1])/sd[1];
                    result[k+2*w*h]=(blue*scale-mean[2])/sd[2];
                } else {
                    result[k]=2*blue*scale-1;
                    result[k+w*h]=2*green*scale-1;
                    result[k+2*w*h]=2*red*scale-1;
                }
            }
        }
        return result;
    }
}
